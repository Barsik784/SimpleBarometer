package org.barsik784.simplebarometer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import android.view.WindowInsets

class MainActivity : Activity() {
    private lateinit var db: ReadingDb
    private lateinit var chart: ChartView
    private lateinit var stats: TextView
    private lateinit var scroll: HorizontalScrollView
    private var allReadings: List<Reading> = emptyList()
    private var graphMode = 0
    // 0 means all history; otherwise this is the selected chart window in milliseconds.
    private var rangeMs = 60L * 60L * 1000L
    private val refreshHandler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() {
            if (::chart.isInitialized) refresh()
            refreshHandler.postDelayed(this, 5_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        db = ReadingDb(this)

        window.statusBarColor = Color.rgb(17, 22, 30)
        window.navigationBarColor = Color.rgb(17, 22, 30)

        // Разрешаем приложению рисоваться под системными панелями.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                40
            )
        }

        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(17, 22, 30))

            setOnApplyWindowInsetsListener { view, insets ->
                val topInset = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    insets.getInsets(WindowInsets.Type.statusBars()).top
                } else {
                    0
                }

                view.setPadding(
                    16,
                    20 + topInset,
                    16,
                    12
                )

                insets
            }
        }
        fun text(s: String, size: Float = 16f): TextView = TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.WHITE); setPadding(4,8,4,8)
        }
        root.addView(text(getString(R.string.simplebarometer), 24f))
        root.addView(text(getString(R.string.hpa), 14f))
        stats = text(getString(R.string.data_loading), 14f)
        root.addView(stats)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        actions.addView(btn(getString(R.string.begin_record)) { startRecorder() }, weight())
        actions.addView(btn(getString(R.string.stop_record)) { stopRecorder() }, weight())
        root.addView(actions)

        val shortRanges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(getString(R.string._1m) to 60_000L,
            getString(R.string._5m) to 5L * 60_000L,
            getString(R.string._15m) to 15L * 60_000L, getString(R.string._30m) to 30L * 60_000L)
            .forEach { (name, duration) ->
                shortRanges.addView(btn(name) { rangeMs = duration; refresh() }, weight())
            }
        root.addView(shortRanges)

        val longRanges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            getString(R.string._1h) to 60L * 60_000L, getString(R.string._24h) to 24L * 60L * 60_000L,
            getString(R.string._7d) to 7L * 24L * 60L * 60_000L,
            getString(R.string._30d) to 30L * 24L * 60L * 60_000L,
            getString(R.string.all) to 0L)
            .forEach { (name, duration) ->
                longRanges.addView(btn(name) { rangeMs = duration; refresh() }, weight())
            }
        root.addView(longRanges)

        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(getString(R.string.Line), getString(R.string.dots), getString(R.string.zone)).forEachIndexed { i, name ->
            modes.addView(btn(name) { graphMode = i; chart.mode = i }, weight())
        }
        modes.addView(btn("−") { chart.pointSpacingDp -= 1f }, weight())
        modes.addView(btn("+") { chart.pointSpacingDp += 1f }, weight())
        root.addView(modes)

        scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            setBackgroundColor(Color.rgb(17,22,30))
        }
        chart = ChartView(this)
        scroll.addView(chart, ViewGroup.LayoutParams.WRAP_CONTENT, (280 * resources.displayMetrics.density).toInt())
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        root.addView(btn(getString(R.string.export_to_csv)) { exportCsv() })
        root.addView(text(getString(R.string.fastest_5), 12f))
        root.addView(text(getString(R.string.label_1_dots_count), 12f))
        setContentView(root)
        refresh()
    }

    private fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private fun btn(title: String, click: () -> Unit) = Button(this).apply {
        text = title
        textSize = 11f
        setOnClickListener { click() }
    }

    private fun startRecorder() {
        val i = Intent(this, PressureService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        Toast.makeText(this, getString(R.string.start_recording), Toast.LENGTH_SHORT).show()
    }

    private fun stopRecorder() {
        startService(Intent(this, PressureService::class.java).setAction(PressureService.ACTION_STOP))
        Toast.makeText(this, getString(R.string.record_stop), Toast.LENGTH_SHORT).show()
    }

    private fun refresh() {
        allReadings = db.all()
        val now = System.currentTimeMillis()
        val shown = if (rangeMs == 0L) allReadings else allReadings.filter { it.time >= now - rangeMs }
        chart.timeWindowMs = rangeMs
        chart.readings = shown
        val sensor = (getSystemService(SENSOR_SERVICE) as android.hardware.SensorManager).getDefaultSensor(android.hardware.Sensor.TYPE_PRESSURE)
        val first = allReadings.firstOrNull()
        val last = allReadings.lastOrNull()
        val avgMs = if (allReadings.size > 1) (last!!.time - first!!.time).toDouble() / (allReadings.size - 1) else 0.0
        val hz = if (avgMs > 0) 1000.0 / avgMs else 0.0
        stats.text = getString(R.string.graph, allReadings.size, shown.size) +
            getString(
                R.string.graph_names_1,
                last?.let { String.format(Locale.US, "%.5f hPa", it.pressure) } ?: "—",
                String.format(Locale.US, "%.3f Hz", hz)) +
            getString(R.string.sensors, sensor?.name ?: getString(R.string.not_Found)) +
            getString(
                R.string.range_of_sensor,
                sensor?.resolution ?: 0f,
                sensor?.minDelay ?: -1,
                sensor?.fifoMaxEventCount ?: 0
            )
    }

    private fun exportCsv() {
        val csv = db.exportCsv()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, "barometer_history.csv")
        }
        pendingCsv = csv
        startActivityForResult(intent, 51)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 51 && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(pendingCsv) }
                Toast.makeText(this, getString(R.string.csv_saved), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::chart.isInitialized) refresh()
        refreshHandler.removeCallbacks(refreshTask)
        refreshHandler.postDelayed(refreshTask, 5_000L)
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(refreshTask)
        super.onPause()
    }

    companion object { private var pendingCsv = "" }
}
