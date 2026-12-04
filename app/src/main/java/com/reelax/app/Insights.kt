package com.reelax.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val WEEKDAYS = DayOfWeek.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }

// ================================================================== Insights tab

@Composable
fun InsightsScreen(tick: Int) {
    tick
    val heat = remember(tick / 30) { Stats.heatmap(28) }
    val hasHours = heat.any { row -> row.any { it > 0 } }
    val thisWeek = Stats.weekReels(0)
    val lastWeek = Stats.weekReels(1)
    val peak = Stats.peakHour(28)

    // The title states the finding.
    val title = when {
        lastWeek > 0 && thisWeek < lastWeek -> "Down ${(lastWeek - thisWeek) * 100 / lastWeek}% from last week."
        lastWeek > 0 && thisWeek > lastWeek -> "Up ${(thisWeek - lastWeek) * 100 / lastWeek}% on last week."
        peak != null -> "Your scrolling clusters around ${Stats.hourLabel(peak)}."
        else -> "Patterns take a few days."
    }

    Reveal(0) {
        Column {
            Eyebrow("Insights")
            Display(title, 30.sp)
        }
    }

    Reveal(1) {
        RCard {
            Eyebrow("Peak hours, last 4 weeks")
            if (!hasHours) {
                Body("Peak hours fill in as Reelax counts. Check back in a few days.", C.Muted, 14.sp)
            }
            Heatmap(heat)
        }
    }

    Reveal(2) {
        RCard {
            Eyebrow("Week over week")
            val now = Stats.weekByApp(0)
            val before = Stats.weekByApp(1)
            val apps = (now.keys + before.keys).sortedByDescending { (now[it] ?: 0) - (before[it] ?: 0) }
            if (apps.isEmpty()) Body("No reels in the last two weeks.", C.Muted, 14.sp)
            val max = (now.values + before.values).maxOrNull()?.coerceAtLeast(1) ?: 1
            apps.forEach { pkg -> Dumbbell(Store.APPS[pkg] ?: pkg, before[pkg] ?: 0, now[pkg] ?: 0, max) }
            if (apps.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Legend(false, "last week"); Legend(true, "this week")
            }
        }
    }

    Reveal(3) {
        RCard {
            Eyebrow("Eight weeks")
            Trend()
        }
    }

    Reveal(4) {
        val ctx = LocalContext.current
        val w = Stats.week(ctx)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pattern(if (w.reels > 0) "${w.seconds / w.reels}s" else "–", "average per reel", Modifier.weight(1f))
            Pattern("${w.daysUnderLimit}/7", "days under your line", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Pattern(value: String, label: String, modifier: Modifier) {
    RCard(modifier, padding = 16.dp, shape = TileShape) {
        Text(value, style = numeral(26.sp, weight = FontWeight.Medium))
        Body(label, C.Muted, 12.sp)
    }
}

/** 7 rows × 24 hours in five gold steps. Tap a cell for its number. */
@Composable
private fun Heatmap(heat: Array<IntArray>) {
    val reduce = LocalReduceMotion.current
    val reveal = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(700, easing = Motion.Enter)) }
    val max = heat.maxOf { r -> r.max() }.coerceAtLeast(1)
    var picked by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val h = rememberHaptics()
    val gold = C.Gold; val empty = C.High; val ink = C.Ivory
    Row {
        Column(Modifier.padding(end = 6.dp)) {
            WEEKDAYS.forEach { Text(it.take(2), Modifier.height(18.dp).wrapContentHeight(Alignment.CenterVertically), style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontSize = 11.sp, color = C.Faint)) }
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(18.dp * 7).pointerInput(Unit) {
                detectTapGestures { o ->
                    val col = (o.x / (size.width / 24f)).toInt().coerceIn(0, 23)
                    val row = (o.y / (size.height / 7f)).toInt().coerceIn(0, 6)
                    h.tick(); picked = row to col
                }
            }) {
                val cw = size.width / 24f; val ch = size.height / 7f
                val gap = 2.dp.toPx()
                for (r in 0 until 7) for (c in 0 until 24) {
                    if (c / 24f > reveal.value) continue
                    val v = heat[r][c]
                    val step = if (v == 0) 0 else 1 + (v * 4 / (max + 1)).coerceAtMost(3)
                    val color = if (step == 0) empty else gold.copy(alpha = listOf(0f, 0.2f, 0.4f, 0.65f, 0.95f)[step])
                    drawRoundRect(color, Offset(c * cw + gap / 2, r * ch + gap / 2), Size(cw - gap, ch - gap), CornerRadius(3.dp.toPx()))
                    if (picked == r to c) drawRoundRect(ink, Offset(c * cw + gap / 2, r * ch + gap / 2), Size(cw - gap, ch - gap), CornerRadius(3.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("12a", "6a", "12p", "6p", "11p").forEachIndexed { i, s ->
                    Text(s, style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontSize = 11.sp, color = C.Faint))
                    if (i < 4) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    picked?.let { (r, c) ->
        Body("${WEEKDAYS[r]} ${Stats.hourLabel(c)} · ${heat[r][c]} reels over four weeks", C.Ivory, 13.sp)
    }
}

@Composable
private fun Dumbbell(name: String, before: Int, now: Int, max: Int) {
    val better = now <= before
    val accent = if (better) C.Jade else C.Amber
    val faint = C.Faint; val line = C.High
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(96.dp), style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontSize = 13.sp, color = C.Ivory), maxLines = 1)
        Canvas(Modifier.weight(1f).height(20.dp)) {
            val pad = 8.dp.toPx()
            val x0 = pad + (size.width - 2 * pad) * before / max
            val x1 = pad + (size.width - 2 * pad) * now / max
            val y = size.height / 2
            drawLine(line, Offset(minOf(x0, x1), y), Offset(maxOf(x0, x1), y), 2.dp.toPx())
            drawCircle(faint, 6.dp.toPx(), Offset(x0, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            drawCircle(accent, 6.dp.toPx(), Offset(x1, y))
        }
        val pct = if (before > 0) (now - before) * 100 / before else null
        Text(
            pct?.let { if (it <= 0) "−${-it}%" else "+$it%" } ?: "new",
            Modifier.width(52.dp),
            style = numeral(15.sp, accent, FontWeight.Medium).copy(textAlign = androidx.compose.ui.text.style.TextAlign.End),
        )
    }
}

@Composable
private fun Legend(filled: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).then(if (filled) Modifier.background(C.Gold) else Modifier.border(1.5.dp, C.Faint, CircleShape)))
        Spacer(Modifier.width(6.dp))
        Body(label, C.Muted, 12.sp)
    }
}

/** Weekly totals for eight weeks with the weekly line as a dashed rule. */
@Composable
private fun Trend() {
    val weeks = remember { (7 downTo 0).map { Stats.weekReels(it) } }
    val line = Store.limit() * 7
    val max = maxOf(weeks.max(), line, 1)
    val reduce = LocalReduceMotion.current
    val grow = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(700, easing = Motion.Enter)) }
    val gold = C.Gold; val track = C.High; val ink = C.Ivory; val ruby = C.Ruby
    Canvas(Modifier.fillMaxWidth().height(110.dp)) {
        val slot = size.width / weeks.size
        val bw = minOf(slot * 0.5f, 24.dp.toPx())
        weeks.forEachIndexed { i, v ->
            val x = i * slot + (slot - bw) / 2
            val bh = size.height * v / max * grow.value
            drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 2))
            val c = if (i == weeks.lastIndex) gold else if (v > line) ruby.copy(alpha = 0.55f) else gold.copy(alpha = 0.35f)
            if (bh > 0) drawRoundRect(c, Offset(x, size.height - bh), Size(bw, bh), CornerRadius(bw / 2))
        }
        val ly = size.height * (1 - line.toFloat() / max)
        drawLine(ink.copy(alpha = 0.35f), Offset(0f, ly), Offset(size.width, ly), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
    }
    Row(Modifier.fillMaxWidth()) {
        Body("8 weeks ago", C.Faint, 12.sp); Spacer(Modifier.weight(1f)); Body("this week · ${weeks.last()}", C.Gold, 12.sp)
    }
}

// ================================================================== App detail

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppDetailScreen(pkg: String, tick: Int) {
    tick
    var range by remember { mutableIntStateOf(7) }
    val history = Stats.appHistory(pkg, range)
    val total = history.sumOf { it.second }
    val secs = history.sumOf { Store.seconds(it.first.toString(), pkg) }
    val limit = Store.limit()
    val busiest = history.maxByOrNull { it.second }

    Reveal(0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Display(Store.APPS[pkg] ?: pkg, 26.sp)
                Body(if (pkg in Store.trackedApps()) "Counted against your line of $limit a day" else "Not being watched right now", C.Muted, 13.sp)
            }
        }
    }
    Reveal(1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Today", range == 1) { range = 1 }
            Chip("7 days", range == 7) { range = 7 }
            Chip("30 days", range == 30) { range = 30 }
        }
    }
    Reveal(2) {
        Column {
            RollingText("$total", numeral(64.sp))
            Body("reels · ${Stats.formatTime(secs)}${if (range > 1) " · ${total / range} a day on average" else ""}", C.Muted, 14.sp)
        }
    }
    Reveal(3) {
        RCard {
            when (range) {
                1 -> {
                    val today = Store.reelsByApp()[pkg] ?: 0
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Dial(today.toFloat() / limit.coerceAtLeast(1), statusColor(today, limit), 180.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$today", style = numeral(48.sp))
                                Body("today", C.Muted, 12.sp)
                            }
                        }
                    }
                }
                7 -> {
                    var picked by remember { mutableIntStateOf(history.lastIndex) }
                    WeekBars(history, limit, picked.coerceAtMost(history.lastIndex)) { picked = it }
                }
                else -> MonthRings(history, limit)
            }
        }
    }
    if (total == 0) Reveal(4) {
        RCard(tint = C.Jade.copy(alpha = 0.12f)) {
            Eyebrow("Nicely done", C.Jade)
            Body("No ${Store.APPS[pkg]} reels in this period.", C.Ivory, 14.sp)
        }
    } else if (busiest != null && range > 1) Reveal(4) {
        RCard {
            Eyebrow("Busiest day")
            Row {
                Body(busiest.first.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) + ", " + busiest.first.dayOfMonth, C.Ivory, 15.sp)
                Spacer(Modifier.weight(1f))
                Text("${busiest.second}", style = numeral(20.sp, C.Gold, FontWeight.Medium))
            }
        }
    }
}

/** Thirty small rings, each filled to that day's share of the line. */
@Composable
private fun MonthRings(history: List<Pair<LocalDate, Int>>, limit: Int) {
    // Rows of seven. A short last row keeps the same cell width (empty cells fill the rest),
    // so its rings don't stretch to fill the row.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        history.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                week.forEach { (d, n) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                            MiniRing(n.toFloat() / limit.coerceAtLeast(1))
                        }
                        Text("${d.dayOfMonth}", style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontSize = 11.sp, color = C.Faint))
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MiniRing(p: Float) {
    val track = C.High; val gold = C.Gold; val ruby = C.Ruby
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val w = 3.dp.toPx()
        val tl = Offset(w * 1.5f, w * 1.5f); val s = Size(size.width - w * 3, size.height - w * 3)
        drawArc(track, 0f, 360f, false, tl, s, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
        if (p > 0) drawArc(if (p > 1f) ruby else gold, -90f, 360f * p.coerceAtMost(1f), false, tl, s,
            style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

// ================================================================== Seals

private data class SealDef(val name: String, val story: String, val progress: Float)

private fun seals(): List<SealDef> {
    val days = Store.allDays().filter { it < Store.today() }
    val limit = Store.limit()
    val under = days.filter { Store.reels(it) <= limit }
    val streak = Store.streak()
    val earnedAll = days.plus(Store.today()).flatMap { Store.earned(it) }
    val lateClean = days.count { d ->
        val h = Store.reelsByHour(d)
        (h.sum() > 0 || Store.reels(d) == 0) && h[23] + h[0] + h[1] + h[2] == 0
    }
    val halfDays = days.count { Store.reels(it) <= limit / 2 }
    val weekDown = Stats.weekReels(1) > 0 && Stats.weekReels(0) < Stats.weekReels(1)
    fun f(n: Int, of: Int) = (n.toFloat() / of).coerceAtMost(1f)
    return listOf(
        SealDef("First Restraint", "Finish a day under your line.", f(under.size, 1)),
        SealDef("Seven Quiet Days", "Stay under your line for a full week.", f(streak, 7)),
        SealDef("The Fortnight", "Fourteen days in a row under your line.", f(streak, 14)),
        SealDef("Under by Half", "A day at half your line or less, three times.", f(halfDays, 3)),
        SealDef("Night Owl Reformed", "Five days with no reels between 23:00 and 03:00.", f(lateClean, 5)),
        SealDef("Tax Paid", "Earn reels ten times.", f(earnedAll.size, 10)),
        SealDef("The Scholar", "Earn reels with LeetCode or GitHub.", f(earnedAll.count { it.title.startsWith("Solved") || it.title.startsWith("Pushed") }, 1)),
        SealDef("Deep Focus", "Finish five focus sessions.", f(earnedAll.count { it.title.startsWith("Focused") }, 5)),
        SealDef("The Comeback", "Watch fewer reels than the week before.", if (weekDown) 1f else 0f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SealsScreen() {
    val list = remember { seals() }
    var open by remember { mutableStateOf<SealDef?>(null) }
    val streak = Store.streak()
    val best = remember {
        var b = 0; var run = 0
        Store.allDays().filter { it < Store.today() }.forEach { if (Store.reels(it) <= Store.limit()) { run++; b = maxOf(b, run) } else run = 0 }
        b
    }
    Reveal(0) { Display("Seals", 34.sp) }
    Reveal(1) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                RollingNumber(streak, numeral(56.sp, C.Gold))
                Body(if (streak == 0) "Your first seal is one quiet day away." else "day streak · best $best", C.Muted, 13.sp)
            }
            Body("${list.count { it.progress >= 1f }} of ${list.size} seals", C.Muted, 13.sp)
        }
    }
    Reveal(2) {
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 3, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            list.forEach { s ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).pressable(onClickLabel = s.name) { open = s }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Seal(s.progress >= 1f, s.progress)
                    Spacer(Modifier.height(8.dp))
                    Text(s.name, style = androidx.compose.ui.text.TextStyle(fontFamily = Manrope, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = if (s.progress >= 1f) C.Ivory else C.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                }
            }
        }
    }
    open?.let { s ->
        Reveal(3) {
            RCard(tint = C.High) {
                Eyebrow(if (s.progress >= 1f) "Earned" else "${(s.progress * 100).toInt()}% there", if (s.progress >= 1f) C.Jade else C.Gold)
                Display(s.name, 24.sp)
                Body(s.story, C.Muted, 14.sp)
            }
        }
    }
}
