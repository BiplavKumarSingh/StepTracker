package com.example.steptracker

import android.content.Context
import android.hardware.*

object StepSensor {
    // Reads the cumulative step counter once, then unregisters (saves battery)
    fun readOnce(ctx: Context, onValue: (Long) -> Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        sm.registerListener(object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                sm.unregisterListener(this)
                onValue(e.values[0].toLong())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    }
}
