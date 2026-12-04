package com.reelax.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

enum class GoalType(val label: String, val verified: Boolean) {
    LEETCODE("LeetCode", true),
    GITHUB("GitHub", true),
    FOCUS("Focus session", true),
    CUSTOM("Custom goal", false),
}

/** Something the user does to earn reels. [param] is a username, minutes, or empty. */
data class Goal(
    val id: String,
    val type: GoalType,
    val title: String,
    val param: String,
    val reward: Int,
    val maxPerDay: Int,
)

data class Earned(val goalId: String, val title: String, val reels: Int)

/**
 * All Reelax state, kept in memory and saved encrypted through [Vault].
 * The service and the app run in one process, so they share this object.
 */
object Store {
    /** Short-video apps Reelax can watch. */
    val APPS = linkedMapOf(
        "com.instagram.android" to "Instagram",
        "com.google.android.youtube" to "YouTube Shorts",
        "com.facebook.katana" to "Facebook",
        "com.snapchat.android" to "Snapchat",
        "in.mohalla.video" to "Moj",
        "com.eterno.shortvideos" to "Josh",
        "in.mohalla.sharechat" to "ShareChat",
        "com.zhiliaoapp.musically" to "TikTok",
    )

    private lateinit var app: Context
    private var root = JSONObject()
    private val handler = Handler(Looper.getMainLooper())
    private var saveQueued = false

    /** Recent detection notes for the Diagnostics screen. Memory only, never saved. */
    val diagnostics = ArrayDeque<String>()

    @Synchronized
    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        root = Vault.read(app)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        migrate()
    }

    /**
     * 0.3 had no onboarding, so anyone updating from it has no "onboarded" flag. They already
     * set Reelax up, so don't walk them through it again (its line step skips the next-day wait).
     * "v" marks data written by 0.4 or later.
     */
    private fun migrate() {
        if (root.has("v")) return
        val existing = root.length() > 0
        if (existing && !cfg.has("onboarded")) cfg.put("onboarded", true)
        root.put("v", 4)
        if (existing) changed()
    }

    // ------------------------------------------------------------ persistence

    private fun changed() {
        if (saveQueued) return
        saveQueued = true
        handler.postDelayed({ flush() }, 2000)
    }

    @Synchronized
    fun flush() {
        saveQueued = false
        runCatching { Vault.write(app, root.toString()) }
    }

    @Synchronized
    fun wipeEverything() {
        root = JSONObject().put("v", 4) // a fresh start, not data from before onboarding existed
        Vault.wipe(app)
        diagnostics.clear()
    }

    fun note(s: String) {
        diagnostics.addFirst(s)
        while (diagnostics.size > 60) diagnostics.removeLast()
    }

    // ------------------------------------------------------------ days

    fun today(): String = LocalDate.now().toString()

    private fun obj(parent: JSONObject, key: String): JSONObject =
        parent.optJSONObject(key) ?: JSONObject().also { parent.put(key, it) }

    private fun day(date: String) = obj(obj(root, "days"), date)
    private fun peekDay(date: String): JSONObject? = root.optJSONObject("days")?.optJSONObject(date)

    @Synchronized
    fun addReel(pkg: String) {
        val d = day(today())
        val r = obj(d, "r")
        r.put(pkg, r.optInt(pkg) + 1)
        // Reels per hour of the day, for the peak-hours heatmap.
        val h = obj(d, "h")
        val hour = java.time.LocalTime.now().hour.toString()
        h.put(hour, h.optInt(hour) + 1)
        changed()
    }

    @Synchronized
    fun addSeconds(pkg: String, secs: Long) {
        val s = obj(day(today()), "s")
        s.put(pkg, s.optLong(pkg) + secs)
        changed()
    }

    @Synchronized
    fun reelsByApp(date: String = today()): Map<String, Int> {
        val r = peekDay(date)?.optJSONObject("r") ?: return emptyMap()
        return r.keys().asSequence().associateWith { r.optInt(it) }.filterValues { it > 0 }
    }

    fun reels(date: String = today()): Int = reelsByApp(date).values.sum()

    /** Reels per hour (0..23) on [date]. Days recorded before 0.4 have no hourly data. */
    @Synchronized
    fun reelsByHour(date: String = today()): IntArray {
        val out = IntArray(24)
        val h = peekDay(date)?.optJSONObject("h") ?: return out
        h.keys().forEach { k -> k.toIntOrNull()?.takeIf { it in 0..23 }?.let { out[it] = h.optInt(k) } }
        return out
    }

    /** Every day with any record, oldest first. */
    @Synchronized
    fun allDays(): List<String> = root.optJSONObject("days")?.keys()?.asSequence()?.sorted()?.toList().orEmpty()

    @Synchronized
    fun seconds(date: String, pkg: String): Long = peekDay(date)?.optJSONObject("s")?.optLong(pkg) ?: 0

    @Synchronized
    fun seconds(date: String = today()): Long {
        val s = peekDay(date)?.optJSONObject("s") ?: return 0
        return s.keys().asSequence().sumOf { s.optLong(it) }
    }

    @Synchronized
    fun bonus(date: String = today()): Int = peekDay(date)?.optInt("bonus") ?: 0

    @Synchronized
    fun earned(date: String = today()): List<Earned> {
        val a = peekDay(date)?.optJSONArray("earned") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it) }
            .map { Earned(it.getString("g"), it.getString("t"), it.getInt("n")) }
    }

    fun earnedToday(goalId: String) = earned().count { it.goalId == goalId }

    fun allowance(): Int = limit() + bonus()

    /** Days in a row (ending yesterday, or today if already under) that stayed within the limit. */
    fun streak(): Int {
        var d = LocalDate.now().minusDays(1)
        var n = 0
        while (n < 365) {
            val key = d.toString()
            if (peekDay(key) == null || reels(key) > limit()) break
            n++; d = d.minusDays(1)
        }
        return n
    }

    // ------------------------------------------------------------ earning reels

    @Synchronized
    fun isClaimed(id: String): Boolean {
        val a = root.optJSONArray("claimed") ?: return false
        return (0 until a.length()).any { a.getString(it) == id }
    }

    /** Grants a goal's reward once. [proofId] stops the same proof paying twice. */
    @Synchronized
    fun grant(goal: Goal, detail: String, proofId: String?): Boolean {
        if (earnedToday(goal.id) >= goal.maxPerDay) return false
        if (proofId != null) {
            if (isClaimed(proofId)) return false
            val a = root.optJSONArray("claimed") ?: JSONArray().also { root.put("claimed", it) }
            a.put(proofId)
            while (a.length() > 500) a.remove(0)
        }
        val d = day(today())
        d.put("bonus", d.optInt("bonus") + goal.reward)
        val e = d.optJSONArray("earned") ?: JSONArray().also { d.put("earned", it) }
        e.put(JSONObject().put("g", goal.id).put("t", detail).put("n", goal.reward))
        changed()
        return true
    }

    // ------------------------------------------------------------ goals

    @Synchronized
    fun goals(): List<Goal> {
        val a = root.optJSONArray("goals") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            runCatching {
                Goal(o.getString("id"), GoalType.valueOf(o.getString("type")), o.getString("title"),
                    o.optString("param"), o.getInt("reward"), o.getInt("max"))
            }.getOrNull()
        }
    }

    @Synchronized
    fun addGoal(type: GoalType, title: String, param: String, reward: Int, maxPerDay: Int) {
        val a = root.optJSONArray("goals") ?: JSONArray().also { root.put("goals", it) }
        a.put(JSONObject().put("id", UUID.randomUUID().toString()).put("type", type.name).put("title", title)
            .put("param", param).put("reward", reward).put("max", maxPerDay))
        changed()
    }

    @Synchronized
    fun removeGoal(id: String) {
        val a = root.optJSONArray("goals") ?: return
        val kept = JSONArray()
        for (i in 0 until a.length()) if (a.getJSONObject(i).getString("id") != id) kept.put(a.getJSONObject(i))
        root.put("goals", kept)
        changed()
    }

    // ------------------------------------------------------------ focus sessions

    data class Focus(val goalId: String, val endsAt: Long, val broken: Boolean)

    @Synchronized
    fun focus(): Focus? = root.optJSONObject("focus")?.let {
        Focus(it.getString("g"), it.getLong("end"), it.optBoolean("broken"))
    }

    @Synchronized
    fun startFocus(goalId: String, minutes: Int) {
        root.put("focus", JSONObject().put("g", goalId).put("end", System.currentTimeMillis() + minutes * 60_000L))
        changed()
    }

    @Synchronized
    fun breakFocus() {
        val f = root.optJSONObject("focus") ?: return
        if (System.currentTimeMillis() < f.getLong("end") && !f.optBoolean("broken")) {
            f.put("broken", true); changed()
        }
    }

    @Synchronized
    fun clearFocus() { root.remove("focus"); changed() }

    // ------------------------------------------------------------ settings

    private val cfg: JSONObject get() = obj(root, "set")

    private fun int(k: String, def: Int) = cfg.optInt(k, def)
    private fun bool(k: String, def: Boolean) = cfg.optBoolean(k, def)
    @Synchronized private fun put(k: String, v: Any) { cfg.put(k, v); changed() }

    /**
     * Daily limit. Lowering it works at once; raising it only starts tomorrow,
     * so you can't loosen the rules in a weak moment.
     */
    @Synchronized
    fun limit(): Int {
        val pending = cfg.optInt("nextLimit", -1)
        val from = cfg.optString("nextFrom", "")
        if (pending > 0 && from.isNotEmpty() && today() >= from) {
            cfg.put("limit", pending); cfg.remove("nextLimit"); cfg.remove("nextFrom"); changed()
        }
        return int("limit", 30)
    }

    fun pendingLimit(): Int? = cfg.optInt("nextLimit", -1).takeIf { it > 0 }

    @Synchronized
    fun setLimit(v: Int) {
        if (v <= limit()) {
            cfg.put("limit", v); cfg.remove("nextLimit"); cfg.remove("nextFrom")
        } else {
            cfg.put("nextLimit", v); cfg.put("nextFrom", LocalDate.now().plusDays(1).toString())
        }
        changed()
    }

    /**
     * First-run only: set the line directly, with no wait. Once there is history from an
     * earlier day this follows [setLimit], so raising the line still waits until tomorrow.
     */
    @Synchronized
    fun setLimitNow(v: Int) {
        if (allDays().any { it < today() }) { setLimit(v); return }
        cfg.put("limit", v); cfg.remove("nextLimit"); cfg.remove("nextFrom"); changed()
    }

    fun friction() = bool("friction", true)
    fun setFriction(v: Boolean) = put("friction", v)

    fun lockAfter() = int("lockAfter", 10)
    fun setLockAfter(v: Int) = put("lockAfter", v)

    fun pill() = bool("pill", true)
    fun setPill(v: Boolean) = put("pill", v)

    /** Put the counter just below the status bar instead of around the camera. */
    fun pillBelowBar() = bool("pillBelow", false)
    fun setPillBelowBar(v: Boolean) = put("pillBelow", v)

    fun appLock() = bool("appLock", true)
    fun setAppLock(v: Boolean) = put("appLock", v)

    fun secureScreens() = bool("secure", true)
    fun setSecureScreens(v: Boolean) = put("secure", v)

    fun bedtime() = bool("bed", false)
    fun setBedtime(v: Boolean) = put("bed", v)
    fun bedFrom() = int("bedFrom", 23)
    fun setBedFrom(v: Int) = put("bedFrom", v)
    fun bedTo() = int("bedTo", 6)
    fun setBedTo(v: Int) = put("bedTo", v)

    fun inBedtime(hour: Int = java.time.LocalTime.now().hour): Boolean {
        if (!bedtime()) return false
        val from = bedFrom(); val to = bedTo()
        return if (from <= to) hour in from until to else hour >= from || hour < to
    }

    /** "system", "dark" (Nocturne) or "light" (Ivoire). */
    fun theme(): String = cfg.optString("theme", "dark")
    fun setTheme(v: String) = put("theme", v)

    fun reduceMotion() = bool("reduceMotion", false)
    fun setReduceMotion(v: Boolean) = put("reduceMotion", v)

    fun haptics() = bool("haptics", true)
    fun setHaptics(v: Boolean) = put("haptics", v)

    /** Finished the welcome and permission flow. */
    fun onboarded() = bool("onboarded", false)
    fun setOnboarded(v: Boolean) = put("onboarded", v)

    /** The day the cold-start intro last played, so it plays once a day rather than every launch. */
    fun introDay() = cfg.optString("introDay", "")
    fun setIntroDay(v: String) = put("introDay", v)

    /** Wrapped weeks already opened, so the Today card can say when a new one is waiting. */
    fun wrappedSeen() = cfg.optString("wrappedSeen", "")
    fun setWrappedSeen(v: String) = put("wrappedSeen", v)

    @Synchronized
    fun trackedApps(): Set<String> {
        val off = cfg.optJSONArray("appsOff")
        val offSet = if (off == null) emptySet() else (0 until off.length()).map { off.getString(it) }.toSet()
        return APPS.keys - offSet
    }

    @Synchronized
    fun setTracked(pkg: String, on: Boolean) {
        val off = trackedApps().let { APPS.keys - it }.toMutableSet()
        if (on) off.remove(pkg) else off.add(pkg)
        cfg.put("appsOff", JSONArray(off.toList())); changed()
    }
}
