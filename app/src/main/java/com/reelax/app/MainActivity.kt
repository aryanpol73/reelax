package com.reelax.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay

/** Runs [action] only after the user proves it's them (fingerprint, face or screen lock). */
val LocalAuth = staticCompositionLocalOf<(String, () -> Unit) -> Unit> { { _, a -> a() } }

class MainActivity : FragmentActivity() {
    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_GOALS = 1
        private const val RELOCK_AFTER_MS = 15_000L
    }

    private var unlocked by mutableStateOf(false)
    private var tab by mutableIntStateOf(0)
    private var backgroundedAt = 0L

    private val authenticators = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        enableEdgeToEdge()
        tab = intent.getIntExtra(EXTRA_TAB, 0)
        unlocked = !lockRequired()
        setContent {
            ReelaxTheme {
                CompositionLocalProvider(LocalAuth provides ::authenticate) {
                    Box(Modifier.fillMaxSize().background(C.Ink)) {
                        if (unlocked) App(tab) { tab = it } else LockGate { authenticate("Unlock Reelax") { unlocked = true } }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasExtra(EXTRA_TAB)) tab = intent.getIntExtra(EXTRA_TAB, 0)
    }

    override fun onResume() {
        super.onResume()
        // Keep Reelax out of screenshots, screen recordings and the recent-apps preview.
        if (Store.secureScreens()) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (backgroundedAt != 0L && SystemClock.elapsedRealtime() - backgroundedAt > RELOCK_AFTER_MS && lockRequired()) {
            unlocked = false
        }
    }

    override fun onStop() {
        super.onStop()
        backgroundedAt = SystemClock.elapsedRealtime()
        Store.flush()
    }

    fun canAuthenticate(): Boolean =
        BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    private fun lockRequired() = Store.appLock() && canAuthenticate()

    private fun authenticate(title: String, onSuccess: () -> Unit) {
        if (!canAuthenticate()) { onSuccess(); return } // no screen lock set on this phone
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Your reel data stays private")
                .setAllowedAuthenticators(authenticators)
                .build()
        )
    }
}

fun serviceEnabled(ctx: Context): Boolean {
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return enabled.split(':').any { it.startsWith(ctx.packageName + "/") }
}

@Composable
private fun App(tab: Int, onTab: (Int) -> Unit) {
    // Counts change in the background service; refresh what's on screen every second.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }

    Column(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(androidx.compose.animation.core.tween(260)) togetherWith fadeOut(androidx.compose.animation.core.tween(160)) },
            modifier = Modifier.weight(1f),
            label = "tabs",
        ) { t ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (t) {
                    0 -> TodayScreen(tick, onEarn = { onTab(1) })
                    1 -> GoalsScreen(tick)
                    2 -> WrappedScreen(tick)
                    else -> SettingsScreen(tick)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        Box(Modifier.background(C.Card).navigationBarsPadding()) { BottomNav(tab, onTab) }
    }
}

/** The locked front door: the emblem and one button. */
@Composable
private fun LockGate(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Emblem(88.dp)
        Spacer(Modifier.height(28.dp))
        Display("Reelax", 38.sp)
        Spacer(Modifier.height(8.dp))
        Body("Locked to keep your data private.", center = true)
        Spacer(Modifier.height(36.dp))
        GoldButton("Unlock", onClick = onUnlock)
    }
}

/** The Reelax mark: an open gold ring paused around the camera dot. Same design as the app icon. */
@Composable
fun Emblem(size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val w = s * 0.085f
        val r = s * 0.36f
        val tl = Offset(center.x - r, center.y - r)
        drawArc(C.Gold, -60f, 300f, false, tl, Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
        drawCircle(C.Gold, s * 0.055f, Offset(center.x, center.y - r))
        val bw = s * 0.07f; val bh = s * 0.3f; val gap = s * 0.06f
        drawRoundRect(C.Gold, Offset(center.x - gap - bw, center.y - bh / 2 + s * 0.03f), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bw / 2))
        drawRoundRect(C.Gold, Offset(center.x + gap, center.y - bh / 2 + s * 0.03f), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(bw / 2))
    }
}
