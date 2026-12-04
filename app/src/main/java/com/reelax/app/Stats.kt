package com.reelax.app

import android.content.Context
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Scroll odometer, history and the weekly "Brain-rot Wrapped". */
object Stats {
    /** One reel swipe moves the feed about one screen height. */
    fun meters(ctx: Context, reels: Int): Double {
        val m = ctx.resources.displayMetrics
        return reels * (m.heightPixels / m.ydpi.toDouble() * 0.0254)
    }

    fun formatDistance(m: Double): String =
        if (m >= 1000) "%.2f km".format(m / 1000) else "%.0f m".format(m)

    private val LANDMARKS = listOf(
        "Burj Khalifas" to 828.0,
        "Eiffel Towers" to 330.0,
        "Qutub Minars" to 73.0,
        "cricket pitches" to 20.12,
    )

    fun compare(m: Double): String {
        if (m < 1) return "Not even a metre yet. Keep it that way."
        val (name, h) = LANDMARKS.firstOrNull { m >= it.second } ?: LANDMARKS.last()
        return "That's %.1f %s.".format(m / h, name)
    }

    /** Odometer reading split into digits and a unit: "1.84" to "km", or "640" to "m". */
    fun odometer(m: Double): Pair<String, String> =
        if (m >= 1000) "%.2f".format(Locale.US, m / 1000) to "km" else "%.0f".format(Locale.US, m) to "m"

    /** A short comparison; [i] cycles through the landmarks that make sense at this distance. */
    fun compareShort(m: Double, i: Int): String {
        if (m < 1) return "not a metre yet"
        val opts = LANDMARKS.filter { m >= it.second * 0.5 }.ifEmpty { listOf(LANDMARKS.last()) }
        val (name, h) = opts[Math.floorMod(i, opts.size)]
        return "about %.1f %s".format(m / h, name)
    }

    /** Total reels in the week ending [weeksAgo] weeks before today (0 = the last 7 days). */
    fun weekReels(weeksAgo: Int): Int {
        val end = LocalDate.now().minusDays(7L * weeksAgo)
        return (0..6).sumOf { Store.reels(end.minusDays(it.toLong()).toString()) }
    }

    fun weekByApp(weeksAgo: Int): Map<String, Int> {
        val end = LocalDate.now().minusDays(7L * weeksAgo)
        val out = mutableMapOf<String, Int>()
        (0..6).forEach { i -> Store.reelsByApp(end.minusDays(i.toLong()).toString()).forEach { (k, v) -> out[k] = (out[k] ?: 0) + v } }
        return out
    }

    /** Reels by weekday (0 = Monday) and hour over the last [days] days. */
    fun heatmap(days: Int = 28): Array<IntArray> {
        val out = Array(7) { IntArray(24) }
        val today = LocalDate.now()
        (0 until days).forEach { i ->
            val d = today.minusDays(i.toLong())
            val h = Store.reelsByHour(d.toString())
            val row = out[d.dayOfWeek.value - 1]
            for (k in 0..23) row[k] += h[k]
        }
        return out
    }

    /** The busiest hour over the last [days] days, or null with no hourly data. */
    fun peakHour(days: Int = 7): Int? {
        val sums = IntArray(24)
        heatmap(days).forEach { row -> for (k in 0..23) sums[k] += row[k] }
        val best = sums.indices.maxBy { sums[it] }
        return best.takeIf { sums[it] > 0 }
    }

    fun hourLabel(h: Int): String = "%02d:00".format(h)

    /** Reels per app on [date]'s day for the last [n] days, oldest first. */
    fun appHistory(pkg: String, n: Int): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        return (n - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (Store.reelsByApp(it.toString())[pkg] ?: 0) }
    }

    fun formatTime(secs: Long): String {
        val h = secs / 3600
        val min = (secs % 3600) / 60
        return if (h > 0) "${h}h ${min}m" else "${min}m"
    }

    /** Reels per day for the last [n] days, oldest first. */
    fun history(n: Int = 7): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        return (n - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { it to Store.reels(it.toString()) }
    }

    /** Reels per app over the last 7 days. */
    fun weekByApp(): Map<String, Int> {
        val today = LocalDate.now()
        val out = mutableMapOf<String, Int>()
        (0..6).forEach { i -> Store.reelsByApp(today.minusDays(i.toLong()).toString()).forEach { (k, v) -> out[k] = (out[k] ?: 0) + v } }
        return out
    }

    fun dayLabel(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())

    data class Week(
        val reels: Int,
        val seconds: Long,
        val meters: Double,
        val worstDay: String,
        val worstDayReels: Int,
        val topApp: String?,
        val goalsDone: Int,
        val reelsEarned: Int,
        val daysUnderLimit: Int,
        val lastWeekReels: Int,
        val streak: Int,
    )

    fun week(ctx: Context): Week {
        val today = LocalDate.now()
        val days = (0..6).map { today.minusDays(it.toLong()).toString() }
        val perDay = days.associateWith { Store.reels(it) }
        val worst = perDay.maxBy { it.value }
        val byApp = mutableMapOf<String, Int>()
        days.forEach { d -> Store.reelsByApp(d).forEach { (pkg, n) -> byApp[pkg] = (byApp[pkg] ?: 0) + n } }
        val total = perDay.values.sum()
        val earned = days.flatMap { Store.earned(it) }
        return Week(
            reels = total,
            seconds = days.sumOf { Store.seconds(it) },
            meters = meters(ctx, total),
            worstDay = LocalDate.parse(worst.key).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            worstDayReels = worst.value,
            topApp = byApp.maxByOrNull { it.value }?.key?.let { Store.APPS[it] },
            goalsDone = earned.size,
            reelsEarned = earned.sumOf { it.reels },
            daysUnderLimit = perDay.values.count { it <= Store.limit() },
            lastWeekReels = (7..13).sumOf { Store.reels(today.minusDays(it.toLong()).toString()) },
            streak = Store.streak(),
        )
    }

    fun shareText(w: Week): String = buildString {
        appendLine("👑 My Reelax Wrapped (last 7 days)")
        appendLine("📱 ${w.reels} reels · ${formatTime(w.seconds)}")
        appendLine("📏 Scrolled ${formatDistance(w.meters)}. ${compare(w.meters)}")
        appendLine("😵 Worst day: ${w.worstDay} (${w.worstDayReels} reels)")
        weekByApp().entries.sortedByDescending { it.value }.forEach { (pkg, n) -> appendLine("   • ${Store.APPS[pkg] ?: pkg}: $n") }
        w.topApp?.let { appendLine("🏆 Top feed: $it") }
        appendLine("🎯 Goals completed to earn reels: ${w.goalsDone}")
        appendLine("✅ Days under my limit: ${w.daysUnderLimit}/7 · streak ${w.streak}")
        append("Reelax. Time, well kept.")
    }
}
