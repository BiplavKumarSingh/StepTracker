package com.example.steptracker

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var tracker: StepTracker
    private lateinit var stepsText: TextView
    private lateinit var statsText: TextView
    private lateinit var summaryText: TextView
    private lateinit var badgesText: TextView
    private lateinit var timerText: TextView
    private lateinit var sessionsText: TextView
    private lateinit var calTitle: TextView
    private lateinit var progress: ProgressBar
    private lateinit var chart: BarChartView
    private lateinit var calendar: MonthCalendarView
    private lateinit var toggle: Button
    private lateinit var sessionBtn: Button
    private lateinit var nextBtn: Button
    private lateinit var live: Switch

    private val handler = Handler(Looper.getMainLooper())
    private var tick = 0
    private var shownSessionSteps = 0L
    private var lastCurrent = 0L
    private var month: YearMonth = YearMonth.now()

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { }

    // Lets the user pick where to save the CSV (no extra permissions needed)
    private val exporter = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        StepSensor.readOnce(this) { current ->
            tracker.checkpoint(current)
            contentResolver.openOutputStream(uri)?.use { it.write(tracker.csv(current).toByteArray()) }
            Toast.makeText(this, "Exported", Toast.LENGTH_SHORT).show()
        }
    }

    // Updates the walk timer every second, only while the screen is open
    private val ticker = object : Runnable {
        override fun run() {
            if (tracker.sessionActive) {
                val elapsed = System.currentTimeMillis() - tracker.sessionStart
                timerText.text = "${duration(elapsed)}  ·  $shownSessionSteps steps"
                if (++tick % 5 == 0) StepSensor.readOnce(this@MainActivity) { refresh(it) }
            }
            handler.postDelayed(this, 1000)
        }
    }

    private fun applyTheme() = AppCompatDelegate.setDefaultNightMode(
        when (tracker.themeMode) {
            1 -> AppCompatDelegate.MODE_NIGHT_NO
            2 -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })

    private fun themeLabel() = "Theme: " + listOf("System", "Light", "Dark")[tracker.themeMode]

    override fun onCreate(b: Bundle?) {
        tracker = StepTracker(this)
        applyTheme()                      // before super so there is no flicker
        super.onCreate(b)

        val perms = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permissions.launch(perms.toTypedArray())

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48)
        }
        stepsText = TextView(this).apply { textSize = 40f }
        statsText = TextView(this).apply { textSize = 16f }
        summaryText = TextView(this).apply { textSize = 16f; setPadding(0, 24, 0, 8) }
        badgesText = TextView(this).apply { textSize = 16f; setPadding(0, 8, 0, 24) }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        chart = BarChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 520)
        }
        toggle = Button(this)
        sessionBtn = Button(this)
        timerText = TextView(this).apply { textSize = 22f; setPadding(0, 8, 0, 8) }
        sessionsText = TextView(this).apply { textSize = 14f; setPadding(0, 8, 0, 24) }

        // Month calendar with previous / next buttons
        val prevBtn = Button(this).apply { text = "‹" }
        nextBtn = Button(this).apply { text = "›" }
        calTitle = TextView(this).apply { textSize = 18f; gravity = Gravity.CENTER }
        val calHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(prevBtn)
            addView(calTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(nextBtn)
        }
        calendar = MonthCalendarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 760)
            onDayTap = { d, n ->
                Toast.makeText(this@MainActivity,
                    "%s: %,d steps".format(d, n), Toast.LENGTH_SHORT).show()
            }
        }

        live = Switch(this).apply { text = "Live notification (uses more battery)" }
        val themeBtn = Button(this).apply { text = themeLabel() }
        val settings = Button(this).apply { text = "Settings" }
        val export = Button(this).apply { text = "Export CSV" }
        val reset = Button(this).apply { text = "Reset all history" }

        listOf(stepsText, progress, statsText, summaryText, badgesText, chart, toggle,
            sessionBtn, timerText, sessionsText, calHeader, calendar, live,
            themeBtn, settings, export, reset)
            .forEach { layout.addView(it) }
        setContentView(ScrollView(this).apply { addView(layout) })

        toggle.setOnClickListener {
            StepSensor.readOnce(this) { current ->
                if (tracker.isRunning) {
                    tracker.pause(current)
                    VehicleDetector.stop(this)
                    stopService(Intent(this, StepService::class.java))
                } else {
                    tracker.start(current)
                    VehicleDetector.start(this)
                    if (live.isChecked) startLive()
                }
                refresh(current)
            }
        }

        sessionBtn.setOnClickListener {
            StepSensor.readOnce(this) { current ->
                if (tracker.sessionActive) {
                    tracker.endSession(current)?.let {
                        Toast.makeText(this,
                            "Walk saved: ${it.steps} steps in ${duration(it.durationMs)}",
                            Toast.LENGTH_LONG).show()
                    }
                } else {
                    val wasRunning = tracker.isRunning
                    tracker.startSession(current)
                    if (!wasRunning) {
                        VehicleDetector.start(this)
                        if (live.isChecked) startLive()
                    }
                }
                refresh(current)
            }
        }

        prevBtn.setOnClickListener { month = month.minusMonths(1); renderCalendar() }
        nextBtn.setOnClickListener {
            if (month < YearMonth.now()) { month = month.plusMonths(1); renderCalendar() }
        }

        live.setOnCheckedChangeListener { _, on ->
            if (!tracker.isRunning) return@setOnCheckedChangeListener
            if (on) startLive() else stopService(Intent(this, StepService::class.java))
        }

        themeBtn.setOnClickListener {
            tracker.themeMode = (tracker.themeMode + 1) % 3
            applyTheme()                  // the activity restarts itself in the new theme
        }
        settings.setOnClickListener { showSettings() }
        export.setOnClickListener { exporter.launch("steps_${LocalDate.now()}.csv") }

        reset.setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage("Delete all step history and walks?")
                .setPositiveButton("Delete") { _, _ ->
                    tracker.reset()
                    VehicleDetector.stop(this)
                    stopService(Intent(this, StepService::class.java))
                    StepSensor.readOnce(this) { refresh(it) }
                }
                .setNegativeButton("Cancel", null).show()
        }
    }

    private fun startLive() =
        ContextCompat.startForegroundService(this, Intent(this, StepService::class.java))

    override fun onResume() {
        super.onResume()
        StepSensor.readOnce(this) { refresh(it) }
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun duration(ms: Long): String {
        val s = ms / 1000
        return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    private fun renderCalendar() {
        val current = lastCurrent
        calendar.month = month
        calendar.goal = tracker.goal
        calendar.stepsFor = { d -> tracker.dayTotal(d, current) }
        calendar.invalidate()
        calTitle.text = "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}"
        nextBtn.isEnabled = month < YearMonth.now()
    }

    private fun badge(met: Int, need: Int, icon: String) =
        if (met >= need) "$icon $need days" else "🔒 $need days"

    private fun refresh(current: Long) {
        lastCurrent = current
        tracker.checkpoint(current)              // save progress into today's total
        val total = tracker.todayTotal(current)
        val status = when {
            !tracker.isRunning -> "Paused"
            tracker.inVehicle -> "In vehicle: not counting"
            else -> "Counting"
        }
        stepsText.text = "%,d steps".format(total)
        progress.max = tracker.goal
        progress.progress = total.toInt().coerceAtMost(tracker.goal)
        statsText.text = "Goal: ${tracker.goal}  ·  %.2f km  ·  %d kcal\n%s".format(
            tracker.distanceKm(total), tracker.calories(total).toInt(), status)

        summaryText.text = "🔥 Streak: ${tracker.streak(current)} days\n" +
            "This week: %,d  ·  This month: %,d\n7-day average: %,d".format(
                tracker.weekTotal(current), tracker.monthTotal(current), tracker.avg7(current))

        val met = tracker.daysGoalMetThisWeek(current)
        badgesText.text = "Weekly goal days: $met / 7\n" +
            "${badge(met, 3, "🥉")}    ${badge(met, 5, "🥈")}    ${badge(met, 7, "🥇")}"

        chart.goal = tracker.goal
        chart.data = tracker.last7(current).map { (d, n) ->
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to n
        }
        toggle.text = if (tracker.isRunning) "Pause" else "Start"

        // Walk session
        shownSessionSteps = if (tracker.sessionActive) tracker.sessionSteps(current) else 0
        sessionBtn.text = if (tracker.sessionActive) "End walk" else "Start walk"
        timerText.text = if (tracker.sessionActive) {
            "${duration(System.currentTimeMillis() - tracker.sessionStart)}  ·  $shownSessionSteps steps"
        } else "No walk in progress"

        val fmt = DateTimeFormatter.ofPattern("MMM d, HH:mm")
        sessionsText.text = tracker.sessions().takeLast(5).reversed().joinToString("\n") { s ->
            val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.start), ZoneId.systemDefault())
            "${fmt.format(t)} · ${duration(s.durationMs)} · ${s.steps} steps · " +
                "%.2f km".format(tracker.distanceKm(s.steps))
        }.ifEmpty { "No walks yet" }

        renderCalendar()
        StepWidget.render(this, current)         // keep the home-screen widget in sync
    }

    private fun showSettings() {
        fun field(hint: String, value: Int) = EditText(this).apply {
            this.hint = hint; inputType = InputType.TYPE_CLASS_NUMBER; setText(value.toString())
        }
        val goal = field("Daily goal (steps)", tracker.goal)
        val height = field("Height (cm)", tracker.heightCm)
        val weight = field("Weight (kg)", tracker.weightKg)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 0)
            listOf(goal, height, weight).forEach { addView(it) }
        }
        AlertDialog.Builder(this).setTitle("Settings").setView(box)
            .setPositiveButton("Save") { _, _ ->
                goal.text.toString().toIntOrNull()?.takeIf { it > 0 }?.let { tracker.goal = it }
                height.text.toString().toIntOrNull()?.takeIf { it in 50..250 }?.let { tracker.heightCm = it }
                weight.text.toString().toIntOrNull()?.takeIf { it in 20..300 }?.let { tracker.weightKg = it }
                StepSensor.readOnce(this) { refresh(it) }
            }
            .setNegativeButton("Cancel", null).show()
    }
}
