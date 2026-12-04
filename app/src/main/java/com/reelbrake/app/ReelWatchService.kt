package com.reelbrake.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

/**
 * Watches the reels/shorts screens of the supported apps, counts each new reel,
 * and enforces the daily limit: first growing friction, then a hard lock.
 */
class ReelWatchService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager

    private var currentPkg: String? = null
    private var inReels = false
    private var lastCheckAt = 0L
    private var lastIndex = -1
    private var lastCountAt = 0L

    private var overlay: View? = null
    private var overlayIsLock = false

    /** Adds a second of reel time every second the reels screen is open. */
    private val ticker = object : Runnable {
        override fun run() {
            if (inReels) Store.addSeconds(this@ReelWatchService, 1)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        handler.post(ticker)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        removeOverlay()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        // Our own overlay, the notification shade and the keyboard don't mean the user left.
        if (pkg == packageName || pkg == "com.android.systemui" || pkg.contains("inputmethod")) return

        if (pkg !in Store.APPS) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) leaveReels()
            return
        }
        if (pkg != currentPkg) {
            currentPkg = pkg
            lastIndex = -1
        }

        val now = SystemClock.uptimeMillis()
        // While our overlay is up it owns the active window, so re-checking would misread the screen.
        val mustCheck = overlay == null && (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            now - lastCheckAt > if (inReels) 1500 else 700)
        if (mustCheck) {
            lastCheckAt = now
            val reels = ReelDetector.isReelScreen(rootInActiveWindow, pkg)
            if (reels && !inReels) enterReels(pkg) else if (!reels && inReels) leaveReels()
        }

        if (inReels && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) onScrolled(event, pkg, now)
    }

    private fun enterReels(pkg: String) {
        inReels = true
        lastIndex = -1
        countReel(pkg) // the reel that's on screen when the feed opens
    }

    private fun leaveReels() {
        if (!inReels && overlay == null) return
        inReels = false
        lastIndex = -1
        removeOverlay()
    }

    private fun onScrolled(event: AccessibilityEvent, pkg: String, now: Long) {
        val index = event.fromIndex
        if (index >= 0) {
            // Pagers report the item on screen; a new index means a new reel.
            if (index != lastIndex) {
                val first = lastIndex == -1
                lastIndex = index
                if (!first) countReel(pkg)
            }
        } else if (now - lastCountAt > 900) {
            // No index from this app: one burst of scroll events counts as one swipe.
            countReel(pkg)
        }
    }

    private fun countReel(pkg: String) {
        lastCountAt = SystemClock.uptimeMillis()
        Store.addReel(this, pkg)
        enforce()
    }

    // ---------------------------------------------------------------- limits

    private fun enforce() {
        val used = Store.reels(this)
        val allowance = Store.allowance(this)
        val over = used - allowance
        if (over <= 0) return

        val lockAfter = Store.lockAfter(this)
        val frictionOn = Store.friction(this)
        if (!frictionOn || over > lockAfter) {
            showLock(used, allowance)
        } else if (!overlayIsLock) {
            // Growing friction: 1s, 2s, 4s, 8s... capped at a minute.
            val delay = min(1 shl min(over - 1, 6), 60)
            showFriction(used, over, delay)
        }
    }

    private fun showFriction(used: Int, over: Int, seconds: Int) {
        val title = text("Reel $used", 34f, bold = true)
        val sub = text("You're $over over today's limit.", 16f)
        val countdown = text("", 22f)
        val hint = text("Take a breath. Is this one worth it?", 14f, alpha = 0.7f)
        val leave = button("Leave reels") { goHome() }
        val view = panel(title, sub, countdown, hint, leave)
        putOverlay(view, lock = false)

        var left = seconds
        val tick = object : Runnable {
            override fun run() {
                if (overlay !== view) return
                if (left <= 0) { removeOverlay(); return }
                countdown.text = "Next reel in ${left}s"
                left--
                handler.postDelayed(this, 1000)
            }
        }
        handler.post(tick)
    }

    private fun showLock(used: Int, allowance: Int) {
        if (overlayIsLock && overlay != null) return
        val title = text("Reels are locked", 30f, bold = true)
        val sub = text("$used reels today · your limit is $allowance", 16f)
        val per = Store.reelsPerProblem(this)
        val hint = text("Pay the reel tax: solve a LeetCode problem to unlock $per more.", 14f, alpha = 0.8f)
        val pay = button("Pay reel tax") {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAX, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            goHome(launchHome = false)
        }
        val leave = button("Go home") { goHome() }
        putOverlay(panel(title, sub, hint, pay, leave), lock = true)
    }

    private fun goHome(launchHome: Boolean = true) {
        removeOverlay()
        inReels = false
        if (launchHome) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    // ---------------------------------------------------------------- overlay views

    private fun putOverlay(view: View, lock: Boolean) {
        removeOverlay()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        try {
            wm.addView(view, params)
            overlay = view
            overlayIsLock = lock
        } catch (_: Exception) {
        }
    }

    private fun removeOverlay() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        overlayIsLock = false
    }

    private fun panel(vararg children: View): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.argb(245, 17, 19, 24))
        val pad = dp(32)
        setPadding(pad, pad, pad, pad)
        isClickable = true // swallow touches so the reel underneath can't be scrolled
        children.forEach { child ->
            addView(child, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) })
        }
    }

    private fun text(s: String, size: Float, bold: Boolean = false, alpha: Float = 1f) = TextView(this).apply {
        text = s
        setTextColor(Color.WHITE)
        this.alpha = alpha
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(255, 90, 78))
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
