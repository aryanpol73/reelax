package com.reelax.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque
import kotlin.math.min

/**
 * Watches short-video apps. Shows the camera counter while one is open, counts every
 * new reel, and enforces the limit with growing friction, then a lock.
 *
 * Reels are recognised two ways, so it keeps working when apps change:
 *  1. known view ids of reels screens (fast, app-specific), and
 *  2. the shape of the screen: a full-screen vertical pager showing exactly one item.
 */
class ReelWatchService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var overlays: Overlays
    private lateinit var wm: WindowManager

    private var fgPkg: String? = null     // tracked app in front, if any
    private var inReels = false
    private var lastIndex = -1
    private var enteredAt = 0L
    private var lastIdCheck = 0L
    private var lastCountAt = 0L
    private var lastDiag = ""

    private val ticker = object : Runnable {
        override fun run() {
            val pkg = fgPkg
            if (pkg != null && inReels) Store.addSeconds(pkg, 1)
            if (pkg != null && inReels && Store.inBedtime() && !overlays.blockIsLock) lockNow(bedtime = true)
            refreshPill()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onServiceConnected() {
        Store.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        overlays = Overlays(this)
        Store.note("Service connected")
        handler.post(ticker)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (::overlays.isInitialized) { overlays.hidePill(); overlays.removeBlock() }
        Store.flush()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    // ------------------------------------------------------------------ events

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            // Our own app came to the front (not one of our overlays): the reels app is gone.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                event.className?.toString()?.endsWith("MainActivity") == true && fgPkg != null) leaveApp()
            return
        }
        if (pkg == "com.android.systemui" || pkg.contains("inputmethod")) return
        val tracked = pkg in Store.trackedApps()

        if (!tracked) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && fgPkg != null) leaveApp()
            return
        }
        if (pkg != fgPkg) enterApp(pkg)

        val now = SystemClock.uptimeMillis()
        val blocking = overlays.block != null // our full-screen overlay owns the window; don't re-read it

        if (!blocking && (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || now - lastIdCheck > 1200)) {
            lastIdCheck = now
            val byId = ReelIds.match(rootInActiveWindow, pkg)
            if (byId != null && !inReels) {
                Store.note("${Store.APPS[pkg]}: reels screen (id $byId)")
                enterReels(countFirst = true)
            } else if (byId == null && inReels && now - lastCountAt > 4000 && now - enteredAt > 4000) {
                // No id match and no recent pager swipes: probably back on the feed.
                inReels = false
                lastIndex = -1
            }
        }

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) onScroll(event, pkg, now)
    }

    private fun enterApp(pkg: String) {
        fgPkg = pkg
        inReels = false
        lastIndex = -1
        Store.breakFocus() // opening a reels app ends any running focus session
        Store.note("Opened ${Store.APPS[pkg]}")
        refreshPill()
    }

    private fun leaveApp() {
        fgPkg = null
        inReels = false
        lastIndex = -1
        overlays.removeBlock()
        overlays.hidePill()
        Store.flush()
    }

    private fun enterReels(countFirst: Boolean) {
        inReels = true
        enteredAt = SystemClock.uptimeMillis()
        lastIndex = -1
        if (Store.inBedtime()) { lockNow(bedtime = true); return }
        if (countFirst) countReel()
        else if (Store.reels() > Store.allowance()) enforce()
    }

    private fun onScroll(event: AccessibilityEvent, pkg: String, now: Long) {
        val src: AccessibilityNodeInfo? = event.source
        val r = Rect()
        src?.getBoundsInScreen(r)
        val (sw, sh) = screenSize()
        val big = r.height() >= sh * 0.6 && r.width() >= sw * 0.85
        val from = event.fromIndex
        val to = event.toIndex
        val single = from >= 0 && (to == from || to < 0)
        val srcId = src?.viewIdResourceName?.lowercase().orEmpty()
        // Long-form players and watch pages are never reels, even when they fill the screen.
        val longForm = LONG_FORM.any { srcId.contains(it) } && SHORT_FORM.none { srcId.contains(it) }
        // YouTube mixes Shorts and long videos in one app, so there we trust only its Shorts ids.
        val shapeAllowed = pkg !in ID_ONLY_APPS
        val pager = big && single && !longForm && shapeAllowed

        diag(pkg, src, from, to, event.itemCount, r.height() * 100 / maxOf(sh, 1), pager)

        when {
            pager || (inReels && single && big && !longForm) -> {
                if (!inReels) enterReels(countFirst = false)
                if (from != lastIndex) {
                    val baseline = lastIndex == -1 && now - enteredAt < 4000 && now - lastCountAt < 4000
                    lastIndex = from
                    if (!baseline) countReel()
                }
            }
            big && from >= 0 && to > from && inReels && now - enteredAt > 1500 -> {
                // A full-height list showing several items is a normal feed, not reels.
                inReels = false
                lastIndex = -1
            }
            inReels && from < 0 && now - lastCountAt > 900 -> countReel() // app gives no index: one burst = one swipe
        }
    }

    private fun countReel() {
        val pkg = fgPkg ?: return
        lastCountAt = SystemClock.uptimeMillis()
        Store.addReel(pkg)
        refreshPill()
        enforce()
    }

    private fun refreshPill() {
        // Only while you're actually in a reels feed: not on the home feed, DMs or long videos.
        if (fgPkg != null && inReels && Store.pill() && overlays.block == null) {
            overlays.showPill(Store.reels(), Store.allowance(), Store.seconds(), Store.pillBelowBar())
        } else overlays.hidePill()
    }

    // ------------------------------------------------------------------ limits

    private fun enforce() {
        if (Store.inBedtime()) { lockNow(bedtime = true); return }
        val used = Store.reels()
        val over = used - Store.allowance()
        if (over <= 0) return
        if (!Store.friction() || over > Store.lockAfter()) {
            lockNow(bedtime = false)
        } else if (!overlays.blockIsLock) {
            val seconds = min(1 shl min(over - 1, 6), 60) // 1s, 2s, 4s… capped at a minute
            val next = min(1 shl min(over, 6), 60)
            overlays.showFriction(appName(), used, Store.allowance(), over, seconds, next, onLeave = ::closeApp)
        }
    }

    private fun lockNow(bedtime: Boolean) {
        val used = Store.reels()
        val (title, body) = if (bedtime) {
            "The gate is closed for tonight." to "Reels rest from ${Store.bedFrom()}:00 to ${Store.bedTo()}:00. You set this, and it's a good one."
        } else {
            "The gate is closed." to "$used reels today. You set a strict line, and you've reached it. Earn more with a goal, or rest until tomorrow."
        }
        val reopens = if (bedtime) {
            val now = java.time.LocalDateTime.now()
            val at = now.toLocalDate().atTime(Store.bedTo(), 0)
            if (at.isAfter(now)) at else at.plusDays(1)
        } else java.time.LocalDate.now().plusDays(1).atStartOfDay()
        overlays.showLock(appName(), title, body, reopens, onEarn = {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_GOALS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
            overlays.removeBlock()
            inReels = false
        }, onLeave = ::closeApp)
    }

    private fun appName(): String = when (fgPkg) {
        "com.google.android.youtube" -> "YouTube"
        null -> "the app"
        else -> Store.APPS[fgPkg] ?: "the app"
    }

    private fun closeApp() {
        overlays.removeBlock()
        inReels = false
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    // ------------------------------------------------------------------ helpers

    private companion object {
        val ID_ONLY_APPS = setOf("com.google.android.youtube")
        val LONG_FORM = listOf("watch", "player_view", "video_player", "igtv", "longform", "live")
        val SHORT_FORM = listOf("reel", "clip", "short", "spotlight")
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.let { it.width() to it.height() }
        else resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun diag(pkg: String, src: AccessibilityNodeInfo?, from: Int, to: Int, items: Int, hPct: Int, pager: Boolean) {
        val id = src?.viewIdResourceName?.substringAfter(":id/") ?: "-"
        val cls = src?.className?.toString()?.substringAfterLast('.') ?: "-"
        val line = "${Store.APPS[pkg]} scroll · $id · $cls · $from-$to/$items · h$hPct% · ${if (pager) "REEL" else "not reel"}"
        if (line != lastDiag) { lastDiag = line; Store.note(line) }
    }
}

/** Known view ids of reels screens. Apps rename these in updates; the pager shape check covers the gap. */
object ReelIds {
    private val MARKERS = mapOf(
        "com.instagram.android" to listOf("clips_viewer", "clips_video_container", "clips_ufi", "clips_media", "clips_item"),
        "com.google.android.youtube" to listOf("reel_recycler", "reel_player", "reel_watch", "shorts_player", "reel_progress"),
        "com.facebook.katana" to listOf("reels_viewer", "reel_viewer", "video_reels"),
        "com.snapchat.android" to listOf("spotlight", "discover_feed_video"),
    )
    private const val MAX_NODES = 500

    /** Returns the matching id, or null if this isn't a known reels screen. */
    fun match(root: AccessibilityNodeInfo?, pkg: String): String? {
        root ?: return null
        val ids = MARKERS[pkg] ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < MAX_NODES) {
            val node = queue.poll() ?: break
            seen++
            val id = node.viewIdResourceName?.lowercase()
            if (id != null && ids.any { id.contains(it) }) return id.substringAfter(":id/")
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }
}
