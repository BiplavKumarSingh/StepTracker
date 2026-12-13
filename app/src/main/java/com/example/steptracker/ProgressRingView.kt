package com.example.steptracker

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.abs

class ProgressRingView(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    var steps: Long = 0
    var goal: Int = 8000
    var caption: String = ""
        set(v) { field = v; invalidate() }
    private var shown = 0f

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 18 * d; strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(ctx, R.color.track)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 18 * d; strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(ctx, R.color.primary)
    }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = 50 * d; typeface = Typeface.DEFAULT_BOLD
        color = ContextCompat.getColor(ctx, R.color.text)
    }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = 15 * d
        color = ContextCompat.getColor(ctx, R.color.text_sub)
    }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; textSize = 28 * d
    }

    fun update(steps: Long, goal: Int) {
        this.steps = steps
        this.goal = goal
        val target = (steps.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
        if (abs(target - shown) < 0.001f) { shown = target; invalidate(); return }
        ValueAnimator.ofFloat(shown, target).apply {
            duration = 700
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat()
        val pad = 18 * d
        val rect = RectF(pad, pad, s - pad, s - pad)
        c.drawArc(rect, 0f, 360f, false, track)
        if (shown > 0f) c.drawArc(rect, -90f, 360f * shown, false, arc)

        val cx = width / 2f
        val cy = height / 2f
        c.drawText("👣", cx, cy - 44 * d, icon)
        c.drawText("%,d".format(steps), cx, cy + 14 * d, big)
        c.drawText(caption, cx, cy + 46 * d, small)
    }
}
