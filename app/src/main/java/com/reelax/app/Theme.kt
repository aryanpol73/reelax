@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.reelax.app

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ================================================================== colour tokens

/** One theme's colour roles. Nocturne (dark) is the signature; Ivoire is its daytime companion. */
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val raised: Color, val high: Color, val line: Color,
    val gold: Color, val goldBright: Color, val onGold: Color,
    val ink: Color, val muted: Color, val faint: Color,
    val plum: Color, val saffron: Color, val garnet: Color, val jade: Color,
)

val Nocturne = Palette(
    dark = true,
    bg = Color(0xFF0D0A12), surface = Color(0xFF15111C), raised = Color(0xFF1E1828), high = Color(0xFF282033),
    line = Color(0xFFD9B872).copy(alpha = 0.16f),
    gold = Color(0xFFD9B872), goldBright = Color(0xFFF1D9A0), onGold = Color(0xFF1A1208),
    ink = Color(0xFFF2EADB), muted = Color(0xFFB9AFA4), faint = Color(0xFF8D8494),
    plum = Color(0xFF8C6CC8), saffron = Color(0xFFE7A04F), garnet = Color(0xFFD0586A), jade = Color(0xFF7DBB9A),
)

// Text colours are set for WCAG AA (4.5:1) on every surface they sit on: faint on cards,
// gold and jade on the darkest (high) cards, saffron on its own tinted banner.
val Ivoire = Palette(
    dark = false,
    bg = Color(0xFFF8F4EC), surface = Color(0xFFFFFFFF), raised = Color(0xFFF1EBE0), high = Color(0xFFE6DDCF),
    line = Color(0xFF8A6A2A).copy(alpha = 0.20f),
    gold = Color(0xFF785C25), goldBright = Color(0xFFB8924A), onGold = Color(0xFFFFFFFF),
    ink = Color(0xFF1A1420), muted = Color(0xFF5E5560), faint = Color(0xFF6F6772),
    plum = Color(0xFF6A4AA8), saffron = Color(0xFF8F5518), garnet = Color(0xFFA93A4C), jade = Color(0xFF2A6D4D),
)

/** The live palette. Backed by snapshot state, so switching theme recomposes everything. */
object C {
    var p by mutableStateOf(Nocturne)
    val Ink get() = p.bg
    val Card get() = p.surface
    val Raised get() = p.raised
    val High get() = p.high
    val Line get() = p.line
    val Gold get() = p.gold
    val GoldBright get() = p.goldBright
    val OnGold get() = p.onGold
    val GoldSoft get() = p.gold.copy(alpha = 0.14f)
    val Ivory get() = p.ink
    val Muted get() = p.muted
    val Faint get() = p.faint
    val Plum get() = p.plum
    val Amber get() = p.saffron
    val Ruby get() = p.garnet
    val Jade get() = p.jade
}

/** Mood: gold while calm, saffron from 80% of the allowance, garnet once past it. */
fun statusColor(used: Int, allowance: Int): Color = when {
    used > allowance -> C.Ruby
    used >= allowance * 0.8 -> C.Amber
    else -> C.Gold
}

@Composable
fun animatedMood(used: Int, allowance: Int): Color {
    val c by animateColorAsState(statusColor(used, allowance), tween(800, easing = Motion.Silk), label = "mood")
    return c
}

// ================================================================== type

val Bodoni = FontFamily(
    Font(R.font.bodoni_moda, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.Setting("opsz", 96f))),
    Font(R.font.bodoni_moda, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500), FontVariation.Setting("opsz", 36f))),
    Font(R.font.bodoni_moda, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600), FontVariation.Setting("opsz", 24f))),
    Font(R.font.bodoni_moda_italic, FontWeight.Normal, FontStyle.Italic, variationSettings = FontVariation.Settings(FontVariation.weight(400), FontVariation.Setting("opsz", 28f))),
)

val Manrope = FontFamily(
    Font(R.font.manrope, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.manrope, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.manrope, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.manrope, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/** Kept for older call sites. */
val Serif = Bodoni

private val ReelaxType = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Bodoni), displayMedium = displayMedium.copy(fontFamily = Bodoni),
        displaySmall = displaySmall.copy(fontFamily = Bodoni), headlineLarge = headlineLarge.copy(fontFamily = Bodoni),
        headlineMedium = headlineMedium.copy(fontFamily = Bodoni), headlineSmall = headlineSmall.copy(fontFamily = Bodoni),
        titleLarge = titleLarge.copy(fontFamily = Manrope), titleMedium = titleMedium.copy(fontFamily = Manrope),
        titleSmall = titleSmall.copy(fontFamily = Manrope), bodyLarge = bodyLarge.copy(fontFamily = Manrope),
        bodyMedium = bodyMedium.copy(fontFamily = Manrope), bodySmall = bodySmall.copy(fontFamily = Manrope),
        labelLarge = labelLarge.copy(fontFamily = Manrope), labelMedium = labelMedium.copy(fontFamily = Manrope),
        labelSmall = labelSmall.copy(fontFamily = Manrope),
    )
}

/** Tabular lining figures so counts never jitter as they roll. */
fun numeral(size: TextUnit, color: Color = C.Ivory, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Bodoni, fontSize = size, fontWeight = weight, color = color,
    fontFeatureSettings = "tnum, lnum", letterSpacing = (-0.03).em, lineHeight = size,
)

@Composable
fun Display(text: String, size: TextUnit = 34.sp, color: Color = C.Ivory, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontFamily = Bodoni, fontSize = size, fontWeight = FontWeight.Medium, color = color, letterSpacing = (-0.02).em, lineHeight = size * 1.08))

/** Bodoni italic, for reflective lines and Wrapped captions. */
@Composable
fun Reflective(text: String, size: TextUnit = 21.sp, color: Color = C.Ivory, center: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontFamily = Bodoni, fontStyle = FontStyle.Italic, fontSize = size, color = color, lineHeight = size * 1.25, textAlign = if (center) TextAlign.Center else TextAlign.Start))

/** Small section label, sentence case. */
@Composable
fun Eyebrow(text: String, color: Color = C.Gold) =
    Text(text, style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color, letterSpacing = 0.01.em))

@Composable
fun Body(text: String, color: Color = C.Muted, size: TextUnit = 15.sp, center: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontFamily = Manrope, fontSize = size, color = color, lineHeight = size * 1.5, textAlign = if (center) TextAlign.Center else TextAlign.Start))

@Composable
fun Strong(text: String, size: TextUnit = 16.sp, color: Color = C.Ivory, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontFamily = Manrope, fontSize = size, fontWeight = FontWeight.SemiBold, color = color, lineHeight = size * 1.35))

// ================================================================== motion

object Motion {
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Enter = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Exit = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val Silk = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    fun <T> velvet() = spring<T>(dampingRatio = 0.9f, stiffness = 380f)
    fun <T> jewel() = spring<T>(dampingRatio = 0.55f, stiffness = 700f)
    fun <T> dial() = spring<T>(dampingRatio = 0.8f, stiffness = 160f)
    fun <T> weight() = spring<T>(dampingRatio = 1f, stiffness = 200f)
}

/** True when the system has animations off or the user asked Reelax for less motion. */
val LocalReduceMotion = staticCompositionLocalOf { false }

fun systemReducesMotion(ctx: android.content.Context): Boolean =
    Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

@Composable
fun <T> motion(spec: AnimationSpec<T>): AnimationSpec<T> = if (LocalReduceMotion.current) snap() else spec

// ================================================================== haptics

class Haptics(private val view: View) {
    fun tick() = go(HapticFeedbackConstants.CLOCK_TICK)
    fun light() = go(HapticFeedbackConstants.VIRTUAL_KEY)
    fun confirm() = go(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    fun reject() = go(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
    private fun go(c: Int) { if (Store.haptics()) view.performHapticFeedback(c) }
}

@Composable
fun rememberHaptics(): Haptics {
    val v = LocalView.current
    return remember(v) { Haptics(v) }
}

// ================================================================== theme

@Composable
fun ReelaxTheme(dark: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    C.p = if (dark) Nocturne else Ivoire
    val p = C.p
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.gold, onPrimary = p.onGold, primaryContainer = p.goldBright,
        background = p.bg, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
        surfaceContainer = p.raised, surfaceContainerHigh = p.high, surfaceContainerHighest = p.high,
        onSurfaceVariant = p.muted, outline = p.faint, outlineVariant = p.line,
        secondary = p.plum, tertiary = p.saffron, error = p.garnet,
    )
    val reduce = Store.reduceMotion() || systemReducesMotion(ctx)
    CompositionLocalProvider(LocalReduceMotion provides reduce) {
        MaterialTheme(colorScheme = scheme, typography = ReelaxType, content = content)
    }
}

// ================================================================== surfaces

val CardShape = RoundedCornerShape(28.dp)
val TileShape = RoundedCornerShape(20.dp)
val ArchShape = RoundedCornerShape(CornerSize(50), CornerSize(50), CornerSize(28.dp), CornerSize(28.dp))
val Pill = RoundedCornerShape(50)

@Composable
fun RCard(
    modifier: Modifier = Modifier,
    tint: Color = C.Raised,
    padding: Dp = 20.dp,
    shape: androidx.compose.ui.graphics.Shape = CardShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(shape).background(tint).border(1.dp, C.Line, shape).padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** Fades and lifts content in, staggered by [index], so screens settle like a movement. */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    if (LocalReduceMotion.current) { content(); return }
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * 45L)
        a.animateTo(1f, tween(480, easing = Motion.Enter))
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 28.dp.toPx() }) { content() }
}

/** Press feedback for anything tappable: a small jewel-spring squeeze, a light tick, no ripple. */
fun Modifier.pressable(enabled: Boolean = true, onClickLabel: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val s by animateFloatAsState(if (pressed && !reduce) 0.97f else 1f, Motion.jewel(), label = "press")
    val h = rememberHaptics()
    this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (pressed) 0.88f else 1f }
        .clickable(src, null, enabled = enabled, onClickLabel = onClickLabel) { h.light(); onClick() }
}

// ================================================================== buttons and chips

@Composable
fun GoldButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.defaultMinSize(minHeight = 52.dp).clip(Pill)
            .background(if (enabled) C.Gold else C.Gold.copy(alpha = 0.32f))
            .pressable(enabled, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = TextStyle(fontFamily = Manrope, color = C.OnGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
}

@Composable
fun GhostButton(label: String, modifier: Modifier = Modifier, color: Color = C.Ivory, onClick: () -> Unit) {
    Box(
        modifier.defaultMinSize(minHeight = 52.dp).clip(Pill).border(1.dp, color.copy(alpha = 0.32f), Pill)
            .pressable(onClick = onClick).padding(horizontal = 22.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = TextStyle(fontFamily = Manrope, color = color, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)) }
}

@Composable
fun TextLink(label: String, modifier: Modifier = Modifier, color: Color = C.Muted, onClick: () -> Unit) {
    Box(modifier.defaultMinSize(minHeight = 48.dp).clip(Pill).pressable(onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, style = TextStyle(fontFamily = Manrope, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
    }
}

/** [jewel] puts the small gold diamond before the label. It's drawn, since neither font has a ◆. */
@Composable
fun Chip(label: String, selected: Boolean, jewel: Boolean = false, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) C.GoldSoft else Color.Transparent, tween(160), label = "chip")
    val fg = if (selected) C.Gold else C.Muted
    Box(
        Modifier.defaultMinSize(minHeight = 40.dp).clip(Pill).background(bg)
            .border(1.dp, if (selected) C.Gold else C.Line, Pill)
            .pressable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (jewel) Box(Modifier.padding(start = 1.dp, end = 7.dp).size(5.dp).graphicsLayer { rotationZ = 45f }.background(fg))
            Text(label, style = TextStyle(fontFamily = Manrope, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

/** Round 48dp icon button with a hairline edge. */
@Composable
fun RoundButton(desc: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(Pill).border(1.dp, C.Line, Pill).pressable(onClickLabel = desc, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ================================================================== numbers

/**
 * A number that counts up from zero the first time it appears, then rolls only the digits
 * that change, like a date wheel.
 */
@Composable
fun RollingNumber(value: Int, style: TextStyle, modifier: Modifier = Modifier, countUp: Boolean = true) {
    val reduce = LocalReduceMotion.current
    var settled by remember { mutableStateOf(!countUp || reduce || value == 0) }
    val a = remember { Animatable(if (settled) value.toFloat() else 0f) }
    LaunchedEffect(Unit) {
        if (!settled) { a.animateTo(value.toFloat(), tween(800, easing = Motion.Enter)); settled = true }
    }
    if (!settled) { Text(a.value.roundToInt().toString(), modifier, style = style); return }
    RollingText(value.toString(), style, modifier)
}

/** Rolls each changed character vertically. Digits are keyed from the right so tens stay tens. */
@Composable
fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    Row(modifier) {
        text.forEachIndexed { i, ch ->
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        if (reduce) fadeIn(snap()) togetherWith fadeOut(snap())
                        else {
                            val up = targetState > initialState
                            (slideInVertically(Motion.dial()) { if (up) it else -it } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(Motion.dial()) { if (up) -it else it } + fadeOut(tween(120)))
                        }.using(SizeTransform(clip = true))
                    },
                    label = "digit",
                ) { Text(it.toString(), style = style) }
            }
        }
    }
}

/** The scroll odometer: each digit in its own small cell, rolling as it changes. */
@Composable
fun Odometer(value: String, size: TextUnit = 20.sp) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        value.forEachIndexed { i, ch ->
            key(value.length - i) {
                if (ch.isDigit()) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(C.High).padding(horizontal = 3.dp, vertical = 1.dp)) {
                        RollingText(ch.toString(), numeral(size, weight = FontWeight.Medium))
                    }
                } else Text(ch.toString(), style = numeral(size, weight = FontWeight.Medium))
            }
        }
    }
}

// ================================================================== the dial

/**
 * The hero ring: a minute track of fine ticks, a matte track and an arc in the mood colour.
 * Past 100% a second, thinner garnet lap draws outside it. A soft bloom sits behind.
 */
@Composable
fun Dial(progress: Float, color: Color, size: Dp, stroke: Dp = 12.dp, bloom: Boolean = true, content: @Composable () -> Unit) {
    val reduce = LocalReduceMotion.current
    val sweep = remember { Animatable(if (reduce) progress else 0f) }
    LaunchedEffect(progress) { if (reduce) sweep.snapTo(progress) else sweep.animateTo(progress, Motion.dial()) }
    val track = C.High
    val tick = C.Faint
    val over = C.Ruby
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            if (bloom) drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), center, this.size.minDimension * 0.5f),
                this.size.minDimension * 0.5f,
            )
            val outer = w * 0.6f
            val inset = w / 2 + outer + 2.dp.toPx()
            val arc = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val tl = Offset(inset, inset)
            drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(w))
            val r = arc.width / 2 - w / 2 - 8.dp.toPx()
            for (i in 0 until 60) {
                val ang = Math.toRadians(i * 6.0 - 90)
                val len = if (i % 5 == 0) 7.dp.toPx() else 3.dp.toPx()
                drawLine(
                    tick.copy(alpha = if (i % 5 == 0) 0.55f else 0.25f),
                    Offset((center.x + r * cos(ang)).toFloat(), (center.y + r * sin(ang)).toFloat()),
                    Offset((center.x + (r - len) * cos(ang)).toFloat(), (center.y + (r - len) * sin(ang)).toFloat()),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }
            val p = sweep.value
            if (p > 0f) drawArc(color, -90f, 360f * p.coerceAtMost(1f), false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
            if (p > 1f) {
                val o = inset - w / 2 - outer / 2 - 1.dp.toPx()
                drawArc(over, -90f, 360f * (p - 1f).coerceAtMost(1f), false, Offset(o, o),
                    Size(this.size.width - o * 2, this.size.height - o * 2), style = Stroke(outer, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

/** Kept for older call sites. */
@Composable
fun Ring(progress: Float, color: Color, size: Dp, stroke: Dp = 12.dp, content: @Composable () -> Unit) =
    Dial(progress, color, size, stroke, bloom = false, content = content)

// ================================================================== engraving

/** Guilloché: fine wavy concentric rings, like a watch dial. Turns very slowly unless motion is reduced. */
@Composable
fun Guilloche(modifier: Modifier = Modifier, color: Color = C.Gold, rings: Int = 26, centerY: Float = 0.62f, speed: Float = 1f) {
    val reduce = LocalReduceMotion.current
    var angle by remember { mutableFloatStateOf(0f) }
    if (!reduce && speed != 0f) LaunchedEffect(speed) {
        // One turn takes four minutes (about 1.5° a second), too slow to need every frame.
        // Step it about ten times a second, well under a pixel each time, and rotate the drawn
        // layer rather than redrawing all the rings, so the engraving costs almost nothing.
        val period = (240_000 / speed).toLong()
        val step = (100 / speed).toLong().coerceIn(33L, 100L)
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it } // waits while the app is in the background
            angle = ((now - start) % period) / period.toFloat() * 360f
            delay(step)
        }
    }
    Box(modifier.graphicsLayer {
        rotationZ = angle
        transformOrigin = TransformOrigin(0.5f, centerY)
    }.drawWithCache {
        val cx = size.width / 2; val cy = size.height * centerY
        val base = size.minDimension * 0.12f
        val step = size.maxDimension * 0.022f
        val paths = (0 until rings).map { i ->
            Path().apply {
                var a = 0
                while (a <= 360) {
                    val t = a * PI / 180
                    val r = base + i * step + sin(t * 12 + i * 0.35) * step * 0.7
                    val x = (cx + r * cos(t)).toFloat(); val y = (cy + r * sin(t)).toFloat()
                    if (a == 0) moveTo(x, y) else lineTo(x, y)
                    a += 3
                }
                close()
            }
        }
        onDrawBehind {
            paths.forEachIndexed { i, p ->
                drawPath(p, color.copy(alpha = (0.16f - i * 0.004f).coerceAtLeast(0.03f)), style = Stroke(0.6.dp.toPx()))
            }
        }
    })
}

/** The arch-shaped hero card that holds the dial. */
@Composable
fun ArchCard(modifier: Modifier = Modifier, accent: Color = C.Line, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(ArchShape).background(C.Card).border(1.dp, accent, ArchShape),
        contentAlignment = Alignment.Center,
    ) {
        Guilloche(Modifier.matchParentSize())
        content()
    }
}

// ================================================================== charts

/** Seven-day bars with a dashed limit line. The picked day is in the mood colour. */
@Composable
fun WeekBars(days: List<Pair<LocalDate, Int>>, limit: Int, selected: Int = days.size - 1, onSelect: (Int) -> Unit = {}) {
    val max = maxOf(days.maxOfOrNull { it.second } ?: 0, limit, 1)
    val reduce = LocalReduceMotion.current
    val grow = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700, easing = Motion.Enter)) }
    val h = rememberHaptics()
    val track = C.High; val gold = C.Gold; val ruby = C.Ruby; val ink = C.Ivory
    val sel = days.getOrNull(selected)?.second ?: 0
    val selColor = statusColor(sel, limit)
    Column {
        Canvas(Modifier.fillMaxWidth().height(120.dp).pointerInput(days.size) {
            detectTapGestures { o -> h.tick(); onSelect((o.x / (size.width / days.size)).toInt().coerceIn(0, days.size - 1)) }
        }) {
            val n = days.size
            val slot = size.width / n
            val barW = minOf(slot * 0.42f, 22.dp.toPx())
            days.forEachIndexed { i, (_, v) ->
                val bh = size.height * (v.toFloat() / max) * grow.value
                val x = i * slot + (slot - barW) / 2
                val color = when {
                    i == selected -> selColor
                    v > limit -> ruby.copy(alpha = 0.55f)
                    else -> gold.copy(alpha = 0.35f)
                }
                drawRoundRect(track, Offset(x, 0f), Size(barW, size.height), CornerRadius(barW / 2))
                if (bh > 0) drawRoundRect(color, Offset(x, size.height - bh), Size(barW, bh), CornerRadius(barW / 2))
            }
            val ly = size.height * (1 - limit.toFloat() / max)
            drawLine(ink.copy(alpha = 0.35f), Offset(0f, ly), Offset(size.width, ly), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            days.forEachIndexed { i, (d, _) ->
                Text(
                    Stats.dayLabel(d), Modifier.weight(1f),
                    style = TextStyle(fontFamily = Manrope, fontSize = 12.sp, textAlign = TextAlign.Center, color = if (i == selected) C.Gold else C.Faint),
                )
            }
        }
    }
}

/** A thin share bar. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduce) snap() else tween(800, easing = Motion.Enter), label = "bar")
    Box(modifier.fillMaxWidth().height(4.dp).clip(Pill).background(C.High)) {
        Box(Modifier.fillMaxWidth(f).height(4.dp).clip(Pill).background(color))
    }
}

// ================================================================== seals

/** A wax seal: scalloped gold medallion when earned, a progress ring when not. */
@Composable
fun Seal(earned: Boolean, progress: Float, size: Dp = 64.dp) {
    val gold = C.Gold; val on = C.OnGold; val track = C.High
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        if (earned) {
            val path = Path()
            val n = 18
            for (i in 0..n * 2) {
                val a = i * PI / n
                val r = if (i % 2 == 0) s * 0.5f else s * 0.455f
                val x = (center.x + r * cos(a)).toFloat(); val y = (center.y + r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, gold)
            drawCircle(on.copy(alpha = 0.5f), s * 0.34f, center, style = Stroke(0.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 4f))))
            val c = Path().apply {
                moveTo(s * 0.36f, s * 0.52f); lineTo(s * 0.46f, s * 0.62f); lineTo(s * 0.65f, s * 0.40f)
            }
            drawPath(c, on, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
        } else {
            val w = 3.dp.toPx()
            drawCircle(track, s / 2 - w, center, style = Stroke(w))
            drawArc(gold, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(w, w), Size(s - 2 * w, s - 2 * w), style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}

// ================================================================== navigation

enum class NavIcon { Today, Earn, Insights, Wrapped, Settings }

@Composable
fun NavGlyph(icon: NavIcon, color: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val st = Stroke(1.75.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        when (icon) {
            NavIcon.Today -> {
                // A small arch with the jewel inside.
                val p = Path().apply {
                    moveTo(s * 0.2f, s * 0.86f); lineTo(s * 0.2f, s * 0.46f)
                    arcTo(androidx.compose.ui.geometry.Rect(s * 0.2f, s * 0.16f, s * 0.8f, s * 0.76f), 180f, 180f, false)
                    lineTo(s * 0.8f, s * 0.86f); close()
                }
                drawPath(p, color, style = st)
                drawCircle(color, s * 0.07f, Offset(s / 2, s * 0.54f))
            }
            NavIcon.Earn -> {
                // Code brackets: the reel tax.
                drawPath(Path().apply { moveTo(s * 0.36f, s * 0.28f); lineTo(s * 0.14f, s * 0.5f); lineTo(s * 0.36f, s * 0.72f) }, color, style = st)
                drawPath(Path().apply { moveTo(s * 0.64f, s * 0.28f); lineTo(s * 0.86f, s * 0.5f); lineTo(s * 0.64f, s * 0.72f) }, color, style = st)
                drawLine(color, Offset(s * 0.56f, s * 0.24f), Offset(s * 0.44f, s * 0.76f), st.width, cap = StrokeCap.Round)
            }
            NavIcon.Insights -> {
                drawLine(color, Offset(s * 0.14f, s * 0.84f), Offset(s * 0.86f, s * 0.84f), st.width, cap = StrokeCap.Round)
                listOf(0.28f to 0.5f, 0.5f to 0.2f, 0.72f to 0.62f).forEach { (x, top) ->
                    drawLine(color, Offset(s * x, s * 0.72f), Offset(s * x, s * top), st.width, cap = StrokeCap.Round)
                }
            }
            NavIcon.Wrapped -> {
                drawRoundRect(color, Offset(s * 0.26f, s * 0.12f), Size(s * 0.48f, s * 0.76f), CornerRadius(s * 0.12f), style = st)
                drawLine(color, Offset(s * 0.38f, s * 0.3f), Offset(s * 0.62f, s * 0.3f), st.width, cap = StrokeCap.Round)
            }
            NavIcon.Settings -> {
                for (i in 0..1) {
                    val y = s * (0.32f + i * 0.36f)
                    drawLine(color, Offset(s * 0.14f, y), Offset(s * 0.86f, y), st.width, cap = StrokeCap.Round)
                    val x = s * listOf(0.36f, 0.64f)[i]
                    drawCircle(C.Ink, s * 0.1f, Offset(x, y))
                    drawCircle(color, s * 0.1f, Offset(x, y), style = st)
                }
            }
        }
    }
}

val NAV_ITEMS = listOf(NavIcon.Today to "Today", NavIcon.Earn to "Earn", NavIcon.Insights to "Insights", NavIcon.Wrapped to "Wrapped")

/**
 * The dock: a floating capsule with a gold lozenge behind the active tab.
 * The lozenge stretches as it travels (its leading edge runs ahead on a stiffer spring),
 * icons lift and swell on the jewel spring, and every press squeezes with a light tick.
 */
@Composable
fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val h = rememberHaptics()
    val reduce = LocalReduceMotion.current
    val n = NAV_ITEMS.size

    // Two edges, two springs: the edge in the direction of travel is quick, the trailing one lags.
    val left = remember { Animatable(selected.toFloat()) }
    val right = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        val t = selected.toFloat()
        if (reduce) { left.snapTo(t); right.snapTo(t); return@LaunchedEffect }
        val toRight = t > left.value
        val fast = spring<Float>(dampingRatio = 0.78f, stiffness = 520f)
        val slow = spring<Float>(dampingRatio = 0.9f, stiffness = 170f)
        launch { left.animateTo(t, if (toRight) slow else fast) }
        launch { right.animateTo(t, if (toRight) fast else slow) }
    }

    val gold = C.Gold
    val dock = RoundedCornerShape(30.dp)
    val edge = Brush.verticalGradient(listOf(C.Gold.copy(alpha = 0.34f), C.Gold.copy(alpha = 0.06f)))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(68.dp).clip(dock).background(C.Raised).border(1.dp, edge, dock),
    ) {
        val slot = maxWidth / n
        val inset = 6.dp
        // The gold lozenge behind the active tab.
        Box(
            Modifier
                .offset(x = slot * left.value + inset)
                .width(slot * (right.value - left.value + 1f) - inset * 2)
                .fillMaxHeight()
                .padding(vertical = inset)
                .clip(Pill)
                .background(gold.copy(alpha = 0.13f))
                .border(1.dp, gold.copy(alpha = 0.38f), Pill),
        )
        Row(Modifier.fillMaxSize()) {
            NAV_ITEMS.forEachIndexed { i, (icon, label) ->
                NavItem(icon, label, i == selected, Modifier.weight(1f)) {
                    if (i != selected) { h.light(); onSelect(i) } else h.tick()
                }
            }
        }
    }
}

@Composable
private fun NavItem(icon: NavIcon, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val scale by animateFloatAsState(
        when { reduce -> 1f; pressed -> 0.88f; on -> 1.08f; else -> 1f }, Motion.jewel(), label = "navScale",
    )
    val lift by animateFloatAsState(if (on && !reduce) -2f else 0f, Motion.jewel(), label = "navLift")
    val tint by animateColorAsState(if (on) C.Gold else C.Faint, tween(220, easing = Motion.Standard), label = "navTint")
    val text by animateColorAsState(if (on) C.Ivory else C.Faint, tween(220, easing = Motion.Standard), label = "navText")
    Column(
        modifier.fillMaxHeight()
            .selectable(on, src, null, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift.dp.toPx() }) {
            NavGlyph(icon, tint)
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = TextStyle(fontFamily = Manrope, fontSize = 12.sp, color = text, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
        )
    }
}

// ================================================================== inputs

/** A slider with a round gold thumb, a thin track and a halo while dragged. No stock stop dots or gaps. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RoyalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val dragged by src.collectIsDraggedAsState()
    val halo by animateFloatAsState(if (pressed || dragged) 1f else 0f, Motion.velvet(), label = "halo")
    val gold = C.Gold; val bright = C.GoldBright; val track = C.High
    androidx.compose.material3.Slider(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth(), valueRange = valueRange, steps = steps,
        onValueChangeFinished = onValueChangeFinished, interactionSource = src,
        thumb = {
            Canvas(Modifier.size(28.dp)) {
                if (halo > 0f) drawCircle(gold.copy(alpha = 0.2f * halo), size.minDimension / 2 + 6.dp.toPx() * halo)
                drawCircle(bright, size.minDimension / 2 - 2.dp.toPx())
            }
        },
        track = { state ->
            val f = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
                drawRoundRect(gold, size = Size(size.width * f, size.height), cornerRadius = CornerRadius(size.height / 2))
            }
        },
    )
}

@Composable
fun royalSlider() = SliderDefaults.colors(
    thumbColor = C.GoldBright, activeTrackColor = C.Gold, inactiveTrackColor = C.High,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
)

@Composable
fun royalSwitch() = SwitchDefaults.colors(
    checkedThumbColor = C.OnGold, checkedTrackColor = C.Gold, checkedBorderColor = C.Gold,
    uncheckedThumbColor = C.Faint, uncheckedTrackColor = C.High, uncheckedBorderColor = C.Line,
)

@Composable
fun royalField() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line,
    focusedTextColor = C.Ivory, unfocusedTextColor = C.Ivory, cursorColor = C.Gold,
    focusedLabelColor = C.Gold, unfocusedLabelColor = C.Muted,
)

/** A full-bleed screen background with optional engraving, used by onboarding and story slides. */
@Composable
fun Backdrop(color: Color = C.Ink, engraved: Boolean = false, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(color)) {
        if (engraved) Guilloche(Modifier.fillMaxSize(), centerY = 0.4f)
        content()
    }
}

/** Gap helper. */
@Composable
fun Gap(h: Dp) = Box(Modifier.height(h).width(1.dp))
