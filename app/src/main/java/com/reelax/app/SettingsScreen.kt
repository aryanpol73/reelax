package com.reelax.app

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(tick: Int) {
    val ctx = LocalContext.current
    val auth = LocalAuth.current
    val h = rememberHaptics()
    var limit by remember { mutableIntStateOf(Store.pendingLimit() ?: Store.limit()) }
    var friction by remember { mutableStateOf(Store.friction()) }
    var lockAfter by remember { mutableIntStateOf(Store.lockAfter()) }
    var bed by remember { mutableStateOf(Store.bedtime()) }
    var bedFrom by remember { mutableIntStateOf(Store.bedFrom()) }
    var bedTo by remember { mutableIntStateOf(Store.bedTo()) }
    var pill by remember { mutableStateOf(Store.pill()) }
    var pillBelow by remember { mutableStateOf(Store.pillBelowBar()) }
    var appLock by remember { mutableStateOf(Store.appLock()) }
    var secure by remember { mutableStateOf(Store.secureScreens()) }
    var tracked by remember { mutableStateOf(Store.trackedApps()) }
    var confirmWipe by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }

    var theme by remember { mutableStateOf(Store.theme()) }
    var reduce by remember { mutableStateOf(Store.reduceMotion()) }
    var haptics by remember { mutableStateOf(Store.haptics()) }

    Reveal(0) { Display("Settings", 34.sp) }

    Reveal(1) {
        RCard {
            Eyebrow("Appearance")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("dark" to "Nocturne", "light" to "Ivoire", "system" to "Match phone").forEach { (k, label) ->
                    Chip(label, theme == k) {
                        if (theme != k) { theme = k; Store.setTheme(k); Store.flush(); (ctx as? Activity)?.recreate() }
                    }
                }
            }
            Toggle("Reduce motion", "Crossfades instead of movement. Numbers appear without rolling.", reduce) { on ->
                reduce = on; Store.setReduceMotion(on); Store.flush(); (ctx as? Activity)?.recreate()
            }
            Toggle("Haptics", "Small taps of feedback on sliders, saves and unlocks.", haptics) { on ->
                haptics = on; Store.setHaptics(on)
            }
        }
    }

    Reveal(1) {
        RCard {
            Eyebrow("Your daily line")
            Row(verticalAlignment = Alignment.Bottom) {
                RollingText("$limit", numeral(40.sp))
                Body("  reels a day", C.Muted, 14.sp)
            }
            RoyalSlider(limit.toFloat(), { val v = (it / 5).roundToInt() * 5; if (v != limit) { h.tick(); limit = v } }, valueRange = 0f..1000f,
                onValueChangeFinished = { Store.setLimit(limit) })
            val pending = Store.pendingLimit()
            Body(
                if (pending != null) "Raised limits start tomorrow ($pending from then). Lower ones apply right away."
                else "Lowering applies now. Raising only starts tomorrow, so weak moments can't change the rules.",
                C.Faint, 13.sp,
            )
        }
    }

    Reveal(2) {
        RCard {
            Toggle("Growing friction", "Past your limit, each reel waits longer: 1s, 2s, 4s, 8s…", friction) { on ->
                if (on) { friction = true; Store.setFriction(true) }
                else auth("Turn off friction") { friction = false; Store.setFriction(false) }
            }
            if (friction) {
                Body(if (lockAfter == 0) "Hard lock right at the limit" else "Hard lock after $lockAfter extra reels", C.Ivory)
                RoyalSlider(lockAfter.toFloat(), { lockAfter = it.roundToInt() }, valueRange = 0f..30f,
                    onValueChangeFinished = { Store.setLockAfter(lockAfter) })
            } else Body("Friction off: reels lock the moment you hit the limit.", C.Faint, 13.sp)
        }
    }

    Reveal(3) {
        RCard {
            Toggle("Bedtime lock", "Reels are fully locked overnight.", bed) { on ->
                if (on) { bed = true; Store.setBedtime(true) } else auth("Turn off bedtime lock") { bed = false; Store.setBedtime(false) }
            }
            if (bed) {
                Body("From ${bedFrom}:00", C.Ivory)
                RoyalSlider(bedFrom.toFloat(), { bedFrom = it.roundToInt() }, valueRange = 18f..23f, steps = 4,
                    onValueChangeFinished = { Store.setBedFrom(bedFrom) })
                Body("Until ${bedTo}:00", C.Ivory)
                RoyalSlider(bedTo.toFloat(), { bedTo = it.roundToInt() }, valueRange = 4f..10f, steps = 5,
                    onValueChangeFinished = { Store.setBedTo(bedTo) })
            }
        }
    }

    Reveal(4) {
        RCard {
            Toggle("Live counter", "Shows today's count around the front camera while you scroll reels. Hidden everywhere else.", pill) { on ->
                pill = on; Store.setPill(on)
            }
            if (pill) Toggle("Place below the status bar", "Use this if the counter is hard to see around your camera.", pillBelow) { on ->
                pillBelow = on; Store.setPillBelowBar(on)
            }
        }
    }

    Reveal(5) {
        RCard {
            Eyebrow("Apps to watch")
            Store.APPS.forEach { (pkg, label) ->
                Toggle(label, null, pkg in tracked) { on ->
                    val apply = { Store.setTracked(pkg, on); tracked = Store.trackedApps() }
                    if (on) apply() else auth("Stop watching $label") { apply() }
                }
            }
        }
    }

    Reveal(6) {
        RCard(tint = C.Raised) {
            Eyebrow("Privacy & security")
            Body("Your data is encrypted with AES-256 using a key locked inside your phone's secure hardware. It's never uploaded, never backed up to the cloud, and the app has no ads, trackers or analytics.", C.Muted, 13.sp)
            Toggle("App lock", "Fingerprint, face or screen lock to open Reelax.", appLock) { on ->
                if (on) { appLock = true; Store.setAppLock(true) } else auth("Turn off app lock") { appLock = false; Store.setAppLock(false) }
            }
            Toggle("Hide from screenshots", "Blocks screenshots, screen recording and the recent-apps preview.", secure) { on ->
                val apply = {
                    secure = on; Store.setSecureScreens(on)
                    (ctx as? Activity)?.recreate()
                    Unit
                }
                if (on) apply() else auth("Allow screenshots") { apply() }
            }
            GhostButton("Erase all my data", color = C.Ruby) { confirmWipe = true }
        }
    }

    Reveal(7) {
        RCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("Diagnostics", C.Muted)
                    Body(if (serviceEnabled(ctx)) "Reel counter is ON" else "Reel counter is OFF", if (serviceEnabled(ctx)) C.Jade else C.Ruby, 13.sp)
                }
                GhostButton(if (showDiag) "Hide" else "Show", color = C.Faint) { showDiag = !showDiag }
            }
            if (showDiag) {
                tick
                Body("Open a reels app, swipe a few times, then come back here. Lines marked REEL were counted.", C.Faint, 12.sp)
                val lines = Store.diagnostics.toList()
                if (lines.isEmpty()) Body("Nothing seen yet.", C.Faint, 12.sp)
                lines.take(40).forEach { Body(it, C.Muted, 11.sp) }
            }
        }
    }

    Reveal(8) { Body("Reelax 0.4 · Time, well kept.", C.Faint, 12.sp, center = true, modifier = Modifier.fillMaxWidth()) }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            containerColor = C.Raised,
            title = { Display("Erase everything?", 24.sp) },
            text = { Text("All counts, goals, history and settings are deleted from this phone and the encryption key is destroyed. This can't be undone.", color = C.Muted) },
            confirmButton = {
                GhostButton("Erase", color = C.Ruby) {
                    confirmWipe = false
                    auth("Erase all Reelax data") { Store.wipeEverything(); (ctx as? Activity)?.recreate() }
                }
            },
            dismissButton = { GhostButton("Keep my data", color = C.Faint) { confirmWipe = false } },
        )
    }
}

@Composable
private fun Toggle(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Strong(title, 16.sp)
            subtitle?.let { Body(it, C.Faint, 13.sp) }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange, colors = royalSwitch())
    }
}
