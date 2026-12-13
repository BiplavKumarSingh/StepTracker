package com.example.steptracker

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.hardware.*
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class StepService : Service(), SensorEventListener {
    private lateinit var sm: SensorManager
    private lateinit var tracker: StepTracker
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        tracker = StepTracker(this)
        nm.createNotificationChannel(
            NotificationChannel("steps", "Step counter", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(
            NotificationChannel("goal", "Goal reached", NotificationManager.IMPORTANCE_DEFAULT))
        ServiceCompat.startForeground(this, 1, build("Counting steps…"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)

        sm = getSystemService(SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 30_000_000)
    }

    private fun build(text: String) = NotificationCompat.Builder(this, "steps")
        .setSmallIcon(android.R.drawable.ic_menu_directions)
        .setContentTitle("Step tracker").setContentText(text)
        .setOnlyAlertOnce(true).setOngoing(true).build()

    override fun onSensorChanged(e: SensorEvent) {
        val current = e.values[0].toLong()
        tracker.checkpoint(current)
        val total = tracker.todayTotal(current)
        val km = "%.2f".format(tracker.distanceKm(total))
        val status = if (tracker.inVehicle) " (in vehicle, paused)" else ""
        nm.notify(1, build("$total / ${tracker.goal} steps · $km km$status"))

        StepWidget.render(this, current)          // <-- NEW: keep the home-screen widget fresh

        if (tracker.shouldNotifyGoal(total)) {
            nm.notify(2, NotificationCompat.Builder(this, "goal")
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle("Goal reached! 🎉")
                .setContentText("You hit ${tracker.goal} steps today.")
                .setAutoCancel(true).build())
        }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    override fun onDestroy() { sm.unregisterListener(this); super.onDestroy() }
    override fun onBind(i: Intent?): IBinder? = null
}
