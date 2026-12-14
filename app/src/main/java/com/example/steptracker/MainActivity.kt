package com.example.steptracker

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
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

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : AppCompatActivity() {
    private lateinit var tracker: StepTracker
    private val handler = Handler(Looper.getMainLooper())
    private var tick = 0
    private var shownSessionSteps = 0L
    private var lastCurrent = 0L
    private var month: YearMonth = YearMonth.now()
    private var currentTab = 0

    // Home
    private lateinit var dateText: TextView
    private lateinit var statusChip: TextView
    private lateinit var ring: ProgressRingView
    private lateinit var streakChip: TextView
    private lateinit var toggle: Button
    private lateinit var calVal: TextView
    private lateinit var distVal: TextView
    private lateinit var timeVal: TextView
    private lateinit var timerText: TextView
    private lateinit var sessionBtn: Button
    private lateinit var homeChart: BarChartView

    // Report
    private lateinit var weekVal: TextView
    private lateinit var monthVal: TextView
    private lateinit var avgVal: TextView
    private lateinit var bestText: TextView
    private lateinit var reportChart: BarChartView
    private lateinit var badgesText: TextView
    private lateinit var sessionsText: TextView
    private lateinit var calTitle: TextView
    private lateinit var nextBtn: TextView
    private lateinit var calendar: MonthCalendarView

    // Settings + tabs
    private lateinit var settingsBox: LinearLayout
    private val pages = mutableListOf<View>()
    private val tabIcons = mutableListOf<TextView>()
    private val tabLabels = mutableListOf<TextView>()

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACTIVITY_RECOGNITION] == false) {
            Toast.makeText(this, "Allow Physical activity permission to count steps",
                Toast.LENGTH_LONG).show()
        }
    }

    private val exporter = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        StepSensor.readOnce(this) { current ->
            tracker.checkpoint(current)
            contentResolver.openOutputStream(uri)?.use { it.write(tracker.csv(current).toByteArray()) }
            Toast.makeText(this, "Exported", Toast.LENGTH_SHORT).show()
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (tracker.sessionActive) {
                val elapsed = System.currentTimeMillis() - tracker.sessionStart
                timerText.text = "${duration(elapsed)}  ·  $shownSessionSteps steps"
            }
            if (tracker.isRunning && ++tick % 5 == 0)
                StepSensor.readOnce(this@MainActivity) { refresh(it) }
            handler.postDelayed(this, 1000)
        }
    }

    // ---------------- small UI helpers ----------------
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun col(id: Int) = ContextCompat.getColor(this, id)

    private fun rounded(color: Int, radiusDp: Int = 20) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radiusDp).toFloat()
    }

    private fun lp(w: Int = MATCH, h: Int = WRAP, top: Int = 0, bottom: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    private fun tv(size: Float, color: Int = col(R.color.text), bold: Boolean = false) =
        TextView(this).apply {
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun title(s: String) = tv(16f, bold = true).apply { text = s; setPadding(0, 0, 0, dp(8)) }

    private fun cardOf(padH: Int, padV: Int, views: Array<out View>) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(col(R.color.card))
        elevation = dp(2).toFloat()
        setPadding(dp(padH), dp(padV), dp(padH), dp(padV))
        layoutParams = lp(bottom = 12)
        views.forEach { addView(it) }
    }
    private fun card(vararg views: View) = cardOf(16, 16, views)
    private fun listCard(vararg views: View) = cardOf(16, 4, views)

    private fun divider() = View(this).apply {
        setBackgroundColor(col(R.color.track))
        layoutParams = LinearLayout.LayoutParams(MATCH, dp(1))
    }

    private fun styleButton(b: Button, filled: Boolean) {
        b.isAllCaps = false
        b.stateListAnimator = null
        b.textSize = 16f
        if (filled) {
            b.background = rounded(col(R.color.primary), 28)
            b.setTextColor(col(R.color.on_primary))
        } else {
            b.background = rounded(col(R.color.primary_soft), 28)
            b.setTextColor(col(R.color.primary))
        }
    }

    private fun tile(icon: String, label: String): Pair<LinearLayout, TextView> {
        val value = tv(20f, bold = true).apply { gravity = Gravity.CENTER; text = "0" }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(col(R.color.card), 18)
            elevation = dp(2).toFloat()
            setPadding(dp(6), dp(14), dp(6), dp(14))
            addView(tv(22f).apply { text = icon; gravity = Gravity.CENTER })
            addView(value)
            addView(tv(12f, col(R.color.text_sub)).apply { text = label; gravity = Gravity.CENTER })
        }
        return box to value
    }

    private fun tileRow(vararg tiles: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = lp(bottom = 12)
        tiles.forEachIndexed { i, t ->
            addView(t, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                leftMargin = if (i == 0) 0 else dp(5)
                rightMargin = if (i == tiles.size - 1) 0 else dp(5)
            })
        }
    }

    private fun page(vararg views: View): ScrollView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
            views.forEach { addView(it) }
        }
        return ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(box) }
    }

    private fun applyTheme() = AppCompatDelegate.setDefaultNightMode(
        when (tracker.themeMode) {
            1 -> AppCompatDelegate.MODE_NIGHT_NO
            2 -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        })

    // ---------------- screens ----------------
    private fun buildHome(): View {
        dateText = tv(14f, col(R.color.text_sub))
        statusChip = tv(13f, col(R.color.primary), bold = true).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(tv(28f, bold = true).apply { text = "Today" })
            addView(dateText)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(statusChip)
        }

        ring = ProgressRingView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(260), dp(260)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(16); bottomMargin = dp(8)
            }
        }
        streakChip = tv(14f, col(R.color.text_sub)).apply {
            gravity = Gravity.CENTER
            layoutParams = lp(bottom = 12)
        }
        toggle = Button(this).apply { layoutParams = lp(h = dp(54), bottom = 16) }

        val (t1, v1) = tile("🔥", "kcal")
        val (t2, v2) = tile("📍", "km")
        val (t3, v3) = tile("⏱", "min active")
        calVal = v1; distVal = v2; timeVal = v3

        timerText = tv(28f, bold = true).apply { text = "No walk in progress"; setPadding(0, 0, 0, dp(12)) }
        sessionBtn = Button(this).apply { layoutParams = lp(h = dp(48)) }
        val walkCard = card(title("Walk session"), timerText, sessionBtn)

        homeChart = BarChartView(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH, dp(190)) }
        val weekCard = card(title("Last 7 days"), homeChart)

        return page(header, ring, streakChip, toggle, tileRow(t1, t2, t3), walkCard, weekCard)
    }

    private fun buildReport(): View {
        val (t1, v1) = tile("📅", "this week")
        val (t2, v2) = tile("🗓", "this month")
        val (t3, v3) = tile("📈", "daily average")
        weekVal = v1; monthVal = v2; avgVal = v3
        weekVal.textSize = 17f; monthVal.textSize = 17f; avgVal.textSize = 17f

        bestText = tv(13f, col(R.color.text_sub)).apply { setPadding(0, 0, 0, dp(4)) }
        reportChart = BarChartView(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH, dp(200)) }
        val chartCard = card(title("Last 7 days"), bestText, reportChart)

        badgesText = tv(15f).apply { setLineSpacing(0f, 1.2f) }
        val badgeCard = card(title("Weekly goal badges"), badgesText)

        val prev = tv(28f, col(R.color.primary), true).apply {
            text = "‹"; setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { month = month.minusMonths(1); renderCalendar() }
        }
        nextBtn = tv(28f, col(R.color.primary), true).apply {
            text = "›"; setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener {
                if (month < YearMonth.now()) { month = month.plusMonths(1); renderCalendar() }
            }
        }
        calTitle = tv(17f, bold = true).apply { gravity = Gravity.CENTER }
        val calHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(prev)
            addView(calTitle, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(nextBtn)
        }
        calendar = MonthCalendarView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(300))
            onDayTap = { d, n ->
                Toast.makeText(this@MainActivity, "%s: %,d steps".format(d, n),
                    Toast.LENGTH_SHORT).show()
            }
        }
        val calCard = card(calHeader, calendar)

        sessionsText = tv(14f).apply { setLineSpacing(0f, 1.25f) }
        val walksCard = card(title("Recent walks"), sessionsText)

        return page(tv(28f, bold = true).apply { text = "Report"; setPadding(0, 0, 0, dp(12)) },
            tileRow(t1, t2, t3), chartCard, badgeCard, calCard, walksCard)
    }

    private fun settingRow(name: String, value: String, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(14))
            addView(tv(16f).apply { text = name }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(tv(15f, col(R.color.text_sub)).apply { text = value })
            setOnClickListener { onClick() }
        }

    private fun buildSettings() {
        settingsBox.removeAllViews()
        settingsBox.addView(tv(28f, bold = true).apply { text = "Settings"; setPadding(0, 0, 0, dp(12)) })

        val goalRow = settingRow("Daily goal", "%,d steps  ›".format(tracker.goal)) {
            askNumber("Daily goal (steps)", tracker.goal, 100..200000) { tracker.goal = it }
        }
        val heightRow = settingRow("Height", "${tracker.heightCm} cm  ›") {
            askNumber("Height (cm)", tracker.heightCm, 50..250) { tracker.heightCm = it }
        }
        val weightRow = settingRow("Weight", "${tracker.weightKg} kg  ›") {
            askNumber("Weight (kg)", tracker.weightKg, 20..300) { tracker.weightKg = it }
        }
        settingsBox.addView(listCard(goalRow, divider(), heightRow, divider(), weightRow))

        val themeRow = settingRow("Theme",
            listOf("System", "Light", "Dark")[tracker.themeMode] + "  ›") {
            tracker.themeMode = (tracker.themeMode + 1) % 3
            applyTheme()                       // restarts the screen in the new theme
        }
        val liveSwitch = Switch(this).apply {
            isChecked = tracker.liveNotif
            setOnCheckedChangeListener { _, on ->
                tracker.liveNotif = on
                if (tracker.isRunning) {
                    if (on) startLive() else stopService(Intent(this@MainActivity, StepService::class.java))
                }
            }
        }
        val liveText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(tv(16f).apply { text = "Live notification" })
            addView(tv(12f, col(R.color.text_sub)).apply { text = "Shows steps in the status bar · uses more battery" })
        }
        val liveRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            addView(liveText, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(liveSwitch)
        }
        settingsBox.addView(listCard(themeRow, divider(), liveRow))

        val exportRow = settingRow("Export CSV", "›") { exporter.launch("steps_${LocalDate.now()}.csv") }
        val resetRow = settingRow("Reset all history", "") {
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
        (resetRow.getChildAt(0) as TextView).setTextColor(0xFFE53935.toInt())
        settingsBox.addView(listCard(exportRow, divider(), resetRow))
    }

    private fun askNumber(titleText: String, current: Int, range: IntRange, onSave: (Int) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(current.toString())
            setSelection(text.length)
        }
        val box = FrameLayout(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input)
        }
        AlertDialog.Builder(this).setTitle(titleText).setView(box)
            .setPositiveButton("Save") { _, _ ->
                input.text.toString().toIntOrNull()?.takeIf { it in range }?.let(onSave)
                buildSettings()
                StepSensor.readOnce(this) { refresh(it) }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun buildTabBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ColorDrawable(col(R.color.card))
            elevation = dp(8).toFloat()
            setPadding(0, dp(8), 0, dp(8))
        }
        listOf("🏠" to "Home", "📊" to "Report", "⚙️" to "Settings").forEachIndexed { i, pair ->
            val ic = tv(22f).apply { text = pair.first; gravity = Gravity.CENTER }
            val lb = tv(12f, col(R.color.text_sub), true).apply { text = pair.second; gravity = Gravity.CENTER }
            tabIcons.add(ic); tabLabels.add(lb)
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setOnClickListener { selectTab(i) }
                addView(ic); addView(lb)
            }
            bar.addView(tab, LinearLayout.LayoutParams(0, WRAP, 1f))
        }
        return bar
    }

    private fun selectTab(i: Int) {
        currentTab = i
        pages.forEachIndexed { idx, v -> v.visibility = if (idx == i) View.VISIBLE else View.GONE }
        tabLabels.forEachIndexed { idx, t ->
            t.setTextColor(col(if (idx == i) R.color.primary else R.color.text_sub))
            tabIcons[idx].alpha = if (idx == i) 1f else 0.45f
        }
    }

    // ---------------- lifecycle ----------------
    override fun onCreate(b: Bundle?) {
        tracker = StepTracker(this)
        applyTheme()                           // before super so there is no flicker
        super.onCreate(b)

        val perms = mutableListOf(Manifest.permission.ACTIVITY_RECOGNITION)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permissions.launch(perms.toTypedArray())

        val content = FrameLayout(this)
        pages.add(buildHome())
        pages.add(buildReport())
        settingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        buildSettings()
        pages.add(page(settingsBox))
        pages.forEach { content.addView(it) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(col(R.color.bg))
            addView(content, LinearLayout.LayoutParams(MATCH, 0, 1f))
            addView(buildTabBar(), LinearLayout.LayoutParams(MATCH, WRAP))
        }
        setContentView(root)
        selectTab(b?.getInt("tab") ?: 0)

        toggle.setOnClickListener {
            if (!hasActivityRecognitionPermission()) {
                requestActivityRecognitionPermission()
                return@setOnClickListener
            }
            StepSensor.readOnce(this) { current ->
                if (tracker.isRunning) {
                    tracker.pause(current)
                    VehicleDetector.stop(this)
                    stopService(Intent(this, StepService::class.java))
                } else {
                    tracker.start(current)
                    VehicleDetector.start(this)
                    if (tracker.liveNotif) startLive()
                }
                refresh(current)
            }
        }

        sessionBtn.setOnClickListener {
            if (!hasActivityRecognitionPermission()) {
                requestActivityRecognitionPermission()
                return@setOnClickListener
            }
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
                        if (tracker.liveNotif) startLive()
                    }
                }
                refresh(current)
            }
        }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putInt("tab", currentTab)
    }

    private fun startLive() =
        ContextCompat.startForegroundService(this, Intent(this, StepService::class.java))

    private fun hasActivityRecognitionPermission() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun requestActivityRecognitionPermission() {
        permissions.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION))
    }

    override fun onResume() {
        super.onResume()
        StepSensor.readOnce(this) { refresh(it) }
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    // ---------------- data -> UI ----------------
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
        val canGoNext = month < YearMonth.now()
        nextBtn.isEnabled = canGoNext
        nextBtn.alpha = if (canGoNext) 1f else 0.3f
    }

    private fun badge(met: Int, need: Int, icon: String) =
        if (met >= need) "$icon $need days" else "🔒 $need days"

    private fun refresh(current: Long) {
        lastCurrent = current
        tracker.checkpoint(current)
        val total = tracker.todayTotal(current)
        val goal = tracker.goal
        val pct = (total * 100 / goal).toInt()

        dateText.text = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d"))

        val (label, fg, bg) = when {
            !tracker.isRunning -> Triple("Paused", col(R.color.text_sub), col(R.color.track))
            tracker.inVehicle -> Triple("In vehicle", 0xFFFF9800.toInt(), 0x33FF9800)
            else -> Triple("● Counting", col(R.color.primary), col(R.color.primary_soft))
        }
        statusChip.text = label
        statusChip.setTextColor(fg)
        statusChip.background = rounded(bg, 16)

        ring.caption = if (total >= goal) "Goal reached 🎉" else "of %,d steps".format(goal)
        ring.update(total, goal)
        streakChip.text = "🔥 ${tracker.streak(current)} day streak   ·   $pct% of goal"

        calVal.text = tracker.calories(total).toInt().toString()
        distVal.text = "%.2f".format(tracker.distanceKm(total))
        timeVal.text = (total / 100).toString()          // rough estimate: ~100 steps per minute

        toggle.text = if (tracker.isRunning) "Pause" else "Start tracking"
        styleButton(toggle, !tracker.isRunning)

        shownSessionSteps = if (tracker.sessionActive) tracker.sessionSteps(current) else 0
        sessionBtn.text = if (tracker.sessionActive) "End walk" else "Start walk"
        styleButton(sessionBtn, !tracker.sessionActive)
        timerText.text = if (tracker.sessionActive) {
            "${duration(System.currentTimeMillis() - tracker.sessionStart)}  ·  $shownSessionSteps steps"
        } else "No walk in progress"

        val days = tracker.last7(current).map { (d, n) ->
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) to n
        }
        homeChart.goal = goal; homeChart.data = days
        reportChart.goal = goal; reportChart.data = days

        weekVal.text = "%,d".format(tracker.weekTotal(current))
        monthVal.text = "%,d".format(tracker.monthTotal(current))
        avgVal.text = "%,d".format(tracker.avg7(current))
        bestText.text = "Best day: %,d steps".format(tracker.bestDay(current))

        val met = tracker.daysGoalMetThisWeek(current)
        badgesText.text = "You reached your goal on $met of 7 days this week.\n" +
            "${badge(met, 3, "🥉")}     ${badge(met, 5, "🥈")}     ${badge(met, 7, "🥇")}"

        val fmt = DateTimeFormatter.ofPattern("MMM d, HH:mm")
        sessionsText.text = tracker.sessions().takeLast(5).reversed().joinToString("\n") { s ->
            val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.start), ZoneId.systemDefault())
            "${fmt.format(t)} · ${duration(s.durationMs)} · ${s.steps} steps · " +
                "%.2f km".format(tracker.distanceKm(s.steps))
        }.ifEmpty { "No walks yet. Tap Start walk on the Home tab." }

        renderCalendar()
        StepWidget.render(this, current)
    }
}
