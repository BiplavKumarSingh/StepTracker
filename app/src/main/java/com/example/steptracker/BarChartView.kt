package com.example.steptracker

import android.content.Context
import android.graphics.*
import android.view.View

class BarChartView(ctx: Context) : View(ctx) {
    var data: List<Pair<String, Long>> = emptyList()
        set(v) { field = v; invalidate() }
    var goal = 8000

    private val bar = Paint().apply { color = 0xFF4CAF50.toInt() }
    private val line = Paint().apply { color = 0xFFFF9800.toInt(); strokeWidth = 3f }
    private val text = Paint().apply {
        color = Color.GRAY; textSize = 28f; textAlign = Paint.Align.CENTER
    }

    override fun onDraw(c: Canvas) {
        if (data.isEmpty()) return
        val max = maxOf(goal.toLong(), data.maxOf { it.second }).coerceAtLeast(1).toFloat()
        val w = width / data.size.toFloat()
        val h = height - 56f
        data.forEachIndexed { i, (label, v) ->
            val top = h - h * (v / max)
            c.drawRect(i * w + w * 0.2f, top, i * w + w * 0.8f, h, bar)
            c.drawText(v.toString(), i * w + w / 2, top - 8, text)
            c.drawText(label, i * w + w / 2, height - 12f, text)
        }
        val gy = h - h * (goal / max)
        c.drawLine(0f, gy, width.toFloat(), gy, line)   // goal line
    }
}
