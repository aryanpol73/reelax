package com.reelbrake.app

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate

/** Everything ReelBrake remembers, kept on the phone in SharedPreferences. */
object Store {
    /** Apps we watch, with the label shown in the UI. */
    val APPS = linkedMapOf(
        "com.instagram.android" to "Instagram Reels",
        "com.google.android.youtube" to "YouTube Shorts",
        "com.facebook.katana" to "Facebook Reels",
        "com.snapchat.android" to "Snapchat Spotlight",
    )

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("reelbrake", Context.MODE_PRIVATE)

    fun today(): String = LocalDate.now().toString()

    // ---- counts ----
    fun addReel(ctx: Context, pkg: String) {
        val key = "reels_${today()}_$pkg"
        val p = prefs(ctx)
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply()
    }

    fun reelsByApp(ctx: Context, date: String = today()): Map<String, Int> =
        APPS.keys.associateWith { prefs(ctx).getInt("reels_${date}_$it", 0) }

    fun reels(ctx: Context, date: String = today()): Int = reelsByApp(ctx, date).values.sum()

    fun addSeconds(ctx: Context, secs: Long) {
        val key = "secs_${today()}"
        val p = prefs(ctx)
        p.edit().putLong(key, p.getLong(key, 0) + secs).apply()
    }

    fun seconds(ctx: Context, date: String = today()): Long = prefs(ctx).getLong("secs_$date", 0)

    // ---- reel tax ----
    fun bonus(ctx: Context, date: String = today()): Int = prefs(ctx).getInt("bonus_$date", 0)
    fun problemsPaid(ctx: Context, date: String = today()): Int = prefs(ctx).getInt("paid_$date", 0)

    fun claimedIds(ctx: Context): Set<String> = prefs(ctx).getStringSet("claimed", emptySet()) ?: emptySet()

    /** Records newly claimed LeetCode submissions and grants their reels. */
    fun claim(ctx: Context, ids: List<String>) {
        if (ids.isEmpty()) return
        val p = prefs(ctx)
        val d = today()
        p.edit()
            .putStringSet("claimed", claimedIds(ctx) + ids)
            .putInt("bonus_$d", bonus(ctx) + ids.size * reelsPerProblem(ctx))
            .putInt("paid_$d", problemsPaid(ctx) + ids.size)
            .apply()
    }

    /** Reels allowed today: the daily limit plus whatever the reel tax unlocked. */
    fun allowance(ctx: Context): Int = limit(ctx) + bonus(ctx)

    // ---- settings ----
    fun limit(ctx: Context) = prefs(ctx).getInt("limit", 30)
    fun setLimit(ctx: Context, v: Int) = prefs(ctx).edit().putInt("limit", v).apply()

    fun friction(ctx: Context) = prefs(ctx).getBoolean("friction", true)
    fun setFriction(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("friction", v).apply()

    /** How many reels past the limit growing friction allows before the hard lock. 0 = lock at once. */
    fun lockAfter(ctx: Context) = prefs(ctx).getInt("lockAfter", 10)
    fun setLockAfter(ctx: Context, v: Int) = prefs(ctx).edit().putInt("lockAfter", v).apply()

    fun reelsPerProblem(ctx: Context) = prefs(ctx).getInt("perProblem", 10)
    fun setReelsPerProblem(ctx: Context, v: Int) = prefs(ctx).edit().putInt("perProblem", v).apply()

    fun leetcodeUser(ctx: Context) = prefs(ctx).getString("lcUser", "") ?: ""
    fun setLeetcodeUser(ctx: Context, v: String) = prefs(ctx).edit().putString("lcUser", v.trim()).apply()
}
