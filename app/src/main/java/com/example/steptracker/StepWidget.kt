package com.example.steptracker

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import java.util.concurrent.atomic.AtomicBoolean

class StepWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        render(ctx, null)                       // instant draw from saved data
        val pending = goAsync()
        val done = AtomicBoolean(false)
        fun finish() { if (done.compareAndSet(false, true)) pending.finish() }
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 5000)  // safety timeout
        StepSensor.readOnce(ctx) { current ->
            render(ctx, current)                // refresh with the live sensor value
            finish()
        }
    }

    companion object {
        fun render(ctx: Context, current: Long?) {
            val tracker = StepTracker(ctx)
            val total = if (current != null) {
                tracker.checkpoint(current)
                tracker.todayTotal(current)
            } else tracker.stepsOn(java.time.LocalDate.now())
            val goal = tracker.goal

            val rv = RemoteViews(ctx.packageName, R.layout.widget_steps)
            rv.setTextViewText(R.id.w_steps, "%,d".format(total))
            rv.setTextViewText(R.id.w_sub,
                "of %,d steps · %.1f km".format(goal, tracker.distanceKm(total)))
            rv.setProgressBar(R.id.w_progress, goal, total.toInt().coerceAtMost(goal), false)
            rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

            AppWidgetManager.getInstance(ctx)
                .updateAppWidget(ComponentName(ctx, StepWidget::class.java), rv)
        }
    }
}
