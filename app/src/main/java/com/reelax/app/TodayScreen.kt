package com.reelax.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun TodayScreen(tick: Int, onEarn: () -> Unit) {
    tick // recompose every second with fresh numbers
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val used = Store.reels()
    val allowance = Store.allowance()
    val mood = animatedMood(used, allowance)
    val meters = Stats.meters(ctx, used)
    val streak = Store.streak()
    val running = serviceEnabled(ctx)

    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    Reveal(0) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Display(greeting, 26.sp)
                Body(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), C.Muted, 13.sp)
            }
            Chip(if (streak > 0) "$streak ${if (streak == 1) "day" else "days"}" else "Seals", selected = streak > 0, jewel = true) { nav(Sub.Seals) }
            Spacer(Modifier.width(8.dp))
            RoundButton("Settings", { nav(Sub.Settings) }) { NavGlyph(NavIcon.Settings, C.Ivory, 20.dp) }
        }
    }

    if (!running) Reveal(1) { ServiceBanner() }

    Reveal(2) { HeroDial(used, allowance, mood, dim = !running) }

    Reveal(3) {
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RCard(Modifier.weight(1f).fillMaxHeight(), padding = 16.dp, shape = TileShape) {
                RollingText(Stats.formatTime(Store.seconds()), numeral(24.sp, weight = FontWeight.Medium))
                Body("watching today", C.Muted, 12.sp)
            }
            var which by remember { mutableIntStateOf(0) }
            val (value, unit) = Stats.odometer(meters)
            RCard(Modifier.weight(1f).fillMaxHeight().pressable(onClickLabel = "Change comparison") { which++ }, padding = 16.dp, shape = TileShape) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Odometer(value, 20.sp)
                    Text(" $unit", style = numeral(15.sp, C.Muted))
                }
                Body(Stats.compareShort(meters, which), C.Muted, 12.sp)
            }
        }
    }

    Reveal(4) {
        RCard {
            Eyebrow("Today by app")
            AppBreakdown(Store.reelsByApp(), allowance, mood)
        }
    }

    Reveal(5) {
        RCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("This week")
                Spacer(Modifier.weight(1f))
                Body("tap a day", C.Faint, 12.sp)
            }
            val days = Stats.history()
            var picked by remember { mutableIntStateOf(days.size - 1) }
            WeekBars(days, Store.limit(), picked) { picked = it }
            val (date, n) = days[picked]
            Row {
                Body(if (picked == days.size - 1) "Today" else date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()), C.Ivory, 14.sp)
                Spacer(Modifier.weight(1f))
                Text("$n reels", style = numeral(18.sp, C.Gold, FontWeight.Medium))
            }
        }
    }

    Reveal(6) {
        RCard(Modifier.pressable(onClickLabel = "Open Wrapped") { nav(Sub.Story) }, tint = C.Plum.copy(alpha = if (C.p.dark) 0.20f else 0.10f)) {
            Eyebrow("Brain-rot Wrapped", C.Ivory)
            Display("Your week, wrapped.", 24.sp)
            // The story leaves out slides it has no data for, so say how many there really are.
            val slides = remember(tick / 30) { storySlideCount(ctx) }
            val word = listOf("Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight").getOrElse(slides) { "$slides" }
            Body("$word slides on how your last seven days went. Tap to play.", C.Muted, 14.sp)
        }
    }

    Reveal(7) {
        RCard {
            Eyebrow(if (Store.bonus() > 0) "Earned today: +${Store.bonus()} reels" else "Want more reels?")
            Display("Earn them, the clever way.", 22.sp)
            Body("Solve a LeetCode problem, push to GitHub, or finish a focus session.", C.Muted, 14.sp)
            GoldButton("See ways to earn", onClick = onEarn)
        }
    }
}

/** The arch with the dial, today's count and the status line, all tinted by the mood. */
@Composable
private fun HeroDial(used: Int, allowance: Int, mood: Color, dim: Boolean) {
    var back by remember { mutableStateOf(false) }
    val reduce = LocalReduceMotion.current
    val flip by animateFloatAsState(if (back) 180f else 0f, if (reduce) tween(0) else tween(420, easing = Motion.Standard), label = "flip")
    val status = when {
        Store.inBedtime() -> "Bedtime. Reels rest until ${Store.bedTo()}:00."
        used == 0 -> "Nothing counted yet. We'll keep a quiet count."
        used > allowance -> "${used - allowance} past your line. The pause is on."
        used >= allowance * 0.8 -> "${allowance - used} left. Enjoy them."
        else -> "${allowance - used} left before the pause"
    }
    ArchCard(Modifier.height(340.dp).graphicsLayer { alpha = if (dim) 0.5f else 1f }, accent = if (used >= allowance * 0.8) mood.copy(alpha = 0.4f) else C.Line) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 24.dp)) {
            Box(
                Modifier.graphicsLayer { rotationY = flip; cameraDistance = 16 * density }
                    .pressable(onClickLabel = "Flip the dial") { back = !back }
                    .semantics { contentDescription = "$used of $allowance reels today" },
            ) {
                Dial(used.toFloat() / allowance.coerceAtLeast(1), mood, 232.dp) {
                    if (flip <= 90f) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            RollingNumber(used, numeral(if (used >= 1000) 56.sp else 76.sp))
                            Body("of $allowance reels", C.Muted, 13.sp)
                        }
                    } else {
                        Column(Modifier.graphicsLayer { rotationY = 180f }, horizontalAlignment = Alignment.CenterHorizontally) {
                            val per = if (used > 0) Store.seconds() / used else 0
                            Text("${per}s", style = numeral(52.sp))
                            Body("average per reel", C.Muted, 13.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(status, style = TextStyle(fontFamily = Manrope, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = mood, textAlign = TextAlign.Center))
            if (Store.bonus() > 0) Body("Includes +${Store.bonus()} earned today", C.Faint, 12.sp, center = true)
        }
    }
}

/** Shown when Android has stopped the counter, or it was never turned on. */
@Composable
fun ServiceBanner() {
    val ctx = LocalContext.current
    RCard(tint = C.Amber.copy(alpha = 0.12f)) {
        Eyebrow("Counting is paused", C.Amber)
        Body("The Reelax counter isn't running. Android may have stopped it, or it hasn't been switched on yet.", C.Ivory, 14.sp)
        Body("Switch greyed out? Open App info, tap ⋮, choose Allow restricted settings, then try again.", C.Muted, 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton("Resume") { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            GhostButton("App info") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            }
        }
    }
}

/** Reels per app, biggest first. Rows open the app's detail screen. */
@Composable
fun AppBreakdown(byApp: Map<String, Int>, allowance: Int, mood: Color, tappable: Boolean = true) {
    val nav = LocalNav.current
    val total = byApp.values.sum()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (byApp.isEmpty()) Body("No reels counted yet.", C.Faint, 14.sp)
        byApp.entries.sortedByDescending { it.value }.forEach { (pkg, n) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .then(if (tappable) Modifier.pressable(onClickLabel = "Open ${Store.APPS[pkg]}") { nav(Sub.AppDetail(pkg)) } else Modifier)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(pkg, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Strong(Store.APPS[pkg] ?: pkg, 15.sp)
                    ShareBar(n.toFloat() / maxOf(total, allowance, 1), mood)
                }
                Spacer(Modifier.width(14.dp))
                RollingText("$n", numeral(22.sp, weight = FontWeight.Medium))
            }
        }
        if (byApp.size > 1) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Strong("Total", 15.sp, C.Muted)
                Spacer(Modifier.weight(1f))
                RollingText("$total", numeral(24.sp, C.Gold, FontWeight.Medium))
            }
        }
    }
}

/** The app's real launcher icon, in a soft tile. Falls back to its initials. */
@Composable
fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    val bmp: ImageBitmap? = remember(pkg) {
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(128, 128).asImageBitmap() }.getOrNull()
    }
    val shape = RoundedCornerShape(size * 0.3f)
    Box(Modifier.size(size).clip(shape).background(C.High).border(1.dp, C.Line, shape), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.size(size))
        else Text((Store.APPS[pkg] ?: pkg).take(2), style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = C.Gold))
    }
}
