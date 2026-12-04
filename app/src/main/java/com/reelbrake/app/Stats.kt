package com.reelbrake.app

import android.content.Context
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Scroll odometer and the weekly "Brain-rot Wrapped" numbers. */
object Stats {
    /** One reel swipe moves the feed about one screen height. */
    fun screenHeightMeters(ctx: Context): Double {
        val m = ctx.resources.displayMetrics
        return m.heightPixels / m.ydpi.toDouble() * 0.0254
    }

    fun meters(ctx: Context, reels: Int) = reels * screenHeightMeters(ctx)

    fun formatDistance(m: Double): String =
        if (m >= 1000) "%.2f km".format(m / 1000) else "%.0f m".format(m)

    private val LANDMARKS = listOf(
        "Burj Khalifas" to 828.0,
        "Eiffel Towers" to 330.0,
        "Qutub Minars" to 73.0,
        "cricket pitches" to 20.12,
    )

    /** "about 2.3 Eiffel Towers", picking the biggest landmark the distance passes. */
    fun compare(m: Double): String {
        if (m < 1) return "Not even a metre yet."
        val (name, h) = LANDMARKS.firstOrNull { m >= it.second } ?: LANDMARKS.last()
        return "That's %.1f %s tall.".format(m / h, name)
    }

    fun formatTime(secs: Long): String {
        val h = secs / 3600
        val min = (secs % 3600) / 60
        return if (h > 0) "${h}h ${min}m" else "${min}m"
    }

    data class Week(
        val reels: Int,
        val seconds: Long,
        val meters: Double,
        val worstDay: String,
        val worstDayReels: Int,
        val topApp: String?,
        val problemsPaid: Int,
        val daysUnderLimit: Int,
        val lastWeekReels: Int,
    )

    fun week(ctx: Context): Week {
        val today = LocalDate.now()
        val days = (0..6).map { today.minusDays(it.toLong()) }
        val perDay = days.associateWith { Store.reels(ctx, it.toString()) }
        val worst = perDay.maxBy { it.value }
        val byApp = mutableMapOf<String, Int>()
        days.forEach { d ->
            Store.reelsByApp(ctx, d.toString()).forEach { (pkg, n) -> byApp[pkg] = (byApp[pkg] ?: 0) + n }
        }
        val top = byApp.filter { it.value > 0 }.maxByOrNull { it.value }?.key
        val limit = Store.limit(ctx)
        val total = perDay.values.sum()
        return Week(
            reels = total,
            seconds = days.sumOf { Store.seconds(ctx, it.toString()) },
            meters = meters(ctx, total),
            worstDay = worst.key.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
            worstDayReels = worst.value,
            topApp = top?.let { Store.APPS[it] },
            problemsPaid = days.sumOf { Store.problemsPaid(ctx, it.toString()) },
            daysUnderLimit = perDay.values.count { it <= limit },
            lastWeekReels = (7..13).sumOf { Store.reels(ctx, today.minusDays(it.toLong()).toString()) },
        )
    }

    fun shareText(w: Week): String = buildString {
        appendLine("🧠 My Brain-rot Wrapped (last 7 days)")
        appendLine("📱 ${w.reels} reels · ${formatTime(w.seconds)}")
        appendLine("📏 Scrolled ${formatDistance(w.meters)}. ${compare(w.meters)}")
        appendLine("😵 Worst day: ${w.worstDay} (${w.worstDayReels} reels)")
        w.topApp?.let { appendLine("🏆 Top feed: $it") }
        appendLine("💻 LeetCode problems paid as reel tax: ${w.problemsPaid}")
        appendLine("✅ Days under my limit: ${w.daysUnderLimit}/7")
        append("Tracked with ReelBrake")
    }
}
