package com.reelax.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Royal matte palette: deep aubergine ink, muted gold, ivory text. No gloss, no glow. */
object C {
    val Ink = Color(0xFF0E0B16)
    val Card = Color(0xFF17121F)
    val Raised = Color(0xFF211A2C)
    val Line = Color(0xFFD4AF6A).copy(alpha = 0.12f)
    val Gold = Color(0xFFD4AF6A)
    val GoldSoft = Color(0xFFD4AF6A).copy(alpha = 0.14f)
    val Ivory = Color(0xFFEFE7D6)
    val Muted = Color(0xFFEFE7D6).copy(alpha = 0.58f)
    val Faint = Color(0xFFEFE7D6).copy(alpha = 0.32f)
    val Plum = Color(0xFF6B4FA0)
    val Amber = Color(0xFFE89A48)
    val Ruby = Color(0xFFC94A5C)
    val Jade = Color(0xFF6FAE8E)
}

val Serif = FontFamily.Serif

@Composable
fun ReelaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Gold, onPrimary = C.Ink, background = C.Ink, surface = C.Card,
            onSurface = C.Ivory, onBackground = C.Ivory, secondary = C.Plum,
        ),
        content = content,
    )
}

/** Status colour for a count against an allowance. */
fun statusColor(used: Int, allowance: Int): Color = when {
    used > allowance -> C.Ruby
    used >= allowance * 0.8 -> C.Amber
    else -> C.Gold
}

// ------------------------------------------------------------------ type

@Composable
fun Display(text: String, size: TextUnit = 34.sp, color: Color = C.Ivory, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontFamily = Serif, fontSize = size, fontWeight = FontWeight.SemiBold, color = color, letterSpacing = (-0.5).sp))

@Composable
fun Eyebrow(text: String, color: Color = C.Gold) =
    Text(text.uppercase(), style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.4.sp, color = color))

@Composable
fun Body(text: String, color: Color = C.Muted, size: TextUnit = 14.sp, center: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, modifier = modifier, style = TextStyle(fontSize = size, color = color, lineHeight = size * 1.45, textAlign = if (center) TextAlign.Center else TextAlign.Start))

@Composable
fun Strong(text: String, size: TextUnit = 16.sp, color: Color = C.Ivory) =
    Text(text, style = TextStyle(fontSize = size, fontWeight = FontWeight.SemiBold, color = color))

// ------------------------------------------------------------------ surfaces

val CardShape = RoundedCornerShape(24.dp)

@Composable
fun RCard(
    modifier: Modifier = Modifier,
    tint: Color = C.Card,
    padding: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(tint).border(1.dp, C.Line, CardShape).padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** Fades and lifts content in, staggered by [index], so screens settle in smoothly. */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(index * 55L)
        a.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 36f }) { content() }
}

// ------------------------------------------------------------------ buttons

@Composable
fun GoldButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (enabled) C.Gold else C.Gold.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = TextStyle(color = C.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)) }
}

@Composable
fun GhostButton(label: String, modifier: Modifier = Modifier, color: Color = C.Gold, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = TextStyle(color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)) }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(if (selected) C.GoldSoft else Color.Transparent)
            .border(1.dp, if (selected) C.Gold else C.Line, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    ) { Text(label, style = TextStyle(color = if (selected) C.Gold else C.Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)) }
}

// ------------------------------------------------------------------ data viz

/** The hero ring: a matte track with a gold arc that sweeps to today's share of the allowance. */
@Composable
fun Ring(progress: Float, color: Color, size: Dp, stroke: Dp = 14.dp, content: @Composable () -> Unit) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(C.Raised, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
            // Fine tick marks for a watch-face feel.
            val r = this.size.minDimension / 2 - w - 8.dp.toPx()
            for (i in 0 until 60) {
                val ang = Math.toRadians(i * 6.0 - 90)
                val len = if (i % 5 == 0) 7.dp.toPx() else 3.dp.toPx()
                val cx = center.x; val cy = center.y
                drawLine(
                    C.Faint.copy(alpha = if (i % 5 == 0) 0.5f else 0.22f),
                    Offset((cx + r * Math.cos(ang)).toFloat(), (cy + r * Math.sin(ang)).toFloat()),
                    Offset((cx + (r - len) * Math.cos(ang)).toFloat(), (cy + (r - len) * Math.sin(ang)).toFloat()),
                    strokeWidth = 1.2.dp.toPx(),
                )
            }
            if (p > 0f) drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Seven-day bars with a dashed limit line. Today is gold, other days muted. */
@Composable
fun WeekBars(days: List<Pair<LocalDate, Int>>, limit: Int, selected: Int = days.size - 1, onSelect: (Int) -> Unit = {}) {
    val max = maxOf(days.maxOfOrNull { it.second } ?: 0, limit, 1)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Column {
        Canvas(Modifier.fillMaxWidth().height(120.dp).pointerInput(days.size) {
            detectTapGestures { o -> onSelect((o.x / (size.width / days.size)).toInt().coerceIn(0, days.size - 1)) }
        }) {
            val n = days.size
            val slot = size.width / n
            val barW = slot * 0.42f
            days.forEachIndexed { i, (_, v) ->
                val h = size.height * (v.toFloat() / max) * grow.value
                val x = i * slot + (slot - barW) / 2
                val color = when {
                    i == selected -> statusColor(v, limit)
                    v > limit -> C.Ruby.copy(alpha = 0.55f)
                    else -> C.Gold.copy(alpha = 0.35f)
                }
                drawRoundRect(C.Raised, Offset(x, 0f), Size(barW, size.height), androidx.compose.ui.geometry.CornerRadius(barW / 2))
                if (h > 0) drawRoundRect(color, Offset(x, size.height - h), Size(barW, h), androidx.compose.ui.geometry.CornerRadius(barW / 2))
            }
            val ly = size.height * (1 - limit.toFloat() / max)
            drawLine(C.Ivory.copy(alpha = 0.35f), Offset(0f, ly), Offset(size.width, ly), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            days.forEachIndexed { i, (d, _) ->
                Text(
                    Stats.dayLabel(d), Modifier.weight(1f),
                    style = TextStyle(fontSize = 11.sp, textAlign = TextAlign.Center, color = if (i == selected) C.Gold else C.Faint),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ nav icons (drawn, no icon font)

enum class NavIcon { Today, Goals, Wrapped, Settings }

@Composable
fun NavGlyph(icon: NavIcon, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val s = size.minDimension
        val st = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
        when (icon) {
            NavIcon.Today -> {
                drawArc(color, -60f, 300f, false, Offset(s * 0.12f, s * 0.12f), Size(s * 0.76f, s * 0.76f), style = st)
                drawCircle(color, s * 0.07f, Offset(s / 2, s * 0.12f))
            }
            NavIcon.Goals -> {
                drawCircle(color, s * 0.4f, center, style = st)
                drawCircle(color, s * 0.2f, center, style = st)
                drawCircle(color, s * 0.05f, center)
            }
            NavIcon.Wrapped -> {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.12f, s * 0.78f); lineTo(s * 0.12f, s * 0.32f); lineTo(s * 0.34f, s * 0.52f)
                    lineTo(s * 0.5f, s * 0.2f); lineTo(s * 0.66f, s * 0.52f); lineTo(s * 0.88f, s * 0.32f)
                    lineTo(s * 0.88f, s * 0.78f); close()
                }
                drawPath(p, color, style = st)
            }
            NavIcon.Settings -> {
                for (i in 0..2) {
                    val y = s * (0.25f + i * 0.25f)
                    drawLine(color, Offset(s * 0.12f, y), Offset(s * 0.88f, y), st.width, cap = StrokeCap.Round)
                    val x = s * listOf(0.32f, 0.68f, 0.45f)[i]
                    drawCircle(C.Ink, s * 0.09f, Offset(x, y))
                    drawCircle(color, s * 0.09f, Offset(x, y), style = st)
                }
            }
        }
    }
}

@Composable
fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(NavIcon.Today to "Today", NavIcon.Goals to "Earn", NavIcon.Wrapped to "Wrapped", NavIcon.Settings to "Settings")
    Row(
        Modifier.fillMaxWidth().background(C.Card).border(1.dp, C.Line).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            val tint by androidx.compose.animation.animateColorAsState(if (on) C.Gold else C.Faint, label = "nav")
            Column(
                Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NavGlyph(icon, tint)
                Text(label, style = TextStyle(fontSize = 11.sp, color = tint, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
                Box(Modifier.size(4.dp).clip(RoundedCornerShape(50)).background(if (on) C.Gold else Color.Transparent))
            }
        }
    }
}

// ------------------------------------------------------------------ input colours

@Composable
fun royalSlider() = SliderDefaults.colors(
    thumbColor = C.Gold, activeTrackColor = C.Gold, inactiveTrackColor = C.Raised,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
)

@Composable
fun royalSwitch() = SwitchDefaults.colors(
    checkedThumbColor = C.Ink, checkedTrackColor = C.Gold,
    uncheckedThumbColor = C.Faint, uncheckedTrackColor = C.Raised, uncheckedBorderColor = C.Line,
)

@Composable
fun royalField() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.Gold, unfocusedBorderColor = C.Line,
    focusedTextColor = C.Ivory, unfocusedTextColor = C.Ivory, cursorColor = C.Gold,
    focusedLabelColor = C.Gold, unfocusedLabelColor = C.Muted,
)
