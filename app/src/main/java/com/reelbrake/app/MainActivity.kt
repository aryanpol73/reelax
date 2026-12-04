package com.reelbrake.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Accent = Color(0xFFFF5A4E)
private val Surface = Color(0xFF1B1E26)

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_TAX = "tax" }

    private var openTax by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openTax = intent.getBooleanExtra(EXTRA_TAX, false)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Color(0xFF111318), surface = Surface)) {
                App(openTax)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_TAX, false)) openTax = true
    }
}

private fun serviceEnabled(ctx: Context): Boolean {
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return enabled.split(':').any { it.startsWith(ctx.packageName + "/") }
}

@Composable
private fun App(openTax: Boolean) {
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(openTax) { if (openTax) tab = 0 }
    // Counts change in the background service; refresh the screen every couple of seconds.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2000); tick++ } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                listOf("Today" to "◉", "Wrapped" to "★", "Settings" to "⚙").forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Text(icon, fontSize = 18.sp) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (tab) {
                0 -> TodayScreen(tick)
                1 -> WrappedScreen(tick)
                else -> SettingsScreen()
            }
        }
    }
}

@Composable
private fun Section(content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Muted(s: String) = Text(s, color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)

// ------------------------------------------------------------------ Today

@Composable
private fun TodayScreen(tick: Int) {
    tick // re-read the stored counts whenever the timer ticks
    val ctx = LocalContext.current
    val used = Store.reels(ctx)
    val allowance = Store.allowance(ctx)
    val meters = Stats.meters(ctx, used)

    Text("ReelBrake", fontSize = 28.sp, fontWeight = FontWeight.Bold)

    if (!serviceEnabled(ctx)) SetupCard()

    Section {
        Muted("Reels today")
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$used", fontSize = 56.sp, fontWeight = FontWeight.Bold, color = if (used > allowance) Accent else Color.White)
            Text("  / $allowance", fontSize = 22.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 10.dp))
        }
        LinearProgressIndicator(
            progress = { (used.toFloat() / allowance.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = Accent,
        )
        Muted("Time in reels: ${Stats.formatTime(Store.seconds(ctx))}")
    }

    Section {
        Muted("Scroll odometer")
        Text(Stats.formatDistance(meters), fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Muted(Stats.compare(meters))
    }

    Section {
        Muted("By app")
        Store.reelsByApp(ctx).forEach { (pkg, n) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Store.APPS[pkg] ?: pkg)
                Text("$n", fontWeight = FontWeight.Bold)
            }
        }
    }

    ReelTaxCard()
}

@Composable
private fun SetupCard() {
    val ctx = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = Accent.copy(alpha = 0.18f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Turn on the reel counter", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Muted("ReelBrake needs Accessibility access to see when a reels screen is open. Nothing leaves your phone.")
            Muted("Greyed out? Android blocks this for apps installed from a file. Open App info → ⋮ (top right) → \"Allow restricted settings\", then try again.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open Accessibility") }
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                }) { Text("App info") }
            }
        }
    }
}

@Composable
private fun ReelTaxCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val per = Store.reelsPerProblem(ctx)

    Section {
        Text("Reel tax", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Muted("Solve a LeetCode problem today to unlock $per more reels. Paid today: ${Store.problemsPaid(ctx)} (+${Store.bonus(ctx)} reels).")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy, onClick = {
                busy = true
                status = "Checking LeetCode…"
                scope.launch {
                    val r = withContext(Dispatchers.IO) { LeetCodeTax.check(ctx) }
                    status = when (r) {
                        is LeetCodeTax.Result.Paid -> "Paid! ${r.titles.joinToString()} → +${r.reels} reels."
                        LeetCodeTax.Result.NothingNew -> "No new accepted problem today yet. Go solve one!"
                        is LeetCodeTax.Result.Error -> r.message
                    }
                    busy = false
                }
            }) { Text("I solved one, check") }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://leetcode.com/problemset/")))
            }) { Text("Open LeetCode") }
        }
        status?.let { Muted(it) }
    }
}

// ------------------------------------------------------------------ Wrapped

@Composable
private fun WrappedScreen(tick: Int) {
    tick
    val ctx = LocalContext.current
    val w = Stats.week(ctx)
    Text("Brain-rot Wrapped", fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Muted("Your last 7 days")

    Section {
        Muted("Reels watched")
        Text("${w.reels}", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Accent)
        val diff = w.reels - w.lastWeekReels
        if (w.lastWeekReels > 0) Muted(if (diff <= 0) "${-diff} fewer than the week before 🎉" else "$diff more than the week before")
        Muted("Time: ${Stats.formatTime(w.seconds)}")
    }
    Section {
        Muted("Distance scrolled")
        Text(Stats.formatDistance(w.meters), fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Muted(Stats.compare(w.meters))
    }
    Section {
        Muted("Worst day")
        Text("${w.worstDay} · ${w.worstDayReels} reels", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        w.topApp?.let { Muted("Top feed: $it") }
        Muted("Days under your limit: ${w.daysUnderLimit}/7")
        Muted("LeetCode problems paid as reel tax: ${w.problemsPaid}")
    }
    Button(
        onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Stats.shareText(w))
            ctx.startActivity(Intent.createChooser(send, "Share your Wrapped"))
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = Accent),
    ) { Text("Share my Wrapped") }
}

// ------------------------------------------------------------------ Settings

@Composable
private fun SettingsScreen() {
    val ctx = LocalContext.current
    var limit by remember { mutableIntStateOf(Store.limit(ctx)) }
    var friction by remember { mutableStateOf(Store.friction(ctx)) }
    var lockAfter by remember { mutableIntStateOf(Store.lockAfter(ctx)) }
    var perProblem by remember { mutableIntStateOf(Store.reelsPerProblem(ctx)) }
    var user by remember { mutableStateOf(Store.leetcodeUser(ctx)) }

    Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)

    Section {
        Text("Daily reel limit: $limit", fontWeight = FontWeight.Bold)
        Slider(value = limit.toFloat(), valueRange = 5f..200f, onValueChange = {
            limit = (it / 5).roundToInt() * 5; Store.setLimit(ctx, limit)
        })
    }
    Section {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Growing friction", fontWeight = FontWeight.Bold)
                Muted("Past your limit, each reel waits longer: 1s, 2s, 4s, 8s…")
            }
            Switch(checked = friction, onCheckedChange = { friction = it; Store.setFriction(ctx, it) })
        }
        if (friction) {
            Spacer(Modifier.height(4.dp))
            Text(if (lockAfter == 0) "Hard lock right at the limit" else "Hard lock after $lockAfter extra reels")
            Slider(value = lockAfter.toFloat(), valueRange = 0f..30f, onValueChange = {
                lockAfter = it.roundToInt(); Store.setLockAfter(ctx, lockAfter)
            })
        } else {
            Muted("Friction off: reels lock as soon as you hit the limit.")
        }
    }
    Section {
        Text("Reel tax", fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = user,
            onValueChange = { user = it; Store.setLeetcodeUser(ctx, it) },
            label = { Text("LeetCode username") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Reels unlocked per problem: $perProblem")
        Slider(value = perProblem.toFloat(), valueRange = 5f..30f, onValueChange = {
            perProblem = it.roundToInt(); Store.setReelsPerProblem(ctx, perProblem)
        })
    }
    Section {
        Muted("Counts Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight. All data stays on this phone.")
    }
}
