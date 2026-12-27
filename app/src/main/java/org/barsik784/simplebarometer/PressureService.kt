package org.barsik784.simplebarometer

import android.app.*
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import kotlin.math.round

class PressureService : Service(), SensorEventListener {
    private lateinit var manager: SensorManager
    private var pressureSensor: Sensor? = null
    private lateinit var db: ReadingDb
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pressureSum = 0.0
    private var pressureSamples = 0L
    private val aggregateRunnable = object : Runnable {
        override fun run() {
            saveAveragedPoint()
            handler.postDelayed(this, WINDOW_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        db = ReadingDb(this)
        manager = getSystemService(SENSOR_SERVICE) as SensorManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopLogging()
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, false).apply()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, notification(getString(R.string.search_bar_sensor)))
        pressureSensor = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        if (pressureSensor == null) {
            updateNotification(getString(R.string.bar_sensor_not_found))
            stopSelf()
            return START_NOT_STICKY
        }
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (wakeLock?.isHeld != true) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BarometerAI:SensorLogging").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        // FASTEST requests the most frequent sensor callbacks available from the device.
        // Raw callbacks are aggregated into one database point every five seconds.
        manager.unregisterListener(this)
        pressureSum = 0.0
        pressureSamples = 0L
        handler.removeCallbacks(aggregateRunnable)
        manager.registerListener(this, pressureSensor, SensorManager.SENSOR_DELAY_FASTEST, 0)
        handler.postDelayed(aggregateRunnable, WINDOW_MS)
        updateNotification(
            getString(
                R.string.record_active_5_second,
                pressureSensor?.name ?: getString(R.string.sensor)
            ))
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, true).apply()
        running = true
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_PRESSURE || event.values.isEmpty()) return
        // Keep every raw sensor sample in memory for the current 5-second window.
        pressureSum += event.values[0].toDouble()
        pressureSamples++
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun saveAveragedPoint() {
        if (pressureSamples > 0L) {
            val average = pressureSum / pressureSamples.toDouble()
            // Round to the nearest 0.00001 hPa and persist as Double.
            val rounded = round(average * DECIMAL_SCALE) / DECIMAL_SCALE
            db.add(System.currentTimeMillis(), rounded)
            pressureSum = 0.0
            pressureSamples = 0L
            }
    }

    private fun stopLogging() {
        running = false
        handler.removeCallbacks(aggregateRunnable)
        // Discard an incomplete window: saved points always represent a full 5-second interval.
        pressureSum = 0.0
        pressureSamples = 0L
        manager.unregisterListener(this)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID,
                getString(R.string.barometer_recording), NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val stop = Intent(this, PressureService::class.java).setAction(ACTION_STOP)
        val pending = PendingIntent.getService(this, 1, stop,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openPending = PendingIntent.getActivity(this, 2, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID)
            .setContentIntent(openPending)
            .setContentTitle(getString(R.string.simplebarometer_1))
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.open), openPending).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), pending).build())
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(message))
    }

    override fun onDestroy() {
        stopLogging()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        // True while this process is actually recording.
        @Volatile var running = false
            private set
        const val ACTION_STOP = "com.example.barometerai.STOP"
        const val CHANNEL_ID = "barometer_recording"
        const val NOTIFICATION_ID = 701
        const val PREFS = "barometer_prefs"
        const val KEY_RUNNING = "running"
        private const val WINDOW_MS = 5_000L
        private const val DECIMAL_SCALE = 100_000.0
    }
}
