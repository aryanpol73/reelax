package com.reelax.app

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.ceil

/** Nocturne, for the overlays. Overlays are always dark: they sit on top of video. */
object Royal {
    val INK = Color.rgb(13, 10, 18)
    val CARD = Color.rgb(21, 17, 28)
    val GOLD = Color.rgb(217, 184, 114)
    val IVORY = Color.rgb(242, 234, 219)
    val MUTED = Color.rgb(185, 175, 164)
    val AMBER = Color.rgb(231, 160, 79)
    val RUBY = Color.rgb(208, 88, 106)
    val GARNET_WASH = Color.rgb(58, 22, 34)
    val ON_GOLD = Color.rgb(26, 18, 8)
}

/**
 * Draws Reelax on top of other apps: the live counter that wraps the front camera,
 * the Antechamber (growing pause) and the Gate (hard lock).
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

    private val bodoni: Typeface? by lazy { runCatching { ResourcesCompat.getFont(service, R.font.bodoni_moda) }.getOrNull() }
    private val bodoniItalic: Typeface? by lazy { runCatching { ResourcesCompat.getFont(service, R.font.bodoni_moda_italic) }.getOrNull() }
    private val manrope: Typeface? by lazy { runCatching { ResourcesCompat.getFont(service, R.font.manrope) }.getOrNull() }

    private fun dp(v: Int) = (v * service.resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * service.resources.displayMetrics.density

    private fun reduceMotion() = Store.reduceMotion() ||
        Settings.Global.getFloat(service.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun haptic(v: View, c: Int) { if (Store.haptics()) v.performHapticFeedback(c) }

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

    private var pillBelow: Boolean? = null

    /** Shows or refreshes the counter around the camera. */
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
        if (reduceMotion()) return
        v.animate().cancel()
        v.scaleX = 1f; v.scaleY = 1f
        v.animate().scaleX(1.1f).scaleY(1.1f).setDuration(110).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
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

        fun label(size: Float, serif: Boolean, gravity: Int) = TextView(service).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(Royal.IVORY)
            typeface = (if (serif) bodoni else manrope) ?: Typeface.DEFAULT
            fontVariationSettings = if (serif) "'wght' 500, 'opsz' 24" else "'wght' 500"
            fontFeatureSettings = "tnum, lnum"
            this.gravity = gravity or Gravity.CENTER_VERTICAL
            includeFontPadding = false
        }
        val time = label(11f, false, Gravity.END).apply { alpha = 0.75f }
        val count = label(16f, true, Gravity.START)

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

    // ------------------------------------------------------------------ the Antechamber

    private val questions = listOf(
        "What were you hoping to find?",
        "Is this still fun?",
        "What did the last ten give you?",
        "Where else could the next ten minutes go?",
        "You're allowed to stop here.",
        "Will you remember this one tomorrow?",
    )

    /**
     * The growing pause. A gold thread drains around an arch while the seconds count down.
     * Leaving is always available; "one more" unlocks when the thread is empty.
     */
    fun showFriction(app: String, reel: Int, line: Int, pause: Int, seconds: Int, nextSeconds: Int, onLeave: () -> Unit) {
        val arch = ArchView(service, gate = false)
        val count = text("$seconds", 84f, Royal.IVORY, face = bodoni, variation = "'wght' 400, 'opsz' 96")
        val more = button("One more · next pause ${nextSeconds}s", filled = false) { removeBlock() }.apply { isEnabled = false; alpha = 0.32f }

        val root = frame(washLevel = pause)
        val col = column()
        col.addView(topRow("$app · paused", "Pause $pause today"), lp(matchW = true))
        col.addView(View(service), LinearLayout.LayoutParams(1, 0, 1f))
        val stage = FrameLayout(service).apply {
            addView(arch, FrameLayout.LayoutParams(dp(176), dp(228), Gravity.CENTER))
            addView(count, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply { topMargin = dp(24) })
        }
        col.addView(stage, LinearLayout.LayoutParams(dp(176), dp(228)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(text("Reel $reel. Your line was $line.", 15f, Royal.MUTED, face = manrope), lp(matchW = true, top = 20))
        col.addView(text(questions[(pause - 1).mod(questions.size)], 23f, Royal.IVORY, face = bodoniItalic, variation = "'wght' 400, 'opsz' 28"), lp(matchW = true, top = 12))
        col.addView(View(service), LinearLayout.LayoutParams(1, 0, 1f))
        col.addView(button("Close $app", filled = true, onLeave), lp(matchW = true))
        col.addView(more, lp(matchW = true, top = 10))
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        putBlock(root, lock = false, stage)
        // Only once it's on screen: Android drops announcements from a view with no window.
        root.announceForAccessibility("Paused for $seconds seconds. Reel $reel, your line was $line.")

        // A clock, not an animator: it still counts correctly with system animations off.
        val start = SystemClock.uptimeMillis()
        val total = seconds * 1000L
        val smooth = !reduceMotion()
        handler.post(object : Runnable {
            override fun run() {
                if (block !== root) return
                val elapsed = SystemClock.uptimeMillis() - start
                val left = (total - elapsed).coerceAtLeast(0)
                arch.progress = if (smooth) elapsed.toFloat() / total else (seconds - ceil(left / 1000.0).toInt()).toFloat() / seconds
                count.text = ceil(left / 1000.0).toInt().toString()
                if (left <= 0) {
                    arch.progress = 1f
                    count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                    count.typeface = bodoniItalic ?: Typeface.SERIF
                    count.text = "Your call."
                    more.isEnabled = true
                    more.animate().alpha(1f).setDuration(240).start()
                    haptic(root, HapticFeedbackConstants.CLOCK_TICK)
                    root.announceForAccessibility("Pause finished.")
                    return
                }
                handler.postDelayed(this, if (smooth) 16 else 1000)
            }
        })
    }

    // ------------------------------------------------------------------ the Gate

    /** The hard lock. [reopensAt] shows a live countdown when the gate has an end time. */
    fun showLock(app: String, title: String, body: String, reopensAt: LocalDateTime?, onEarn: () -> Unit, onLeave: () -> Unit) {
        if (block != null && blockIsLock) return
        val root = frame(washLevel = 0, plum = true)
        val col = column()
        col.addView(topRow("$app · resting", "Reelax"), lp(matchW = true))
        col.addView(View(service), LinearLayout.LayoutParams(1, 0, 1f))
        val gate = ArchView(service, gate = true)
        col.addView(gate, LinearLayout.LayoutParams(dp(132), dp(166)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(text(title, 30f, Royal.IVORY, face = bodoni, variation = "'wght' 500, 'opsz' 36"), lp(matchW = true, top = 28))
        col.addView(text(body, 15f, Royal.MUTED, face = manrope), lp(matchW = true, top = 10))
        val clock = reopensAt?.let { text("", 40f, Royal.GOLD, face = bodoni, variation = "'wght' 400, 'opsz' 96") }
        clock?.let { col.addView(it, lp(matchW = true, top = 18)) }
        col.addView(View(service), LinearLayout.LayoutParams(1, 0, 1f))
        col.addView(button("Earn more reels", filled = true, onEarn), lp(matchW = true))
        col.addView(button("Leave $app", filled = false, onLeave), lp(matchW = true, top = 10))
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        putBlock(root, lock = true, gate)
        // Only once it's on screen: Android drops announcements from a view with no window.
        root.announceForAccessibility("$title. $body")
        haptic(root, HapticFeedbackConstants.CLOCK_TICK)

        if (clock != null && reopensAt != null) handler.post(object : Runnable {
            override fun run() {
                if (block !== root) return
                val d = Duration.between(LocalDateTime.now(), reopensAt).coerceAtLeast(Duration.ZERO)
                clock.text = "%dh %02dm".format(d.toHours(), d.toMinutes() % 60)
                handler.postDelayed(this, 15_000)
            }
        })
    }

    fun removeBlock() {
        block?.let { runCatching { wm.removeView(it) } }
        block = null
        blockIsLock = false
    }

    private fun putBlock(view: View, lock: Boolean, hero: View) {
        removeBlock()
        val blur = Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                (if (blur) WindowManager.LayoutParams.FLAG_BLUR_BEHIND else 0),
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (blur && Build.VERSION.SDK_INT >= 31) blurBehindRadius = dp(48)
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // With blur, the scrim can be a little translucent; without it, it must hide the video.
        view.background?.alpha = if (blur) 225 else 248
        try {
            wm.addView(view, params)
            block = view
            blockIsLock = lock
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(300).start()
            if (!reduceMotion()) {
                hero.translationY = dpf(24f)
                hero.animate().translationY(0f).setDuration(420).setInterpolator(DecelerateInterpolator(2f)).start()
            }
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ building blocks

    /** Full-screen root with the Nocturne scrim and a radial wash that deepens with each pause. */
    private fun frame(washLevel: Int, plum: Boolean = false) = FrameLayout(service).apply {
        isClickable = true // swallow touches so the reel underneath can't be scrolled
        val wash = if (plum) Color.rgb(36, 24, 52) else blend(Royal.INK, Royal.GARNET_WASH, (0.45f + washLevel * 0.08f).coerceAtMost(1f))
        background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            colors = intArrayOf(wash, Royal.INK)
            gradientRadius = service.resources.displayMetrics.heightPixels * 0.55f
            setGradientCenter(0.5f, 0.4f)
        }
        fitsSystemWindows = false
    }

    private fun column() = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(28), statusBarHeight() + dp(14), dp(28), dp(40))
    }

    private fun topRow(left: String, right: String) = LinearLayout(service).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(text(left, 13f, Royal.MUTED, face = manrope, center = false), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(text(right, 13f, Royal.MUTED, face = manrope, center = false).apply { gravity = Gravity.END })
    }

    private fun lp(matchW: Boolean, top: Int = 0) = LinearLayout.LayoutParams(
        if (matchW) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { topMargin = dp(top) }

    private fun text(
        s: String, size: Float, color: Int, face: Typeface?, variation: String? = null, center: Boolean = true,
    ) = TextView(service).apply {
        text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        if (center) gravity = Gravity.CENTER
        typeface = face ?: Typeface.DEFAULT
        // Variable fonts default to their lightest instance in Views, so always set a weight.
        fontVariationSettings = variation ?: "'wght' 500"
        fontFeatureSettings = "tnum, lnum"
        setLineSpacing(0f, if (size >= 22f) 0.95f else 1.15f)
        includeFontPadding = false
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun button(label: String, filled: Boolean, onClick: () -> Unit) = TextView(service).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = manrope ?: Typeface.DEFAULT_BOLD
        fontVariationSettings = "'wght' 700"
        setTextColor(if (filled) Royal.ON_GOLD else Royal.IVORY)
        minHeight = dp(52)
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            if (filled) setColor(Royal.GOLD) else { setColor(Color.TRANSPARENT); setStroke(dp(1), Color.argb(80, 242, 234, 219)) }
        }
        setOnClickListener { if (isEnabled) { haptic(this, HapticFeedbackConstants.VIRTUAL_KEY); onClick() } }
        setOnTouchListener { v, e ->
            if (!v.isEnabled) return@setOnTouchListener false
            when (e.action) {
                android.view.MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2f)).start()
            }
            false
        }
    }

    private fun blend(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )
}

/**
 * The arch. In the Antechamber a gold thread drains clockwise around it as [progress] goes 0 to 1.
 * In the Gate it is drawn as a closed double door with two small handles.
 */
private class ArchView(ctx: Context, private val gate: Boolean) : View(ctx) {
    var progress = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    private val d = ctx.resources.displayMetrics.density
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2 * d; color = Color.argb(36, 242, 234, 219)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (gate) Color.argb(18, 217, 184, 114) else Color.argb(18, 208, 88, 106) }
    private val thread = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3.2f * d; strokeCap = Paint.Cap.ROUND; color = Royal.GOLD
    }
    private val goldLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * d; color = Royal.GOLD }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Royal.GOLD }
    private val path = Path()
    private val seg = Path()
    private var measure: PathMeasure? = null

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val inset = 4 * d
        val l = inset; val r = w - inset; val b = h - inset
        val rad = (r - l) / 2
        path.reset()
        // Start at the top centre and run clockwise, so the thread drains like a clock hand.
        path.moveTo(w / 2f, inset)
        path.arcTo(RectF(l, inset, r, inset + rad * 2), 270f, 90f)
        path.lineTo(r, b); path.lineTo(l, b); path.lineTo(l, inset + rad)
        path.arcTo(RectF(l, inset, r, inset + rad * 2), 180f, 90f)
        measure = PathMeasure(path, false)
    }

    override fun onDraw(c: Canvas) {
        c.drawPath(path, fill)
        if (gate) {
            c.drawPath(path, goldLine)
            val w = width.toFloat(); val h = height.toFloat()
            c.drawLine(w / 2, w * 0.28f, w / 2, h - 4 * d, goldLine.apply { alpha = 140 })
            goldLine.alpha = 255
            c.drawCircle(w / 2 - 9 * d, h * 0.62f, 3 * d, handle)
            c.drawCircle(w / 2 + 9 * d, h * 0.62f, 3 * d, handle)
            return
        }
        c.drawPath(path, outline)
        val m = measure ?: return
        seg.reset()
        m.getSegment(m.length * progress, m.length, seg, true)
        c.drawPath(seg, thread)
    }
}
