package org.barsik784.simplebarometer

import android.content.Context
import android.graphics.*
import android.view.View
import java.text.SimpleDateFormat
import java.util.*

class ChartView(context: Context) : View(context) {
    var readings: List<Reading> = emptyList()
        set(value) { field = value; requestLayout(); invalidate() }
    var mode: Int = 0 // 0 line, 1 points, 2 area
        set(value) { field = value; invalidate() }
    var pointSpacingDp: Float = 5f
        set(value) { field = value.coerceIn(2f, 18f); requestLayout(); invalidate() }
    // Fixed duration of the selected time window; 0 means fit all history.
    var timeWindowMs: Long = 60L * 60L * 1000L
        set(value) { field = value; requestLayout(); invalidate() }

    private val line = Paint(3).apply { color = Color.rgb(80, 190, 255); strokeWidth = 3f; style = Paint.Style.STROKE }
    private val fill = Paint(3).apply { color = Color.argb(55, 80, 190, 255); style = Paint.Style.FILL }
    private val dot = Paint(3).apply { color = Color.rgb(80, 190, 255); style = Paint.Style.FILL }
    private val grid = Paint(3).apply { color = Color.rgb(65, 75, 90); strokeWidth = 1f }
    private val label = Paint(3).apply { color = Color.LTGRAY; textSize = 30f }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val duration = if (timeWindowMs > 0L) timeWindowMs else {
            val first = readings.firstOrNull()?.time ?: 0L
            val last = readings.lastOrNull()?.time ?: first
            (last - first).coerceAtLeast(5_000L)
        }
        val slots = kotlin.math.ceil(duration / 5_000.0).toInt().coerceAtLeast(1)
        val desired = (paddingLeft + paddingRight + (slots * pointSpacingDp * density).toInt() + 110)
            .coerceAtLeast(resources.displayMetrics.widthPixels)
        val w = resolveSize(desired, widthMeasureSpec)
        val h = resolveSize((260 * resources.displayMetrics.density).toInt(), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.rgb(17, 22, 30))
        val data = readings
        if (data.isEmpty()) {
            canvas.drawText(context.getString(R.string.no_changes), 30f, height / 2f, label)
            return
        }
        val left = 85f
        val right = width - 25f
        val top = 25f
        val bottom = height - 48f
        val minV = (data.minOf { it.pressure } - 0.3)
        val maxV = (data.maxOf { it.pressure } + 0.3).let { if (it - minV < 0.6) minV + 0.6 else it }
        fun y(v: Double) = bottom - ((v - minV) / (maxV - minV)).toFloat() * (bottom - top)
        for (i in 0..4) {
            val yy = top + (bottom - top) * i / 4f
            canvas.drawLine(left, yy, right, yy, grid)
            canvas.drawText(String.format(Locale.US, "%.1f", (maxV - (maxV-minV)*i/4.0).toFloat()), 5f, yy + 10f, label)
        }
        val step = (pointSpacingDp * resources.displayMetrics.density).coerceAtLeast(2f)
        val firstTime = data.first().time
        val duration = if (timeWindowMs > 0L) timeWindowMs else
            (data.last().time - firstTime).coerceAtLeast(5_000L)
        val plotWidth = (width - left - 25f).coerceAtLeast(step)
        // Spread the selected time window over the full chart width. New points
        // therefore fill the chart progressively instead of being packed at the left.
        val xScale = plotWidth / duration.toFloat()
        val path = Path()
        val area = Path()
        data.forEachIndexed { index, r ->
            val elapsed = (r.time - firstTime).coerceAtLeast(0L)
            val x = left + elapsed * xScale
            val yy = y(r.pressure)
            if (index == 0) { path.moveTo(x, yy); area.moveTo(x, bottom); area.lineTo(x, yy) }
            else { path.lineTo(x, yy); area.lineTo(x, yy) }
            if (mode == 1) canvas.drawCircle(x, yy, 3.5f, dot)
        }
        if (mode == 2) {
            val lastX = left + (data.last().time - firstTime).coerceAtLeast(0L) * xScale
            area.lineTo(lastX, bottom)
            area.close()
            canvas.drawPath(area, fill)
        }
        if (mode != 1) canvas.drawPath(path, line)
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        canvas.drawText(fmt.format(Date(data.first().time)), left, height - 10f, label)
        val end = fmt.format(Date(data.last().time))
        canvas.drawText(end, (right - label.measureText(end)).coerceAtLeast(left), height - 10f, label)
    }
}
