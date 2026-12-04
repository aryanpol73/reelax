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
    private var inReels = false            // a reels feed is on screen right now (freshly verified)
    private var lastIndex = -1
    private var enteredAt = 0L
    private var lastIdCheck = 0L
    private var lastCountAt = 0L
    private var lastDiag = ""

    /**
     * The reel currently on screen. It is only counted once it has stayed on screen for
     * [WATCH_MS], still inside a verified reels feed, with no keyboard open. Swiping past it
     * sooner, opening DMs, typing or leaving the feed drops it without counting.
     */
    private var candidateSince = 0L
    private var candidateCounted = true

    private val ticker = object : Runnable {
        override fun run() {
            val pkg = fgPkg
            if (pkg != null && inReels) {
                Store.addSeconds(pkg, 1)
                checkCandidate()
                if (Store.inBedtime() && !overlays.blockIsLock) lockNow(bedtime = true)
            }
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
        if (overlays.block != null) return // our full-screen overlay owns the window; don't re-read it

        val now = SystemClock.uptimeMillis()
        // Re-verify the screen on every navigation and at least every 700 ms. No grace period:
        // the moment the reels feed is gone (DMs, comments, profile, search) we stop.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || now - lastIdCheck > 700) {
            lastIdCheck = now
            val onReels = verifyReelsScreen(pkg)
            if (onReels && !inReels) enterReels(now)
            else if (!onReels && inReels) exitReels("left the reels feed")
        }

        if (inReels && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) onScroll(event, pkg, now)
    }

    /** True only when the reels feed itself is on screen. */
    private fun verifyReelsScreen(pkg: String): Boolean {
        val root = rootInActiveWindow ?: return false
        if (ReelIds.hasIds(pkg) && ReelIds.match(root, pkg, (screenSize().second * 0.75).toInt()) != null) return true
        // Otherwise (unknown app, or ids renamed in an update): a strict full-screen pager whose
        // one visible page fills the screen. Chats, feeds and comment lists never look like this.
        return ReelShape.isFullScreenPager(root, screenSize())
    }

    private fun enterApp(pkg: String) {
        fgPkg = pkg
        exitReels(null)
        Store.breakFocus() // opening a reels app ends any running focus session
        Store.note("Opened ${Store.APPS[pkg]}")
        refreshPill()
    }

    private fun leaveApp() {
        fgPkg = null
        exitReels(null)
        overlays.removeBlock()
        overlays.hidePill()
        Store.flush()
    }

    private fun enterReels(now: Long) {
        inReels = true
        enteredAt = now
        lastIndex = -1
        Store.note("${Store.APPS[fgPkg]}: reels feed open")
        if (Store.inBedtime()) { lockNow(bedtime = true); return }
        if (Store.reels() > Store.allowance()) enforce()
        startCandidate(now) // the reel showing when the feed opens
    }

    private fun exitReels(reason: String?) {
        if (inReels && reason != null) Store.note("${Store.APPS[fgPkg]}: $reason")
        inReels = false
        lastIndex = -1
        candidateCounted = true // whatever was on screen is dropped, not counted
    }

    private fun startCandidate(now: Long) {
        candidateSince = now
        candidateCounted = false
    }

    /** Counts the current reel once it has been watched for 7 seconds. */
    private fun checkCandidate() {
        if (candidateCounted || !inReels) return
        val now = SystemClock.uptimeMillis()
        if (now - candidateSince < WATCH_MS) return
        if (keyboardOpen()) { candidateSince = now; return } // typing a comment isn't watching
        val pkg = fgPkg ?: return
        if (!verifyReelsScreen(pkg)) { exitReels("left the reels feed"); return }
        candidateCounted = true
        countReel()
    }

    private fun keyboardOpen(): Boolean = runCatching {
        windows.any { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    }.getOrDefault(false)

    private fun onScroll(event: AccessibilityEvent, pkg: String, now: Long) {
        val src: AccessibilityNodeInfo? = event.source
        val r = Rect()
        src?.getBoundsInScreen(r)
        val (sw, sh) = screenSize()
        // The reels pager fills the screen. Comment sheets, DMs and lists don't.
        val big = r.height() >= sh * 0.85 && r.width() >= sw * 0.9
        val from = event.fromIndex
        val to = event.toIndex
        val settledOnOne = from >= 0 && (to == from || to < 0)
        val swiped = big && if (from >= 0) settledOnOne && from != lastIndex else now - lastCountAt > 1200

        diag(pkg, src, from, to, event.itemCount, r.height() * 100 / maxOf(sh, 1), swiped)

        if (swiped) {
            if (from >= 0) lastIndex = from
            // A new reel is on screen: the previous one is dropped if it wasn't watched for 7s.
            startCandidate(now)
        }
    }

    private companion object {
        const val WATCH_MS = 7_000L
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

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.let { it.width() to it.height() }
        else resources.displayMetrics.let { it.widthPixels to it.heightPixels }

    private fun diag(pkg: String, src: AccessibilityNodeInfo?, from: Int, to: Int, items: Int, hPct: Int, pager: Boolean) {
        val id = src?.viewIdResourceName?.substringAfter(":id/") ?: "-"
        val cls = src?.className?.toString()?.substringAfterLast('.') ?: "-"
        val line = "${Store.APPS[pkg]} scroll · $id · $cls · $from-$to/$items · h$hPct% · ${if (pager) "new reel (counts after 7s)" else "ignored"}"
        if (line != lastDiag) { lastDiag = line; Store.note(line) }
    }
}

/** Known view ids of reels screens. Apps rename these in updates; the pager shape check covers the gap. */
object ReelIds {
    private val MARKERS = mapOf(
        "com.instagram.android" to listOf("clips_viewer"),
        "com.google.android.youtube" to listOf("reel_recycler", "reel_watch_player", "shorts_player"),
        "com.facebook.katana" to listOf("reels_viewer", "reel_viewer", "video_reels"),
        "com.snapchat.android" to listOf("spotlight", "discover_feed_video"),
    )
    private const val MAX_NODES = 500

    fun hasIds(pkg: String) = pkg in MARKERS

    /** Returns the matching id, or null if this isn't a known reels screen. */
    fun match(root: AccessibilityNodeInfo?, pkg: String, minHeight: Int): String? {
        root ?: return null
        val ids = MARKERS[pkg] ?: return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < MAX_NODES) {
            val node = queue.poll() ?: break
            seen++
            val id = node.viewIdResourceName?.lowercase()
            if (id != null && ids.any { id.contains(it) } && node.isVisibleToUser) {
                // Must actually fill the screen: a reel preview inside the home feed doesn't count.
                val r = android.graphics.Rect(); node.getBoundsInScreen(r)
                if (r.height() >= minHeight) return id.substringAfter(":id/")
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }
}

/** For apps without known ids: finds a strict full-screen, single-item, vertical pager. */
object ReelShape {
    fun isFullScreenPager(root: AccessibilityNodeInfo?, screen: Pair<Int, Int>): Boolean {
        root ?: return false
        val (sw, sh) = screen
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        val r = Rect()
        while (queue.isNotEmpty() && seen < 300) {
            val n = queue.poll() ?: break
            seen++
            val cls = n.className?.toString().orEmpty()
            if (n.isScrollable && (cls.contains("ViewPager") || cls.contains("RecyclerView"))) {
                n.getBoundsInScreen(r)
                val pages = (0 until n.childCount).mapNotNull { n.getChild(it) }
                    .filter { it.isVisibleToUser }
                    .map { c -> Rect().also { c.getBoundsInScreen(it) } }
                    .filter { it.height() > sh * 0.2 }
                val onePage = pages.size == 1 && pages[0].height() >= sh * 0.8
                if (r.height() >= sh * 0.85 && r.width() >= sw * 0.9 && onePage) return true
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return false
    }
}
