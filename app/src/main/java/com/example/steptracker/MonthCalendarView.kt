package com.example.steptracker

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import java.time.LocalDate
import java.time.YearMonth

class MonthCalendarView(ctx: Context) : View(ctx) {
    var month: YearMonth = YearMonth.now()
    var goal = 8000
    var stepsFor: (LocalDate) -> Long = { 0L }
    var onDayTap: ((LocalDate, Long) -> Unit)? = null

    private val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private val textColor = if (night) Color.WHITE else Color.parseColor("#222222")
    private val emptyColor = if (night) Color.parseColor("#2C2C2C") else Color.parseColor("#EEEEEE")

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; textAlign = Paint.Align.CENTER }
    private val head = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY; textSize = 28f; textAlign = Paint.Align.CENTER
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFFFF9800.toInt()
    }

    private val headerH = 48f
    private fun offset() = month.atDay(1).dayOfWeek.value - 1    // Monday = 0

    override fun onDraw(c: Canvas) {
        val cw = width / 7f
        val ch = (height - headerH) / 6f
        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, s ->
            c.drawText(s, i * cw + cw / 2, 34f, head)
        }
        val today = LocalDate.now()
        for (day in 1..month.lengthOfMonth()) {
            val idx = offset() + day - 1
            val col = idx % 7
            val row = idx / 7
            val date = month.atDay(day)
            val steps = if (date.isAfter(today)) 0L else stepsFor(date)

            fill.color = when {
                date.isAfter(today) || steps <= 0 -> emptyColor
                steps >= goal -> 0xFF4CAF50.toInt()
                else -> Color.argb(70 + (130 * steps / goal).toInt(), 76, 175, 80)
            }
            val r = RectF(col * cw + 4, headerH + row * ch + 4, (col + 1) * cw - 4, headerH + (row + 1) * ch - 4)
            c.drawRoundRect(r, 12f, 12f, fill)
            if (date == today) c.drawRoundRect(r, 12f, 12f, ring)

            num.color = if (steps >= goal) Color.WHITE else textColor
            c.drawText(day.toString(), r.centerX(), r.centerY() + 10f, num)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) return true
        if (e.action == MotionEvent.ACTION_UP) {
            val cw = width / 7f
            val ch = (height - headerH) / 6f
            if (e.y < headerH) return true
            val col = (e.x / cw).toInt().coerceIn(0, 6)
            val row = ((e.y - headerH) / ch).toInt()
            val day = row * 7 + col - offset() + 1
            if (day in 1..month.lengthOfMonth()) {
                val date = month.atDay(day)
                if (!date.isAfter(LocalDate.now())) {
                    performClick()
                    onDayTap?.invoke(date, stepsFor(date))
                }
            }
            return true
        }
        return super.onTouchEvent(e)
    }

    override fun performClick(): Boolean = super.performClick()
}
