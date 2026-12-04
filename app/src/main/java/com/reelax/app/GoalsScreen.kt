package com.reelax.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(tick: Int) {
    tick
    val goals = Store.goals()
    var adding by remember { mutableStateOf<GoalType?>(null) }

    Reveal(0) {
        Column {
            Eyebrow("The reel tax")
            Display("Earn more reels", 34.sp)
        }
    }
    Reveal(1) {
        Body("Set goals that matter to you. Finishing one unlocks more reels for today. LeetCode, GitHub and focus sessions are checked automatically; your own goals run on the honour system.")
    }

    val earned = Store.earned()
    if (earned.isNotEmpty()) Reveal(2) {
        RCard(tint = C.Raised) {
            Eyebrow("Earned today", C.Jade)
            earned.forEach { e ->
                Row(Modifier.fillMaxWidth()) {
                    Body(e.title, C.Ivory)
                    Spacer(Modifier.weight(1f))
                    Strong("+${e.reels}", 14.sp, C.Gold)
                }
            }
        }
    }

    goals.forEachIndexed { i, g -> Reveal(3 + i) { GoalCard(g) } }

    if (goals.isEmpty() && adding == null) Reveal(3) { Templates(onNeedsUsername = { adding = it }) }

    Reveal(4 + goals.size) {
        val t = adding
        if (t != null) AddGoal(t, onDone = { adding = null })
        else GhostButton("+ Add a goal", Modifier.fillMaxWidth()) { adding = GoalType.LEETCODE }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Templates(onNeedsUsername: (GoalType) -> Unit) {
    RCard {
        Eyebrow("Quick start")
        Body("Tap one to add it. You can change usernames and rewards later.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Solve a LeetCode problem", false) { onNeedsUsername(GoalType.LEETCODE) }
            Chip("Push to GitHub", false) { onNeedsUsername(GoalType.GITHUB) }
            Chip("25-min focus", false) { Store.addGoal(GoalType.FOCUS, "Deep focus", "25", 15, 4) }
            Chip("Read 10 pages", false) { Store.addGoal(GoalType.CUSTOM, "Read 10 pages", "", 5, 1) }
            Chip("Workout", false) { Store.addGoal(GoalType.CUSTOM, "Workout", "", 10, 1) }
        }
    }
}

@Composable
private fun GoalCard(goal: Goal) {
    val auth = LocalAuth.current
    val done = Store.earnedToday(goal.id)
    val maxed = done >= goal.maxPerDay

    RCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(goal.type.label, if (goal.type.verified) C.Gold else C.Plum.copy(alpha = 0.9f))
            Spacer(Modifier.weight(1f))
            Text(
                "Remove",
                Modifier.pointerInput(goal.id) { detectTapGestures { auth("Remove this goal") { Store.removeGoal(goal.id) } } },
                style = TextStyle(color = C.Faint, fontSize = 12.sp),
            )
        }
        Strong(goal.title, 19.sp)
        Body(
            buildString {
                append("+${goal.reward} reels · $done/${goal.maxPerDay} today")
                if (goal.type == GoalType.LEETCODE || goal.type == GoalType.GITHUB) {
                    append(" · ").append(goal.param.ifBlank { "no username yet" })
                }
            },
            C.Muted, 13.sp,
        )
        if (maxed) {
            Body("Done for today. Nicely handled.", C.Jade)
        } else when (goal.type) {
            GoalType.LEETCODE, GoalType.GITHUB -> VerifyAction(goal)
            GoalType.FOCUS -> FocusAction(goal)
            GoalType.CUSTOM -> HoldToConfirm(goal)
        }
    }
}

/** The reel-tax moment: open the site, then check, with a proper success and a kind retry. */
@Composable
private fun VerifyAction(goal: Goal) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val h = rememberHaptics()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Verifier.Outcome?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(cooldown) { if (cooldown > 0) { kotlinx.coroutines.delay(1000); cooldown-- } }

    when (val r = result) {
        is Verifier.Outcome.Earned -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Seal(earned = true, progress = 1f, size = 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("+", style = numeral(30.sp, C.Gold))
                        RollingNumber(r.reels, numeral(40.sp, C.Gold))
                    }
                    Body("Reels earned. Fair and square.", C.Ivory, 14.sp)
                }
            }
            Body(r.details.joinToString(" · "), C.Muted, 13.sp)
            return
        }
        else -> {}
    }

    if (busy) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Orbit()
            Spacer(Modifier.width(12.dp))
            Body("Checking your ${goal.type.label}…", C.Ivory, 14.sp)
        }
        return
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GoldButton(if (cooldown > 0) "Check again in ${cooldown}s" else if (result == null) "I did it, check" else "Check again", enabled = cooldown == 0) {
            busy = true
            scope.launch {
                val out = withContext(Dispatchers.IO) { Verifier.verifyAndGrant(goal) }
                busy = false
                result = out
                if (out is Verifier.Outcome.Earned) h.confirm() else { h.reject(); cooldown = 30 }
            }
        }
        val site = if (goal.type == GoalType.LEETCODE) "https://leetcode.com/problemset/" else "https://github.com/" + goal.param
        GhostButton(if (goal.type == GoalType.LEETCODE) "Open LeetCode" else "Open GitHub") {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(site)))
        }
    }
    when (val r = result) {
        is Verifier.Outcome.Nothing -> Body(r.message + " Sites can take a minute to update.", C.Amber, 13.sp)
        is Verifier.Outcome.Failed -> Body(r.message, C.Amber, 13.sp)
        else -> {}
    }
}

/** A gold point circling: the checking state. */
@Composable
private fun Orbit() {
    val reduce = LocalReduceMotion.current
    val t = if (reduce) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "orbit").animateFloat(
        initialValue = 0f, targetValue = 360f, animationSpec = androidx.compose.animation.core.infiniteRepeatable<Float>(tween(1200, easing = LinearEasing)), label = "a",
    )
    val gold = C.Gold; val track = C.High
    androidx.compose.foundation.Canvas(Modifier.size(28.dp)) {
        val r = size.minDimension / 2 - 4.dp.toPx()
        drawCircle(track, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        val a = Math.toRadians((t?.value ?: 0f) - 90.0)
        drawCircle(gold, 4.dp.toPx(), androidx.compose.ui.geometry.Offset((center.x + r * kotlin.math.cos(a)).toFloat(), (center.y + r * kotlin.math.sin(a)).toFloat()))
    }
}

@Composable
private fun FocusAction(goal: Goal) {
    val minutes = goal.param.toIntOrNull() ?: 25
    val f = Store.focus()?.takeIf { it.goalId == goal.id }
    val now = System.currentTimeMillis()
    when {
        f == null -> {
            Body("Start the timer and stay out of reels apps until it ends. Opening one breaks the session.", C.Faint, 13.sp)
            GoldButton("Start $minutes-min focus") { Store.startFocus(goal.id, minutes) }
        }
        f.broken -> {
            Body("Focus broken: a reels app was opened. Try again?", C.Ruby)
            GhostButton("Reset") { Store.clearFocus() }
        }
        now >= f.endsAt -> {
            // Finished cleanly: pay out once, keyed to this session's end time.
            androidx.compose.runtime.LaunchedEffect(f.endsAt) {
                Store.grant(goal, "Focused for $minutes min", "focus:${goal.id}:${f.endsAt}")
                Store.clearFocus()
            }
            Body("Session complete. Reels earned.", C.Jade)
        }
        else -> {
            val left = (f.endsAt - now) / 1000
            Display("%d:%02d".format(left / 60, left % 60), 40.sp, C.Gold)
            Body("Stay strong. Reels apps break the session.", C.Muted, 13.sp)
            GhostButton("Give up", color = C.Faint) { Store.clearFocus() }
        }
    }
}

/** Honour-system goals: hold for three seconds to confirm, so it's a decision, not a tap. */
@Composable
private fun HoldToConfirm(goal: Goal) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, C.Gold.copy(alpha = 0.55f), shape)
            .pointerInput(goal.id) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        progress.animateTo(1f, tween(3000, easing = LinearEasing))
                        Store.grant(goal, goal.title, "custom:${goal.id}:${Store.today()}:${Store.earnedToday(goal.id)}")
                        progress.snapTo(0f)
                    }
                    tryAwaitRelease()
                    if (progress.value < 1f) { job.cancel(); scope.launch { progress.animateTo(0f, tween(250)) } }
                })
            },
    ) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxWidth(progress.value).fillMaxHeight().background(C.GoldSoft))
        }
        Text(
            if (progress.value > 0f) "Keep holding…" else "Hold to confirm I did it",
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            style = TextStyle(color = C.Gold, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddGoal(initial: GoalType, onDone: () -> Unit) {
    var type by remember { mutableStateOf(initial) }
    var title by remember { mutableStateOf("") }
    var param by remember { mutableStateOf(if (initial == GoalType.FOCUS) "25" else "") }
    var reward by remember { mutableIntStateOf(10) }
    var max by remember { mutableIntStateOf(3) }

    RCard(tint = C.Raised) {
        Eyebrow("New goal")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GoalType.entries.forEach { t -> Chip(t.label, type == t) { type = t; param = if (t == GoalType.FOCUS) "25" else "" } }
        }
        OutlinedTextField(
            title, { title = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, colors = royalField(),
            label = { Text("Name (e.g. ${defaultTitle(type)})") },
        )
        when (type) {
            GoalType.LEETCODE, GoalType.GITHUB -> OutlinedTextField(
                param, { param = it.trim().take(40) }, Modifier.fillMaxWidth(), singleLine = true, colors = royalField(),
                label = { Text("${type.label} username") },
            )
            GoalType.FOCUS -> OutlinedTextField(
                param, { v -> param = v.filter { it.isDigit() }.take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                colors = royalField(), label = { Text("Minutes") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            GoalType.CUSTOM -> Body("Custom goals use a three-second hold to confirm. Be honest with yourself.", C.Faint, 13.sp)
        }
        Body("Reward: +$reward reels", C.Ivory)
        RoyalSlider(reward.toFloat(), { reward = it.roundToInt() }, valueRange = 1f..30f)
        Body("Can be earned up to $max× a day", C.Ivory)
        RoyalSlider(max.toFloat(), { max = it.roundToInt() }, valueRange = 1f..5f, steps = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton("Add goal", enabled = type == GoalType.CUSTOM || param.isNotBlank()) {
                Store.addGoal(type, title.ifBlank { defaultTitle(type) }, param, reward, max)
                onDone()
            }
            GhostButton("Cancel", color = C.Faint, onClick = onDone)
        }
    }
}

private fun defaultTitle(t: GoalType) = when (t) {
    GoalType.LEETCODE -> "Solve a LeetCode problem"
    GoalType.GITHUB -> "Push code to GitHub"
    GoalType.FOCUS -> "Deep focus"
    GoalType.CUSTOM -> "Read 10 pages"
}
