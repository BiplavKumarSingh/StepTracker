package com.example.steptracker

import android.content.*
import com.google.android.gms.location.*

class VehicleReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val events = ActivityTransitionResult.extractResult(intent)?.transitionEvents ?: return
        val last = events.lastOrNull { it.activityType == DetectedActivity.IN_VEHICLE } ?: return

        val pending = goAsync()
        StepSensor.readOnce(ctx) { current ->
            val tracker = StepTracker(ctx)
            if (last.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                tracker.enterVehicle(current) else tracker.exitVehicle(current)
            pending.finish()
        }
    }
}
