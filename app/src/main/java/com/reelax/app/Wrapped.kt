package com.reelax.app

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ================================================================== Wrapped tab

@Composable
fun WrappedScreen(tick: Int) {
    tick
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val w = Stats.week(ctx)

    Reveal(0) { Display("Wrapped", 34.sp) }

    Reveal(1) {
        Box(
            Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(28.dp)).background(Story.Plum)
                .pressable(onClickLabel = "Play Wrapped") { nav(Sub.Story) },
        ) {
            Guilloche(Modifier.matchParentSize(), color = Story.Gold, centerY = 0.9f)
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Bottom) {
                Text(weekRange(), style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Story.Gold))
                Spacer(Modifier.height(6.dp))
                Text("Your week,\nwrapped.", style = TextStyle(fontFamily = Bodoni, fontSize = 40.sp, color = Story.Ivory, lineHeight = 42.sp))
                Spacer(Modifier.height(16.dp))
                Box(Modifier.clip(Pill).background(Story.Gold).padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Play the story", style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Story.OnGold))
                }
            }
        }
    }

    if (w.reels == 0) Reveal(2) {
        RCard {
            Eyebrow("Quiet so far")
            Body("Nothing counted in the last seven days. Your Wrapped fills in as Reelax counts.", C.Muted, 14.sp)
        }
    }

    Reveal(3) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("reels", "${w.reels}", Modifier.weight(1f))
            Tile("in reels", Stats.formatTime(w.seconds), Modifier.weight(1f))
        }
    }
    Reveal(4) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("scrolled", Stats.formatDistance(w.meters), Modifier.weight(1f))
            Tile("days under your line", "${w.daysUnderLimit}/7", Modifier.weight(1f))
        }
    }
    Reveal(5) {
        RCard {
            Eyebrow("This week by app")
            AppBreakdown(Stats.weekByApp(), Store.limit() * 7, C.Gold)
        }
    }
    Reveal(6) {
        RCard {
            Eyebrow("Past weeks")
            (1..4).forEach { k ->
                val n = Stats.weekReels(k)
                val end = LocalDate.now().minusDays(7L * k)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Body("${end.minusDays(6).format(DAY)} – ${end.format(DAY)}", C.Ivory, 14.sp)
                    Spacer(Modifier.weight(1f))
                    Text("$n", style = numeral(20.sp, C.Gold, FontWeight.Medium))
                }
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    RCard(modifier, padding = 16.dp, shape = TileShape) {
        Text(value, style = numeral(26.sp, weight = FontWeight.Medium))
        Body(label, C.Muted, 12.sp)
    }
}

private val DAY = DateTimeFormatter.ofPattern("d MMM")
private fun weekRange(): String {
    val t = LocalDate.now()
    return "${t.minusDays(6).format(DAY)} – ${t.format(DAY)}"
}

// ================================================================== the story

/** Fixed story colours: cards look the same whatever theme the phone is in, so they share well. */
object Story {
    val Plum = Color(0xFF1E1530)
    val Night = Color(0xFF120E24)
    val Ivory = Color(0xFFF2EADB)
    val Ink = Color(0xFF1A1420)
    val Gold = Color(0xFFD9B872)
    val OnGold = Color(0xFF1A1208)
    val Garnet = Color(0xFF4A1622)
    val Jade = Color(0xFF7DBB9A)
    val JadeInk = Color(0xFF10231A)
    val Saffron = Color(0xFFE7A04F)
}

private class Slide(val bg: Color, val fg: Color, val content: @Composable (Color) -> Unit)

private const val SLIDE_MS = 6000f

@Composable
fun WrappedStory(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val reduce = LocalReduceMotion.current
    val h = rememberHaptics()
    val w = remember { Stats.week(ctx) }
    val slides = remember { buildSlides(ctx, w) }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()

    BackHandler { onClose() }
    LaunchedEffect(Unit) { Store.setWrappedSeen(LocalDate.now().toString()) }

    // A frame clock rather than an animation, so holding a finger simply stops time.
    LaunchedEffect(index) {
        progress = 0f
        if (reduce) { progress = 1f; return@LaunchedEffect }
        var last = withFrameMillis { it }
        while (progress < 1f) {
            val now = withFrameMillis { it }
            if (!paused) progress = (progress + (now - last) / SLIDE_MS).coerceAtMost(1f)
            last = now
        }
        if (index < slides.lastIndex) index++
    }

    val slide = slides[index]
    Box(Modifier.fillMaxSize().background(slide.bg)) {
        // The card itself, 9:16, recorded into a layer so it can be shared as an image.
        Box(
            Modifier.align(Alignment.Center).aspectRatio(9f / 16f)
                .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                .background(slide.bg),
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    if (reduce) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                    else (fadeIn(tween(420, 80)) + scaleIn(tween(520, easing = Motion.Enter), 0.97f)) togetherWith fadeOut(tween(160))
                },
                label = "slide",
            ) { i ->
                val s = slides[i]
                Box(Modifier.fillMaxSize().background(s.bg).padding(horizontal = 28.dp, vertical = 64.dp)) {
                    s.content(s.fg)
                }
                Text(
                    "reelax", Modifier.fillMaxSize().padding(top = 22.dp).wrapContentSize(Alignment.TopCenter),
                    style = TextStyle(fontFamily = Bodoni, fontSize = 14.sp, color = s.fg.copy(alpha = 0.6f)),
                )
            }
        }

        // Taps: left third goes back, the rest goes forward. Holding pauses.
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(
                onPress = { paused = true; tryAwaitRelease(); paused = false },
                onTap = { o ->
                    h.light()
                    if (o.x < size.width / 3f) { if (index > 0) index-- else progress = 0f }
                    else if (index < slides.lastIndex) index++
                },
            )
        })

        // Progress bars and close, outside the recorded card.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { i ->
                    val f = when { i < index -> 1f; i == index -> progress; else -> 0f }
                    Box(Modifier.weight(1f).height(3.dp).clip(Pill).background(slide.fg.copy(alpha = 0.22f))) {
                        Box(Modifier.fillMaxWidth(f).height(3.dp).background(slide.fg))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Brain-rot Wrapped", style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = slide.fg))
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(48.dp).clip(Pill).pressable(onClickLabel = "Close", onClick = onClose), contentAlignment = Alignment.Center) {
                    CloseGlyph(slide.fg)
                }
            }
        }

        // Share sits on the last slide, also outside the card.
        if (index == slides.lastIndex) {
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 56.dp)
                    .clip(Pill).background(slide.fg)
                    .pressable(onClickLabel = "Share") {
                        scope.launch {
                            val bmp = layer.toImageBitmap().asAndroidBitmap()
                            val dir = File(ctx.cacheDir, "wrapped").apply { mkdirs() }
                            val file = File(dir, "reelax-wrapped.png")
                            file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".share", file)
                            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .putExtra(Intent.EXTRA_TEXT, Stats.shareText(w))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            h.confirm()
                            ctx.startActivity(Intent.createChooser(send, "Share your Wrapped"))
                        }
                    }
                    .padding(horizontal = 28.dp, vertical = 15.dp),
            ) {
                Text("Share to story", style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = slide.bg))
            }
        }
    }
}

@Composable
private fun CloseGlyph(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val s = size.minDimension
        val st = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(s * 0.2f, s * 0.2f), Offset(s * 0.8f, s * 0.8f), st.width, cap = StrokeCap.Round)
        drawLine(color, Offset(s * 0.8f, s * 0.2f), Offset(s * 0.2f, s * 0.8f), st.width, cap = StrokeCap.Round)
    }
}

// ================================================================== slides

@Composable
private fun Big(text: String, color: Color, size: TextUnit = 96.sp) =
    Text(text, style = numeral(size, color).copy(lineHeight = size * 0.95f))

@Composable
private fun Line(text: String, color: Color, size: TextUnit = 22.sp, italic: Boolean = true) =
    Text(text, style = TextStyle(fontFamily = if (italic) Bodoni else Manrope, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = size, color = color, lineHeight = size * 1.25f))

@Composable
private fun Label(text: String, color: Color) =
    Text(text, style = TextStyle(fontFamily = Manrope, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = color))

/** Counts a number up from zero when its slide appears. */
@Composable
private fun CountUp(target: Double, color: Color, size: TextUnit = 96.sp, format: (Double) -> String) {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) target.toFloat() else 0f) }
    LaunchedEffect(Unit) { a.animateTo(target.toFloat(), tween(1100, easing = Motion.Enter)) }
    Big(format(a.value.toDouble()), color, size)
}

/** How many slides the story will show right now (some only appear when there's data for them). */
fun storySlideCount(ctx: android.content.Context): Int = buildSlides(ctx, Stats.week(ctx)).size

private fun buildSlides(ctx: android.content.Context, w: Stats.Week): List<Slide> {
    val out = mutableListOf<Slide>()
    val awakeMinutes = 16 * 60 * 7
    val peak = Stats.peakHour(7)
    val change = if (w.lastWeekReels > 0) (w.reels - w.lastWeekReels) * 100 / w.lastWeekReels else null

    out += Slide(Story.Plum, Story.Ivory) { fg ->
        Box(Modifier.fillMaxSize()) {
            Guilloche(Modifier.fillMaxSize(), color = Story.Gold, centerY = 0.45f, speed = 2f)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                Label(weekRange(), Story.Gold)
                Spacer(Modifier.height(10.dp))
                Text("Your week,\nwrapped.", style = TextStyle(fontFamily = Bodoni, fontSize = 52.sp, color = fg, lineHeight = 54.sp))
                Spacer(Modifier.height(12.dp))
                Line("Tap to begin.", fg.copy(alpha = 0.7f), 18.sp)
            }
        }
    }

    out += Slide(Story.Ivory, Story.Ink) { fg ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("This week you watched", fg)
            CountUp(w.reels.toDouble(), fg) { it.roundToInt().toString() }
            Line("reels.", fg, 30.sp)
            Spacer(Modifier.height(24.dp))
            if (w.reels > 0) Line("That's ${w.reels / 7} a day, about one every ${maxOf(1, awakeMinutes / w.reels)} minutes you were awake.", fg.copy(alpha = 0.8f), 20.sp)
            else Line("Not one. Remarkable.", fg.copy(alpha = 0.8f), 20.sp)
        }
    }

    out += Slide(Story.Night, Story.Ivory) { fg ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("Time spent in reels", Story.Gold)
            Big(Stats.formatTime(w.seconds), fg, 80.sp)
            Spacer(Modifier.height(20.dp))
            val films = w.seconds / 7200.0
            Line(
                when {
                    films >= 1.5 -> "Enough for ${films.toInt()} films and a long dinner."
                    films >= 0.5 -> "About one film's worth."
                    else -> "Less than a single episode. Well kept."
                }, fg.copy(alpha = 0.8f), 20.sp,
            )
        }
    }

    out += Slide(Story.Gold, Story.OnGold) { fg ->
        val km = w.meters / 1000
        val towers = w.meters / 828.0
        // One count for both the sentence and the drawing, so they always agree.
        val n = towers.roundToInt()
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("Your thumb travelled", fg)
            Row(verticalAlignment = Alignment.Bottom) {
                if (km >= 1) CountUp(km, fg) { "%.1f".format(it) } else CountUp(w.meters, fg) { "%.0f".format(it) }
                Text(if (km >= 1) " km" else " m", style = numeral(32.sp, fg))
            }
            Spacer(Modifier.height(10.dp))
            Line(
                when {
                    towers < 1 -> Stats.compare(w.meters)
                    n == 1 -> "That's one Burj Khalifa, ground to tip."
                    else -> "That's $n Burj Khalifas, stacked end to end."
                }, fg, 21.sp,
            )
            Spacer(Modifier.height(20.dp))
            if (towers >= 1) Towers(minOf(n, 24), fg)
        }
    }

    val byApp = Stats.weekByApp()
    if (byApp.isNotEmpty()) out += Slide(Story.Plum, Story.Ivory) { fg ->
        val total = byApp.values.sum().coerceAtLeast(1)
        val top = byApp.maxBy { it.value }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("Your top feed", Story.Gold)
            Text("${Store.APPS[top.key] ?: top.key}", style = TextStyle(fontFamily = Bodoni, fontSize = 44.sp, color = fg, lineHeight = 46.sp))
            Line("took ${top.value * 100 / total}% of your reels.", fg.copy(alpha = 0.8f), 21.sp)
            Spacer(Modifier.height(28.dp))
            byApp.entries.sortedByDescending { it.value }.take(4).forEach { (pkg, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Store.APPS[pkg] ?: pkg, Modifier.width(110.dp), style = TextStyle(fontFamily = Manrope, fontSize = 14.sp, color = fg))
                    Box(Modifier.weight(1f).height(10.dp).clip(Pill).background(fg.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / byApp.values.max()).height(10.dp).clip(Pill).background(Story.Gold))
                    }
                    Text("  $n", style = numeral(18.sp, fg))
                }
            }
        }
    }

    if (peak != null) out += Slide(Story.Night, Story.Ivory) { fg ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("Your hour was", Story.Gold)
            Big(Stats.hourLabel(peak), fg, 84.sp)
            Spacer(Modifier.height(20.dp))
            HourRing(peak, fg)
            Spacer(Modifier.height(20.dp))
            Line(if (peak >= 22 || peak < 4) "Late nights are when the feed wins." else "That's when the feed found you most.", fg.copy(alpha = 0.8f), 20.sp)
        }
    }

    if (w.worstDayReels > 0) out += Slide(Story.Garnet, Story.Ivory) { fg ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label("Your heaviest day", fg.copy(alpha = 0.75f))
            Text(w.worstDay, style = TextStyle(fontFamily = Bodoni, fontSize = 48.sp, color = fg))
            CountUp(w.worstDayReels.toDouble(), fg, 88.sp) { it.roundToInt().toString() }
            Line("reels in one day.", fg, 24.sp)
        }
    }

    val better = change != null && change <= 0
    val bg = if (change == null || better) Story.Jade else Story.Saffron
    val ink = if (change == null || better) Story.JadeInk else Story.OnGold
    out += Slide(bg, ink) { fg ->
        val (title, sub) = persona(w, change, peak)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            Label(
                when {
                    change == null -> "Your first counted week"
                    change < 0 -> "Down ${-change}% from last week"
                    change == 0 -> "Level with last week"
                    else -> "Up $change% from last week"
                }, fg,
            )
            Spacer(Modifier.height(8.dp))
            Label("Your title this week", fg.copy(alpha = 0.7f))
            Text(title, style = TextStyle(fontFamily = Bodoni, fontSize = 50.sp, color = fg, lineHeight = 52.sp))
            Spacer(Modifier.height(12.dp))
            Line(sub, fg, 20.sp)
            Spacer(Modifier.height(24.dp))
            Label("${w.daysUnderLimit} of 7 days under your line · streak ${w.streak}", fg)
        }
    }
    return out
}

private fun persona(w: Stats.Week, change: Int?, peak: Int?): Pair<String, String> = when {
    w.reels == 0 -> "The Untouchable" to "Seven days and the feed never got you."
    change != null && change <= -15 -> "The Comeback" to "You took back ${-change}% of your scrolling."
    w.daysUnderLimit >= 6 -> "The Steady Hand" to "Your line held nearly every day."
    peak != null && (peak >= 23 || peak < 3) -> "The Night Monarch" to "You rule the feed after dark. Maybe rule your sleep next."
    w.reelsEarned > 0 -> "The Scholar" to "You earned ${w.reelsEarned} reels the clever way."
    else -> "The Honest Scroller" to "You looked at the number. That's the first step."
}

/** One small tower per Burj Khalifa, so the distance is something you can count. */
@Composable
private fun Towers(n: Int, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val gap = 4.dp.toPx()
        val tw = minOf((size.width - gap * (n - 1)) / n, 36.dp.toPx())
        val start = (size.width - (tw * n + gap * (n - 1))) / 2
        for (i in 0 until n) {
            val x = start + i * (tw + gap)
            val hh = size.height * (0.86f + (i % 3) * 0.05f)
            val top = size.height - hh
            val p = Path().apply {
                moveTo(x + tw * 0.46f, top); lineTo(x + tw * 0.54f, top)
                lineTo(x + tw * 0.6f, top + hh * 0.2f); lineTo(x + tw * 0.82f, size.height)
                lineTo(x + tw * 0.18f, size.height); lineTo(x + tw * 0.4f, top + hh * 0.2f); close()
            }
            drawPath(p, color)
        }
    }
}

/** A 24-hour ring with the peak hour lit. */
@Composable
private fun HourRing(peak: Int, color: Color) {
    Canvas(Modifier.size(150.dp)) {
        val r = size.minDimension / 2 - 10.dp.toPx()
        for (hh in 0 until 24) {
            val a = Math.toRadians(hh * 15.0 - 90)
            val on = hh == peak
            val c = Offset((center.x + r * cos(a)).toFloat(), (center.y + r * sin(a)).toFloat())
            drawCircle(if (on) Story.Gold else color.copy(alpha = 0.25f), if (on) 9.dp.toPx() else 3.5.dp.toPx(), c)
        }
        drawCircle(color.copy(alpha = 0.12f), r - 18.dp.toPx(), center, style = Stroke(1.dp.toPx()))
    }
}
