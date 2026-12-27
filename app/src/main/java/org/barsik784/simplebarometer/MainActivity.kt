package org.barsik784.simplebarometer

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.content.Intent
import android.content.res.ColorStateList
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
    private lateinit var recordButton: Button
    private lateinit var rangeLabel: TextView
    private lateinit var rangeBar: SeekBar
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
                var topInset = 0
                var bottomInset = 0
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    topInset = bars.top
                    bottomInset = bars.bottom
                }
                val gap = (12 * resources.displayMetrics.density).toInt()
                view.setPadding(16, 20 + topInset, 16, gap + bottomInset)

                insets
            }
        }
        fun text(s: String, size: Float = 16f): TextView = TextView(this).apply {
            text = s; textSize = size; setTextColor(Color.WHITE); setPadding(4,8,4,8)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(text(getString(R.string.simplebarometer), 24f), weight())
        header.addView(btn(getString(R.string.about)) { showAbout() })
        root.addView(header)
        root.addView(text(getString(R.string.hpa), 14f))
        stats = text(getString(R.string.data_loading), 14f)
        root.addView(stats)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        recordButton = btn("") {
            val start = !PressureService.running
            if (start) startRecorder() else stopRecorder()
            showRecordState(start)
        }
        showRecordState(PressureService.running)
        actions.addView(recordButton, weight())
        root.addView(actions)

        val shortRanges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(getString(R.string._1m) to 60_000L,
            getString(R.string._5m) to 5L * 60_000L,
            getString(R.string._15m) to 15L * 60_000L, getString(R.string._30m) to 30L * 60_000L)
            .forEach { (name, duration) ->
                shortRanges.addView(btn(name) { selectRange(duration) }, weight())
            }
        root.addView(shortRanges)

        val longRanges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            getString(R.string._1h) to 60L * 60_000L, getString(R.string._24h) to 24L * 60L * 60_000L,
            getString(R.string._7d) to 7L * 24L * 60L * 60_000L,
            getString(R.string._30d) to 30L * 24L * 60L * 60_000L,
            getString(R.string.all) to 0L)
            .forEach { (name, duration) ->
                longRanges.addView(btn(name) { selectRange(duration) }, weight())
            }
        root.addView(longRanges)

        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(getString(R.string.Line), getString(R.string.dots), getString(R.string.zone)).forEachIndexed { i, name ->
            modes.addView(btn(name) { graphMode = i; chart.mode = i }, weight())
        }
        root.addView(modes)

        chart = ChartView(this)
        root.addView(chart, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        rangeLabel = text("", 14f).apply { gravity = Gravity.CENTER }
        root.addView(rangeLabel)
        rangeBar = SeekBar(this).apply {
            max = BAR_STEPS
            progressDrawable = getDrawable(R.drawable.seek_track)
            thumb = getDrawable(R.drawable.seek_thumb)
            // The theme tint would repaint the custom drawables.
            progressTintList = null
            progressBackgroundTintList = null
            thumbTintList = null
            splitTrack = false
            minimumHeight = (40 * resources.displayMetrics.density).toInt()
            val side = (16 * resources.displayMetrics.density).toInt()
            val vertical = (8 * resources.displayMetrics.density).toInt()
            setPadding(side, vertical, side, vertical)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val ms = MIN_RANGE * Math.pow(MAX_RANGE.toDouble() / MIN_RANGE, progress.toDouble() / BAR_STEPS)
                    rangeMs = Math.round(ms / MIN_RANGE) * MIN_RANGE
                    refresh()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        root.addView(rangeBar)

        root.addView(btn(getString(R.string.export_to_csv)) { exportCsv() })
        root.addView(text(getString(R.string.fastest_5), 12f))
        root.addView(text(getString(R.string.label_1_dots_count), 12f))
        setContentView(root)
        selectRange(rangeMs)
    }

    private fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private fun btn(title: String, click: () -> Unit) = Button(this).apply {
        text = title
        textSize = 11f
        setOnClickListener { click() }
    }

    private fun showRecordState(recording: Boolean) {
        recordButton.text = getString(if (recording) R.string.stop_record else R.string.begin_record)
        val color = if (recording) Color.rgb(198, 40, 40) else Color.rgb(46, 125, 50)
        recordButton.backgroundTintList = ColorStateList.valueOf(color)
        recordButton.setTextColor(Color.WHITE)
    }

    // duration == 0 means all history (slider goes to the far right).
    private fun selectRange(duration: Long) {
        rangeMs = duration
        val position = if (duration == 0L) 1.0 else
            Math.log(duration.toDouble() / MIN_RANGE) / Math.log(MAX_RANGE.toDouble() / MIN_RANGE)
        rangeBar.progress = Math.round(position * BAR_STEPS).toInt()
        refresh()
    }

    private fun rangeText(): String {
        if (rangeMs == 0L) return getString(R.string.all)
        val minutes = (rangeMs / 60_000L).toInt()
        val parts = listOf(
            R.string.duration_days to minutes / 1440,
            R.string.duration_hours to minutes % 1440 / 60,
            R.string.duration_minutes to minutes % 60)
        return parts.filter { it.second > 0 }.joinToString(" ") { getString(it.first, it.second) }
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
        val now = System.currentTimeMillis()
        val first = db.edge(false)
        val last = db.edge(true)
        val total = db.count()
        val from = if (rangeMs > 0L) now - rangeMs else first?.time ?: (now - MIN_RANGE)
        // At most about 1000 points on screen: average older data into buckets.
        val bucket = ((now - from) / 1000L).coerceAtLeast(5_000L)
        val shown = db.range(from, now, bucket)
        chart.show(shown, from, now, (bucket * 5 / 2).coerceAtLeast(15_000L))
        rangeLabel.text = rangeText()
        showRecordState(PressureService.running ||
            getSharedPreferences(PressureService.PREFS, MODE_PRIVATE).getBoolean(PressureService.KEY_RUNNING, false))
        val sensor = (getSystemService(SENSOR_SERVICE) as android.hardware.SensorManager).getDefaultSensor(android.hardware.Sensor.TYPE_PRESSURE)
        val avgMs = if (total > 1) (last!!.time - first!!.time).toDouble() / (total - 1) else 0.0
        val hz = if (avgMs > 0) 1000.0 / avgMs else 0.0
        stats.text = getString(R.string.graph, total, shown.size) +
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

    private fun showAbout() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val license = resources.openRawResource(R.raw.license).bufferedReader().use { it.readText() }
        val content = TextView(this).apply {
            text = listOf(
                getString(R.string.about_version, version),
                getString(R.string.about_description),
                getString(R.string.about_privacy),
                getString(R.string.about_developer),
                SOURCE_URL,
                getString(R.string.about_license),
                // Join hard-wrapped lines so the text fits narrow screens.
                license.trim().replace(Regex("(?<!\\n)\\n(?!\\n)"), " ")
            ).joinToString("\n\n")
            textSize = 14f
            setPadding(pad, pad / 2, pad, pad / 2)
            autoLinkMask = Linkify.WEB_URLS
            movementMethod = LinkMovementMethod.getInstance()
        }
        // autoLinkMask applies to text set after it.
        content.text = content.text.toString()
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(getString(R.string.simplebarometer))
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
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
        resumeRecording()
        if (::chart.isInitialized) refresh()
        refreshHandler.removeCallbacks(refreshTask)
        refreshHandler.postDelayed(refreshTask, 5_000L)
    }

    // The flag stays set if Android killed the app while it was recording.
    private fun resumeRecording() {
        val prefs = getSharedPreferences(PressureService.PREFS, MODE_PRIVATE)
        if (!PressureService.running && prefs.getBoolean(PressureService.KEY_RUNNING, false)) {
            startRecorder()
            showRecordState(true)
        }
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(refreshTask)
        super.onPause()
    }

    companion object {
        private var pendingCsv = ""
        private const val SOURCE_URL = "https://github.com/Barsik784/SimpleBarometer"
        private const val MIN_RANGE = 60_000L
        private const val MAX_RANGE = 30L * 24L * 60L * 60_000L
        private const val BAR_STEPS = 1000
    }
}
