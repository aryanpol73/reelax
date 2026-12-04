package com.reelax.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PAGES = 6

/** Welcome, privacy promise, the one permission, and the first line. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    val h = rememberHaptics()
    fun go(i: Int) = scope.launch { pager.animateScrollToPage(i, animationSpec = tween(420, easing = Motion.Standard)) }

    BackHandler(enabled = pager.currentPage > 0) { go(pager.currentPage - 1) }

    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // Progress: one segment per page.
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PAGES) { i ->
                    val c by animateColorAsState(if (i <= pager.currentPage) C.Gold else C.High, tween(300), label = "seg")
                    Box(Modifier.weight(1f).height(3.dp).clip(Pill).background(c))
                }
            }
            HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = pager.currentPage < 4) { page ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        when (page) {
                            0 -> Intro(
                                "You've watched more than you think.",
                                "Reelax counts every reel and short you swipe past, quietly, so you can see the real number.",
                            ) { CountingDial(pager.currentPage == 0) }
                            1 -> Intro(
                                "Draw a line, not a wall.",
                                "Past your daily line, each reel waits a little longer: 1 second, then 2, 4, 8. You stay in charge, and stopping gets easier.",
                            ) { Pauses(pager.currentPage == 1) }
                            2 -> Intro(
                                "Earn more the clever way.",
                                "Want more reels today? Solve a LeetCode problem, push to GitHub or finish a focus session, and Reelax unlocks a few more.",
                            ) { CodeSeal() }
                            3 -> Intro(
                                "It all stays on this phone.",
                                "No account. No server. Reelax keeps counts, not content. It never sees what you watch, only that a reel went by.",
                            ) { PrivacyList() }
                            4 -> PermissionStep()
                            else -> LineStep()
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ctx = LocalContext.current
                when (pager.currentPage) {
                    4 -> {
                        val granted = rememberServiceState()
                        GoldButton(if (granted) "Continue" else "Open Accessibility settings", Modifier.fillMaxWidth()) {
                            if (granted) go(5) else { PermissionMemory.attempts++; ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                        if (!granted) TextLink("Look around first", Modifier.fillMaxWidth()) { go(5) }
                    }
                    5 -> GoldButton("Begin", Modifier.fillMaxWidth()) { h.confirm(); onDone() }
                    else -> {
                        GoldButton("Continue", Modifier.fillMaxWidth()) { go(pager.currentPage + 1) }
                        if (pager.currentPage == 0) TextLink("Skip to setup", Modifier.fillMaxWidth()) { go(4) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Intro(title: String, body: String, picture: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) { picture() }
    Display(title, 34.sp)
    Body(body, C.Muted, 16.sp)
}

/** A dial that fills and counts, to show what Reelax does. */
@Composable
private fun CountingDial(active: Boolean) {
    var n by remember { mutableIntStateOf(0) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        if (reduce) { n = 34; return@LaunchedEffect }
        n = 0
        while (n < 34) { delay(if (n < 20) 45 else 90); n++ }
    }
    Box(contentAlignment = Alignment.Center) {
        Guilloche(Modifier.size(300.dp), centerY = 0.5f)
        Dial(n / 40f, statusColor(n, 40), 220.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$n", style = numeral(72.sp))
                Body("reels today", C.Muted, 13.sp)
            }
        }
    }
}

/** The growing pauses, appearing one by one. */
@Composable
private fun Pauses(active: Boolean) {
    val list = listOf(1, 2, 4, 8, 16)
    var shown by remember { mutableIntStateOf(0) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        if (reduce) { shown = list.size; return@LaunchedEffect }
        shown = 0
        repeat(list.size) { delay(260); shown++ }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEachIndexed { i, s ->
            val a by animateFloatAsState(if (i < shown) 1f else 0f, tween(360, easing = Motion.Enter), label = "p$i")
            val c = lerpMood(i / (list.size - 1f))
            Row(
                Modifier.width(200.dp).graphicsLayer { alpha = a; translationX = (1 - a) * 24.dp.toPx() }
                    .clip(Pill).border(1.dp, c.copy(alpha = 0.5f), Pill).background(c.copy(alpha = 0.1f))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Reel ${41 + i}", style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, color = C.Muted))
                Spacer(Modifier.weight(1f))
                Text("${s}s", style = numeral(22.sp, c, FontWeight.Medium))
            }
        }
    }
}

private fun lerpMood(t: Float): Color = when {
    t < 0.5f -> androidx.compose.ui.graphics.lerp(C.Gold, C.Amber, t * 2)
    else -> androidx.compose.ui.graphics.lerp(C.Amber, C.Ruby, (t - 0.5f) * 2)
}

@Composable
private fun CodeSeal() {
    val gold = C.Gold; val on = C.OnGold
    Box(contentAlignment = Alignment.Center) {
        Guilloche(Modifier.size(280.dp), centerY = 0.5f)
        Canvas(Modifier.size(150.dp)) {
            val s = size.minDimension
            val path = Path()
            val n = 20
            for (i in 0..n * 2) {
                val a = i * Math.PI / n
                val r = if (i % 2 == 0) s * 0.5f else s * 0.46f
                val x = (center.x + r * kotlin.math.cos(a)).toFloat(); val y = (center.y + r * kotlin.math.sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, gold)
            val st = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            drawPath(Path().apply { moveTo(s * 0.38f, s * 0.34f); lineTo(s * 0.24f, s * 0.5f); lineTo(s * 0.38f, s * 0.66f) }, on, style = st)
            drawPath(Path().apply { moveTo(s * 0.62f, s * 0.34f); lineTo(s * 0.76f, s * 0.5f); lineTo(s * 0.62f, s * 0.66f) }, on, style = st)
            drawLine(on, Offset(s * 0.55f, s * 0.3f), Offset(s * 0.45f, s * 0.7f), st.width, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun PrivacyList() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Lock(84)
        listOf(
            "Stored" to "Which app, how many reels, time spent, per day and hour.",
            "Never stored" to "What the reels were, who posted them, anything you type.",
            "Sent anywhere" to "Only your LeetCode or GitHub username, when you tap Verify.",
        ).forEach { (k, v) ->
            Row {
                Text(k, Modifier.width(110.dp), style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.Gold))
                Body(v, C.Ivory, 13.sp)
            }
        }
    }
}

@Composable
private fun Lock(sizeDp: Int) {
    val gold = C.Gold; val on = C.OnGold
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(sizeDp.dp)) {
            val s = size.minDimension
            drawArc(gold, 180f, 180f, false, Offset(s * 0.28f, s * 0.12f), Size(s * 0.44f, s * 0.44f), style = Stroke(s * 0.06f))
            drawLine(gold, Offset(s * 0.28f, s * 0.34f), Offset(s * 0.28f, s * 0.46f), s * 0.06f)
            drawLine(gold, Offset(s * 0.72f, s * 0.34f), Offset(s * 0.72f, s * 0.46f), s * 0.06f)
            drawRoundRect(gold, Offset(s * 0.16f, s * 0.44f), Size(s * 0.68f, s * 0.48f), CornerRadius(s * 0.12f))
            drawCircle(on, s * 0.06f, Offset(s / 2, s * 0.63f))
            drawLine(on, Offset(s / 2, s * 0.66f), Offset(s / 2, s * 0.78f), s * 0.05f, cap = StrokeCap.Round)
        }
    }
}

// ================================================================== permission

/** Remembers how many times the user went to Settings, to spot the greyed-out switch. */
object PermissionMemory { var attempts = 0 }

@Composable
fun rememberServiceState(): Boolean {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(serviceEnabled(ctx)) }
    LaunchedEffect(Unit) { while (true) { on = serviceEnabled(ctx); delay(700) } }
    return on
}

private fun ignoringBattery(ctx: Context): Boolean =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

@Composable
private fun PermissionStep() {
    val ctx = LocalContext.current
    val granted = rememberServiceState()
    val h = rememberHaptics()
    LaunchedEffect(granted) { if (granted) h.confirm() }
    var battery by remember { mutableStateOf(ignoringBattery(ctx)) }
    LaunchedEffect(Unit) { while (true) { battery = ignoringBattery(ctx); delay(1000) } }

    Spacer(Modifier.height(8.dp))
    Display("One key, and what it opens.", 32.sp)
    Body("Reelax needs Android's Accessibility access to notice reels. It's a powerful permission, so here is exactly what it does.", C.Muted, 15.sp)

    PermCard(
        number = 1, done = granted, active = !granted,
        title = "Accessibility",
        status = if (granted) "Granted" else "Needed",
        does = "Notices when a reels screen scrolls, counts it, and shows the pause screen over the app.",
        never = "Read your messages, see what's in a video, type for you, or open apps on its own.",
    ) {
        if (!granted) {
            Body("In Settings, open Installed apps (or Downloaded apps), tap Reelax, and switch it on.", C.Ivory, 14.sp)
            AnimatedVisibility(PermissionMemory.attempts > 0, enter = fadeIn() + expandVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
                    Strong("Switch greyed out?", 15.sp, C.Amber)
                    Body("Android 13 and later restrict this for apps installed outside the Play Store. Open App info, tap ⋮ in the top corner, choose Allow restricted settings, then come back and try again.", C.Muted, 14.sp)
                    GhostButton("Open App info", Modifier.fillMaxWidth()) {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                    }
                }
            }
        }
    }

    PermCard(
        number = 2, done = battery, active = granted && !battery,
        title = "Keep counting in the background",
        status = if (battery) "Done" else "Recommended",
        does = "Stops Android from putting Reelax to sleep, so counts don't go missing.",
        never = "Use extra battery while you're not in a reels app.",
    ) {
        if (!battery) GhostButton("Open battery settings", Modifier.fillMaxWidth()) {
            ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
private fun PermCard(
    number: Int, done: Boolean, active: Boolean, title: String, status: String,
    does: String, never: String, extra: @Composable () -> Unit,
) {
    val edge by animateColorAsState(if (active) C.Gold else C.Line, tween(300), label = "edge")
    RCard(Modifier.border(1.dp, edge, CardShape)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepSeal(number, done)
            Spacer(Modifier.width(12.dp))
            Strong(title, 16.sp, modifier = Modifier.weight(1f))
            Text(status, style = TextStyle(fontFamily = Manrope, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (done) C.Jade else if (active) C.Gold else C.Faint))
        }
        Row { Text("Lets Reelax", Modifier.width(96.dp), style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, color = C.Faint)); Body(does, C.Ivory, 13.sp) }
        Row { Text("Never", Modifier.width(96.dp), style = TextStyle(fontFamily = Manrope, fontSize = 13.sp, color = C.Faint)); Body(never, C.Ivory, 13.sp) }
        extra()
    }
}

/** A numbered seal that flips to a jade check when the step is done. */
@Composable
private fun StepSeal(n: Int, done: Boolean) {
    val reduce = LocalReduceMotion.current
    val s = remember { Animatable(1f) }
    LaunchedEffect(done) { if (done && !reduce) { s.snapTo(0.6f); s.animateTo(1f, Motion.jewel()) } }
    Box(
        Modifier.size(32.dp).graphicsLayer { scaleX = s.value; scaleY = s.value }.clip(CircleShape)
            .then(if (done) Modifier.background(C.Jade) else Modifier.border(1.5.dp, C.Gold, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            // Drawn rather than typed: neither font has a ✓, so it would fall back to the system font.
            val ink = C.Ink
            Canvas(Modifier.size(14.dp)) {
                val s = size.minDimension
                drawPath(Path().apply { moveTo(s * 0.14f, s * 0.54f); lineTo(s * 0.4f, s * 0.78f); lineTo(s * 0.88f, s * 0.24f) }, ink,
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        } else Text("$n", style = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = C.Gold))
    }
}

// ================================================================== first line

@Composable
private fun LineStep() {
    var limit by remember { mutableIntStateOf(Store.limit()) }
    val h = rememberHaptics()
    Spacer(Modifier.height(8.dp))
    Display("Set your line.", 34.sp)
    Body("How many reels a day feels right? You can change it any time. Lowering it works at once; raising it waits until tomorrow.", C.Muted, 15.sp)
    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
        Dial(limit / 1000f, C.Gold, 220.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RollingText("$limit", numeral(72.sp))
                Body("reels a day", C.Muted, 13.sp)
            }
        }
    }
    RoyalSlider(limit.toFloat(), {
        val v = (it / 5).roundToInt() * 5
        if (v != limit) { h.tick(); limit = v }
    }, valueRange = 0f..1000f, onValueChangeFinished = { Store.setLimitNow(limit) })
    Body(
        when {
            limit <= 20 -> "Ambitious. The pause will come early."
            limit <= 50 -> "A good, honest line."
            else -> "Generous. You can always lower it."
        }, C.Gold, 14.sp,
    )
}
