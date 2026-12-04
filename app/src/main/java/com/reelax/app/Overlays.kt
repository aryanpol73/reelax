package com.reelax.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/** Royal matte palette, shared by the overlays (Compose has its own copy in Theme.kt). */
object Royal {
    val INK = Color.rgb(14, 11, 22)
    val CARD = Color.rgb(26, 21, 36)
    val GOLD = Color.rgb(212, 175, 106)
    val IVORY = Color.rgb(239, 231, 214)
    val AMBER = Color.rgb(232, 154, 72)
    val RUBY = Color.rgb(201, 74, 92)
    val PLUM = Color.rgb(107, 79, 160)
}

/**
 * Draws Reelax on top of other apps: the live counter that wraps the front camera,
 * and the full-screen friction and lock screens.
 */
class Overlays(private val service: AccessibilityService) {
    private val wm = service.getSystemService(AccessibilityService.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var pill: View? = null
    private var pillCount: TextView? = null
    private var pillTime: TextView? = null
    private var lastShownCount = -1

    var block: View? = null
        private set
    var blockIsLock = false
        private set

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()

    private fun screenWidth(): Int =
        if (Build.VERSION.SDK_INT >= 30) wm.currentWindowMetrics.bounds.width()
        else service.resources.displayMetrics.widthPixels

    /** Where the front camera hole is, if the phone has one at the top. */
    private fun cameraCutout(): Rect? {
        val rects: List<Rect> = when {
            Build.VERSION.SDK_INT >= 30 -> wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects.orEmpty()
            Build.VERSION.SDK_INT >= 29 -> @Suppress("DEPRECATION") wm.defaultDisplay.cutout?.boundingRects.orEmpty()
            else -> emptyList()
        }
        return rects.firstOrNull { it.top < dp(24) && it.width() < screenWidth() / 2 }
    }

    // ------------------------------------------------------------------ camera pill

    /** Shows or refreshes the counter around the camera. */
    private var pillBelow: Boolean? = null

    fun showPill(count: Int, allowance: Int, seconds: Long, belowBar: Boolean) {
        if (pill != null && pillBelow != belowBar) hidePill()
        if (pill == null) { createPill(belowBar); pillBelow = belowBar }
        val color = when {
            count > allowance -> Royal.RUBY
            count >= allowance * 0.8 -> Royal.AMBER
            else -> Royal.GOLD
        }
        pillCount?.apply { text = count.toString(); setTextColor(color) }
        pillTime?.text = Stats.formatTime(seconds)
        if (lastShownCount != -1 && count > lastShownCount) pulse()
        lastShownCount = count
    }

    fun hidePill() {
        pill?.let { runCatching { wm.removeView(it) } }
        pill = null; pillCount = null; pillTime = null; lastShownCount = -1
    }

    private fun pulse() {
        val v = pill ?: return
        v.animate().cancel()
        v.scaleX = 1f; v.scaleY = 1f
        v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(3f)).start()
        }.start()
    }

    private fun statusBarHeight(): Int {
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else dp(28)
    }

    private fun createPill(belowBar: Boolean) {
        val cut = if (belowBar) null else cameraCutout()
        val side = dp(54)
        val gap = if (cut != null) cut.width() + dp(10) else dp(10)
        val height = if (cut != null) maxOf(cut.height() + dp(6), dp(30)) else dp(30)
        val width = side * 2 + gap

        fun label(size: Float, bold: Boolean, gravity: Int) = TextView(service).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(Royal.IVORY)
            typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            this.gravity = gravity or Gravity.CENTER_VERTICAL
            includeFontPadding = false
        }
        val time = label(11f, false, Gravity.END).apply { alpha = 0.75f }
        val count = label(15f, true, Gravity.START)

        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = height / 2f
            }
            setPadding(dp(12), 0, dp(12), 0)
            addView(time, LinearLayout.LayoutParams(side - dp(12), height))
            addView(View(service), LinearLayout.LayoutParams(gap, height))
            addView(count, LinearLayout.LayoutParams(side - dp(12), height))
        }

        val centerX = cut?.centerX() ?: (screenWidth() / 2)
        val params = WindowManager.LayoutParams(
            width, height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = centerX - width / 2
            y = when {
                cut != null -> maxOf(cut.centerY() - height / 2, 0)
                belowBar -> statusBarHeight() + dp(6)
                else -> dp(6)
            }
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            wm.addView(row, params)
            pill = row; pillCount = count; pillTime = time
            Store.note("Counter shown at x=${params.x} y=${params.y} (${if (cut != null) "camera" else "top"})")
            row.alpha = 0f
            row.animate().alpha(1f).setDuration(250).start()
        } catch (e: Exception) {
            Store.note("Counter failed: ${e.message}")
        }
    }

    // ------------------------------------------------------------------ friction & lock

    fun showFriction(reel: Int, over: Int, seconds: Int, onLeave: () -> Unit) {
        val countdown = text("", 15f, Royal.IVORY, alpha = 0.8f)
        val view = screen(
            eyebrow = "A MOMENT, PLEASE",
            big = "$reel",
            title = "$over past today's limit",
            body = "Each extra reel waits a little longer. Is this one worth it?",
            extra = countdown,
            primary = null,
            secondary = "Close the app" to onLeave,
        )
        putBlock(view, lock = false)
        var left = seconds
        handler.post(object : Runnable {
            override fun run() {
                if (block !== view) return
                if (left <= 0) { removeBlock(); return }
                countdown.text = "Next reel in ${left}s"
                left--
                handler.postDelayed(this, 1000)
            }
        })
    }

    fun showLock(title: String, body: String, used: Int, onEarn: () -> Unit, onLeave: () -> Unit) {
        if (block != null && blockIsLock) return
        putBlock(
            screen(
                eyebrow = "REELS LOCKED",
                big = "$used",
                title = title,
                body = body,
                extra = null,
                primary = "Earn more reels" to onEarn,
                secondary = "Close the app" to onLeave,
            ),
            lock = true,
        )
    }

    fun removeBlock() {
        block?.let { runCatching { wm.removeView(it) } }
        block = null
        blockIsLock = false
    }

    private fun putBlock(view: View, lock: Boolean) {
        removeBlock()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        try {
            wm.addView(view, params)
            block = view
            blockIsLock = lock
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(220).start()
        } catch (_: Exception) {
        }
    }

    private fun screen(
        eyebrow: String,
        big: String,
        title: String,
        body: String,
        extra: View?,
        primary: Pair<String, () -> Unit>?,
        secondary: Pair<String, () -> Unit>,
    ): View = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Royal.INK)
        isClickable = true // swallow touches so the reel underneath can't be scrolled
        setPadding(dp(36), dp(36), dp(36), dp(36))

        fun add(v: View, top: Int) = addView(v, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(top) })

        add(text(eyebrow, 12f, Royal.GOLD, spacing = 0.3f), 0)
        add(text(big, 88f, Royal.IVORY, serif = true, bold = true), 8)
        add(text(title, 22f, Royal.IVORY, serif = true), 0)
        addView(
            View(service).apply { setBackgroundColor(Royal.GOLD); alpha = 0.35f },
            LinearLayout.LayoutParams(dp(48), dp(1)).apply { topMargin = dp(20); gravity = Gravity.CENTER_HORIZONTAL },
        )
        add(text(body, 15f, Royal.IVORY, alpha = 0.7f), 20)
        extra?.let { add(it, 18) }
        primary?.let { (label, action) -> add(button(label, filled = true, action), 36) }
        add(button(secondary.first, filled = false, secondary.second), if (primary == null) 36 else 12)
    }

    private fun text(
        s: String, size: Float, color: Int, alpha: Float = 1f,
        serif: Boolean = false, bold: Boolean = false, spacing: Float = 0f,
    ) = TextView(service).apply {
        text = s
        setTextColor(color)
        this.alpha = alpha
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        gravity = Gravity.CENTER
        letterSpacing = spacing
        typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun button(label: String, filled: Boolean, onClick: () -> Unit) = TextView(service).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        setTextColor(if (filled) Royal.INK else Royal.GOLD)
        setPadding(0, dp(16), 0, dp(16))
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            if (filled) setColor(Royal.GOLD) else { setColor(Color.TRANSPARENT); setStroke(dp(1), Royal.GOLD) }
        }
        setOnClickListener { onClick() }
    }
}
