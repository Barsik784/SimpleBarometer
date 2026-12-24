package org.barsik784.simplebarometer

import android.content.Context
import android.graphics.*
import android.view.View
import java.text.SimpleDateFormat
import java.util.*

class ChartView(context: Context) : View(context) {
    private var readings: List<Reading> = emptyList()
    private var fromMs = 0L
    private var toMs = 1L
    private var gapMs = 15_000L
    var mode: Int = 0 // 0 line, 1 points, 2 area
        set(value) { field = value; invalidate() }

    private val line = Paint(3).apply { color = Color.rgb(80, 190, 255); strokeWidth = 3f; style = Paint.Style.STROKE }
    private val fill = Paint(3).apply { color = Color.argb(55, 80, 190, 255); style = Paint.Style.FILL }
    private val dot = Paint(3).apply { color = Color.rgb(80, 190, 255); style = Paint.Style.FILL }
    private val grid = Paint(3).apply { color = Color.rgb(65, 75, 90); strokeWidth = 1f }
    private val label = Paint(3).apply { color = Color.LTGRAY; textSize = 30f }

    // Right edge of the chart is always "to" (now), left edge is "from".
    fun show(data: List<Reading>, from: Long, to: Long, maxGap: Long) {
        readings = data
        fromMs = from
        toMs = to.coerceAtLeast(from + 1L)
        gapMs = maxGap
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(17, 22, 30))
        val data = readings
        if (data.isEmpty()) {
            canvas.drawText(context.getString(R.string.no_data_period), 30f, height / 2f, label)
            return
        }
        val minV = data.minOf { it.pressure } - 0.3
        val maxV = (data.maxOf { it.pressure } + 0.3).coerceAtLeast(minV + 0.6)
        val left = label.measureText("0000.0") + 15f
        val right = width - 25f
        val top = 25f
        val bottom = height - 48f
        fun x(t: Long) = left + (right - left) * ((t - fromMs).toDouble() / (toMs - fromMs)).toFloat()
        fun y(v: Double) = bottom - ((v - minV) / (maxV - minV)).toFloat() * (bottom - top)
        for (i in 0..4) {
            val yy = top + (bottom - top) * i / 4f
            canvas.drawLine(left, yy, right, yy, grid)
            canvas.drawText(String.format(Locale.US, "%.1f", maxV - (maxV - minV) * i / 4.0), 5f, yy + 10f, label)
        }

        // Draw each continuous recording separately, so pauses stay empty.
        var start = 0
        for (i in 1..data.size) {
            if (i < data.size && data[i].time - data[i - 1].time <= gapMs) continue
            val segment = data.subList(start, i)
            start = i
            if (mode == 1 || segment.size == 1) {
                segment.forEach { canvas.drawCircle(x(it.time), y(it.pressure), 3.5f, dot) }
                continue
            }
            val path = Path()
            segment.forEachIndexed { n, r ->
                if (n == 0) path.moveTo(x(r.time), y(r.pressure)) else path.lineTo(x(r.time), y(r.pressure))
            }
            if (mode == 2) {
                val area = Path(path)
                area.lineTo(x(segment.last().time), bottom)
                area.lineTo(x(segment.first().time), bottom)
                area.close()
                canvas.drawPath(area, fill)
            }
            canvas.drawPath(path, line)
        }

        val pattern = if (toMs - fromMs <= 24L * 60L * 60_000L) "HH:mm" else "MM-dd HH:mm"
        val fmt = SimpleDateFormat(pattern, Locale.getDefault())
        canvas.drawText(fmt.format(Date(fromMs)), left, height - 10f, label)
        val end = fmt.format(Date(toMs))
        canvas.drawText(end, right - label.measureText(end), height - 10f, label)
    }
}
