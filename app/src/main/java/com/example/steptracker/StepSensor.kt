package com.example.steptracker

import android.Manifest
import android.content.Context
import android.hardware.*
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

object StepSensor {
    // Reads the cumulative step counter once, then unregisters (saves battery)
    fun readOnce(ctx: Context, onValue: (Long) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED) {
            Log.w("StepSensor", "Activity recognition permission is required to read steps")
            return
        }

        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) {
            Log.e("StepSensor", "Step counter sensor is unavailable")
            return
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                sm.unregisterListener(this)
                onValue(e.values[0].toLong())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (!sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
            Log.e("StepSensor", "Could not register step counter listener")
        }
    }
}
