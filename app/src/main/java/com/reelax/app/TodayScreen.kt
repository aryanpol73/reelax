package com.reelax.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime

@Composable
fun TodayScreen(tick: Int, onEarn: () -> Unit) {
    tick // recompose every second with fresh numbers
    val ctx = LocalContext.current
    val used = Store.reels()
    val allowance = Store.allowance()
    val shown by animateIntAsState(used, tween(700), label = "count")
    val color = statusColor(used, allowance)
    val meters = Stats.meters(ctx, used)
    val streak = Store.streak()

    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }

    Reveal(0) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(greeting)
                Display("Reelax", 34.sp)
            }
            if (streak > 0) Chip("$streak-day streak", selected = true) {}
        }
    }

    if (!serviceEnabled(ctx)) Reveal(1) { SetupCard() }

    Reveal(2) {
        RCard(padding = 26.dp) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Ring(used.toFloat() / allowance.coerceAtLeast(1), color, 230.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Eyebrow("Reels today", C.Muted)
                        Display("$shown", 68.sp, color)
                        Body("of $allowance allowed", C.Faint, 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Body(
                when {
                    Store.inBedtime() -> "Bedtime: reels are resting until ${Store.bedTo()}:00."
                    used > allowance -> "${used - allowance} over. Reels are slowing down for you."
                    used == 0 -> "A clean slate. Nothing scrolled yet today."
                    else -> "${allowance - used} reels left today."
                },
                C.Ivory, 15.sp, center = true, modifier = Modifier.fillMaxWidth(),
            )
            if (Store.bonus() > 0) Body("Includes +${Store.bonus()} earned from goals", C.Gold, 12.sp, center = true, modifier = Modifier.fillMaxWidth())
        }
    }

    Reveal(3) {
        RCard {
            Eyebrow("Today by app")
            AppBreakdown(null, Store.reelsByApp())
        }
    }

    Reveal(4) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Time in reels", Stats.formatTime(Store.seconds()), Modifier.weight(1f))
            StatTile("Scrolled", Stats.formatDistance(meters), Modifier.weight(1f))
        }
    }
    Reveal(4) { Body(Stats.compare(meters), C.Faint, 13.sp, center = true, modifier = Modifier.fillMaxWidth()) }

    Reveal(5) {
        RCard {
            Eyebrow("This week · tap a day")
            val days = Stats.history()
            var picked by remember { mutableIntStateOf(days.size - 1) }
            WeekBars(days, Store.limit(), picked) { picked = it }
            val (date, _) = days[picked]
            Spacer(Modifier.height(4.dp))
            AppBreakdown(
                if (picked == days.size - 1) "Today" else date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()),
                Store.reelsByApp(date.toString()),
            )
        }
    }

    Reveal(7) {
        RCard(tint = C.Raised) {
            Eyebrow("Want more reels?")
            Strong("Earn them.", 20.sp)
            Body("Finish a LeetCode problem, push to GitHub, run a focus session, or hit your own goal.")
            GoldButton("See goals", onClick = onEarn)
        }
    }
}

/** Reels per app, biggest first, with a share bar each and the total underneath. */
@Composable
fun AppBreakdown(title: String?, byApp: Map<String, Int>) {
    val total = byApp.values.sum()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        title?.let { Strong(it, 15.sp, C.Muted) }
        if (byApp.isEmpty()) Body("No reels counted.", C.Faint, 13.sp)
        byApp.entries.sortedByDescending { it.value }.forEach { (pkg, n) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Strong(Store.APPS[pkg] ?: pkg, 15.sp)
                    Spacer(Modifier.weight(1f))
                    Strong("$n reels", 15.sp, C.Gold)
                }
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(C.Raised)) {
                    Box(Modifier.fillMaxWidth(n.toFloat() / total.coerceAtLeast(1)).height(4.dp).clip(RoundedCornerShape(50)).background(C.Gold.copy(alpha = 0.7f)))
                }
            }
        }
        if (byApp.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            Row(Modifier.fillMaxWidth()) {
                Strong("Total", 16.sp)
                Spacer(Modifier.weight(1f))
                Display("$total", 22.sp, C.Gold)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    RCard(modifier, padding = 18.dp) {
        Eyebrow(label, C.Muted)
        Display(value, 26.sp)
    }
}

@Composable
private fun SetupCard() {
    val ctx = LocalContext.current
    RCard(tint = C.Raised) {
        Eyebrow("One step left", C.Amber)
        Strong("Turn on the reel counter", 19.sp)
        Body("In Accessibility, open Installed apps → Reelax and switch it on. It only looks at short-video apps, and nothing leaves your phone.")
        Body("Switch greyed out? Open App info → ⋮ (top right) → Allow restricted settings, then try again.", C.Faint, 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton("Accessibility") { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            GhostButton("App info") {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            }
        }
    }
}

@Composable
fun WrappedScreen(tick: Int) {
    tick
    val ctx = LocalContext.current
    val w = Stats.week(ctx)

    Reveal(0) {
        Column {
            Eyebrow("Your last 7 days")
            Display("Wrapped", 34.sp)
        }
    }
    Reveal(1) {
        RCard(tint = C.Plum.copy(alpha = 0.22f), padding = 28.dp) {
            Eyebrow("Reels watched", C.Ivory)
            Display("${w.reels}", 76.sp, C.Gold)
            val diff = w.reels - w.lastWeekReels
            if (w.lastWeekReels > 0) {
                Body(if (diff <= 0) "${-diff} fewer than the week before. Royal behaviour." else "$diff more than the week before.", C.Ivory)
            }
            Body("${Stats.formatTime(w.seconds)} spent in reels", C.Muted)
        }
    }
    Reveal(2) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RCard(Modifier.weight(1f), padding = 18.dp) { Eyebrow("Distance", C.Muted); Display(Stats.formatDistance(w.meters), 24.sp) }
            RCard(Modifier.weight(1f), padding = 18.dp) { Eyebrow("Under limit", C.Muted); Display("${w.daysUnderLimit}/7", 24.sp) }
        }
    }
    Reveal(3) { Body(Stats.compare(w.meters), C.Faint, 13.sp, center = true, modifier = Modifier.fillMaxWidth()) }
    Reveal(4) {
        RCard {
            Line("Worst day", "${w.worstDay} · ${w.worstDayReels}")
            w.topApp?.let { Line("Top feed", it) }
            Line("Goals completed", "${w.goalsDone}")
            Line("Reels earned", "+${w.reelsEarned}")
            Line("Current streak", "${w.streak} days")
        }
    }
    Reveal(5) {
        RCard {
            Eyebrow("This week by app")
            AppBreakdown(null, Stats.weekByApp())
        }
    }
    Reveal(6) {
        GoldButton("Share my Wrapped", Modifier.fillMaxWidth()) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Stats.shareText(w))
            ctx.startActivity(Intent.createChooser(send, "Share your Wrapped"))
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Body(label, C.Muted, 15.sp)
        Spacer(Modifier.weight(1f).width(8.dp))
        Strong(value, 15.sp)
    }
}
