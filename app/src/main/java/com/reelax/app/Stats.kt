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
        append("Reelax. You've scrolled enough.")
    }
}
