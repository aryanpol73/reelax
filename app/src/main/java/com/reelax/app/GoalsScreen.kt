package com.reelax.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
            Eyebrow("Reels are earned, not given")
            Display("Earn reels", 34.sp)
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

@Composable
private fun VerifyAction(goal: Goal) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    GoldButton(if (busy) "Checking…" else "I did it — verify", enabled = !busy) {
        busy = true
        scope.launch {
            val out = withContext(Dispatchers.IO) { Verifier.verifyAndGrant(goal) }
            status = when (out) {
                is Verifier.Outcome.Earned -> "${out.details.joinToString()} → +${out.reels} reels" to true
                is Verifier.Outcome.Nothing -> out.message to false
                is Verifier.Outcome.Failed -> out.message to false
            }
            busy = false
        }
    }
    status?.let { (msg, good) -> Body(msg, if (good) C.Jade else C.Amber, 13.sp) }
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
        Slider(reward.toFloat(), { reward = it.roundToInt() }, valueRange = 1f..30f, colors = royalSlider())
        Body("Can be earned up to $max× a day", C.Ivory)
        Slider(max.toFloat(), { max = it.roundToInt() }, valueRange = 1f..5f, steps = 3, colors = royalSlider())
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
