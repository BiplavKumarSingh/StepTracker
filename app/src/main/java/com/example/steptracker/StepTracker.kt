package com.example.steptracker

import android.content.Context
import java.time.*
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class Session(val start: Long, val end: Long, val steps: Long) {
    val durationMs get() = end - start
}

class StepTracker(context: Context) {
    private val prefs = context.getSharedPreferences("steps", Context.MODE_PRIVATE)

    private var baseline: Long                       // -1 = not counting right now
        get() = prefs.getLong("baseline", -1)
        set(v) = prefs.edit().putLong("baseline", v).apply()

    var isRunning: Boolean
        get() = prefs.getBoolean("running", false)
        private set(v) = prefs.edit().putBoolean("running", v).apply()

    var inVehicle: Boolean
        get() = prefs.getBoolean("vehicle", false)
        private set(v) = prefs.edit().putBoolean("vehicle", v).apply()

    // Settings
    var goal: Int
        get() = prefs.getInt("goal", 8000)
        set(v) = prefs.edit().putInt("goal", v).apply()
    var heightCm: Int
        get() = prefs.getInt("height", 170)
        set(v) = prefs.edit().putInt("height", v).apply()
    var weightKg: Int
        get() = prefs.getInt("weight", 70)
        set(v) = prefs.edit().putInt("weight", v).apply()

    var themeMode: Int                           // 0 = system, 1 = light, 2 = dark
        get() = prefs.getInt("theme", 0)
        set(v) = prefs.edit().putInt("theme", v).apply()

    var liveNotif: Boolean
        get() = prefs.getBoolean("live", false)
        set(v) = prefs.edit().putBoolean("live", v).apply()

    // Walk session state
    val sessionActive: Boolean get() = prefs.getBoolean("sActive", false)
    val sessionStart: Long get() = prefs.getLong("sStart", 0)

    private fun delta(current: Long) =
        if (current >= baseline) current - baseline else current   // reboot case

    fun stepsOn(d: LocalDate) = prefs.getLong("day:$d", 0)

    // Adds steps counted since the last checkpoint to today's total (and the active walk)
    fun checkpoint(current: Long) {
        if (baseline < 0) return
        val d = delta(current)
        if (d > 0) {
            val today = LocalDate.now()
            val e = prefs.edit().putLong("day:$today", stepsOn(today) + d)
            if (sessionActive) e.putLong("sSteps", prefs.getLong("sSteps", 0) + d)
            e.apply()
        }
        baseline = current
    }

    fun start(current: Long) { isRunning = true; inVehicle = false; baseline = current }

    fun pause(current: Long) {
        checkpoint(current)
        saveSession()                       // pausing also ends the walk
        baseline = -1; isRunning = false; inVehicle = false
    }

    fun enterVehicle(current: Long) { checkpoint(current); baseline = -1; inVehicle = true }

    fun exitVehicle(current: Long) {
        inVehicle = false
        if (isRunning) baseline = current
    }

    // ---------- Walk sessions ----------
    fun startSession(current: Long) {
        if (isRunning) checkpoint(current) else start(current)
        prefs.edit().putBoolean("sActive", true)
            .putLong("sStart", System.currentTimeMillis())
            .putLong("sSteps", 0).apply()
    }

    fun endSession(current: Long): Session? { checkpoint(current); return saveSession() }

    fun sessionSteps(current: Long) =
        prefs.getLong("sSteps", 0) + if (baseline >= 0) delta(current) else 0

    private fun saveSession(): Session? {
        if (!sessionActive) return null
        val s = Session(sessionStart, System.currentTimeMillis(), prefs.getLong("sSteps", 0))
        val old = prefs.getString("sessions", "")!!
        prefs.edit().putString("sessions", old + "${s.start},${s.end},${s.steps}\n")
            .putBoolean("sActive", false).putLong("sSteps", 0).apply()
        return s
    }

    fun sessions(): List<Session> =
        prefs.getString("sessions", "")!!.lines().mapNotNull { line ->
            val p = line.split(",")
            if (p.size == 3) runCatching { Session(p[0].toLong(), p[1].toLong(), p[2].toLong()) }.getOrNull()
            else null
        }

    // ---------- Totals ----------
    fun todayTotal(current: Long) =
        stepsOn(LocalDate.now()) + if (baseline >= 0) delta(current) else 0

    fun dayTotal(d: LocalDate, current: Long) =
        if (d == LocalDate.now()) todayTotal(current) else stepsOn(d)

    // Last 7 days, oldest first
    fun last7(current: Long): List<Pair<LocalDate, Long>> =
        (6 downTo 0).map { i ->
            val d = LocalDate.now().minusDays(i.toLong())
            d to dayTotal(d, current)
        }

    private fun rangeTotal(from: LocalDate, current: Long): Long {
        var sum = 0L
        var d = from
        val today = LocalDate.now()
        while (!d.isAfter(today)) { sum += dayTotal(d, current); d = d.plusDays(1) }
        return sum
    }

    fun weekTotal(current: Long) =
        rangeTotal(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), current)

    fun monthTotal(current: Long) = rangeTotal(LocalDate.now().withDayOfMonth(1), current)

    // Days since Monday (including today) that reached the goal
    fun daysGoalMetThisWeek(current: Long): Int {
        val today = LocalDate.now()
        var d = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var n = 0
        while (!d.isAfter(today)) { if (dayTotal(d, current) >= goal) n++; d = d.plusDays(1) }
        return n
    }

    fun bestDay(current: Long): Long {
        val saved = prefs.all.filterKeys { it.startsWith("day:") }
            .values.filterIsInstance<Long>().maxOrNull() ?: 0L
        return maxOf(saved, todayTotal(current))
    }

    fun avg7(current: Long) = last7(current).sumOf { it.second } / 7

    // Consecutive days that reached the goal. Today counts once reached;
    // until then the streak is kept alive from yesterday.
    fun streak(current: Long): Int {
        var d = LocalDate.now()
        if (todayTotal(current) < goal) d = d.minusDays(1)
        var n = 0
        while (n < 3650 && dayTotal(d, current) >= goal) { n++; d = d.minusDays(1) }
        return n
    }

    fun distanceKm(steps: Long) = steps * heightCm * 0.415 / 100000.0
    fun calories(steps: Long) = steps * 0.00057 * weightKg

    fun shouldNotifyGoal(total: Long): Boolean {
        val today = LocalDate.now().toString()
        if (total >= goal && prefs.getString("notified", "") != today) {
            prefs.edit().putString("notified", today).apply()
            return true
        }
        return false
    }

    // ---------- CSV export ----------
    fun csv(current: Long): String {
        val sb = StringBuilder("date,steps,distance_km,calories\n")
        val today = LocalDate.now()
        val days = prefs.all.keys.filter { it.startsWith("day:") }
            .map { LocalDate.parse(it.removePrefix("day:")) }
            .toMutableSet().apply { add(today) }.sorted()
        for (d in days) {
            val n = dayTotal(d, current)
            sb.append(String.format(Locale.US, "%s,%d,%.2f,%d\n", d, n, distanceKm(n), calories(n).toInt()))
        }
        sb.append("\nwalk_start,walk_end,duration_min,steps,distance_km\n")
        val zone = ZoneId.systemDefault()
        for (s in sessions()) {
            val a = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.start), zone)
            val b = LocalDateTime.ofInstant(Instant.ofEpochMilli(s.end), zone)
            sb.append(String.format(Locale.US, "%s,%s,%d,%d,%.2f\n",
                a, b, s.durationMs / 60000, s.steps, distanceKm(s.steps)))
        }
        return sb.toString()
    }

    fun reset() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("day:") }.forEach { e.remove(it) }
        e.remove("sessions").remove("notified")
            .putBoolean("sActive", false).putLong("sSteps", 0)
            .putBoolean("running", false).putBoolean("vehicle", false)
            .putLong("baseline", -1).apply()
    }
}
