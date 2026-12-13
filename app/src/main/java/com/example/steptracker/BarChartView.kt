package com.example.steptracker

import android.content.Context
import android.graphics.*
import android.view.View
import androidx.core.content.ContextCompat

class BarChartView(ctx: Context) : View(ctx) {
    var data: List<Pair<String, Long>> = emptyList()
        set(v) { field = v; invalidate() }
    var goal = 8000

    private val d = resources.displayMetrics.density
    private val primary = ContextCompat.getColor(ctx, R.color.primary)
    private val sub = ContextCompat.getColor(ctx, R.color.text_sub)
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF9800.toInt(); strokeWidth = 2 * d; style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(10 * d, 8 * d), 0f)
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = sub; textSize = 11 * d; textAlign = Paint.Align.CENTER
    }

    private fun short(v: Long) = if (v >= 1000) "%.1fk".format(v / 1000.0) else v.toString()

    override fun onDraw(c: Canvas) {
        if (data.isEmpty()) return
        val labelH = 26 * d
        val topPad = 22 * d
        val base = height - labelH
        val chartH = base - topPad
        val max = maxOf(goal.toLong(), data.maxOf { it.second }).coerceAtLeast(1).toFloat()
        val w = width / data.size.toFloat()

        data.forEachIndexed { i, (label, v) ->
            val barH = maxOf(chartH * (v / max), 4 * d)
            val rect = RectF(i * w + w * 0.22f, base - barH, i * w + w * 0.78f, base)
            bar.color = if (i == data.lastIndex) primary
            else Color.argb(110, Color.red(primary), Color.green(primary), Color.blue(primary))
            c.drawRoundRect(rect, 8 * d, 8 * d, bar)
            if (v > 0) c.drawText(short(v), i * w + w / 2, rect.top - 6 * d, text)
            c.drawText(label, i * w + w / 2, height - 6 * d, text)
        }

        val gy = base - chartH * (goal / max)
        val path = Path().apply { moveTo(0f, gy); lineTo(width.toFloat(), gy) }
        c.drawPath(path, goalPaint)
    }
}
