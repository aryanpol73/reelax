package com.reelax.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay

/** Runs [action] only after the user proves it's them (fingerprint, face or screen lock). */
val LocalAuth = staticCompositionLocalOf<(String, () -> Unit) -> Unit> { { _, a -> a() } }

/** Opens a pushed screen on top of the tabs. */
val LocalNav = staticCompositionLocalOf<(Sub?) -> Unit> { {} }

/** Screens pushed on top of the four tabs. */
sealed interface Sub {
    data object Settings : Sub
    data object Seals : Sub
    data object Story : Sub
    data class AppDetail(val pkg: String) : Sub
}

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
        installSplashScreen()
        super.onCreate(savedInstanceState)
        Store.init(this)
        val dark = isDark()
        val bg = (if (dark) Nocturne else Ivoire).bg.toArgb()
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        window.setBackgroundDrawable(ColorDrawable(bg))
        tab = intent.getIntExtra(EXTRA_TAB, 0)
        unlocked = !lockRequired()
        // The brand intro plays on the first cold start of the day, not on every launch.
        val coldStart = savedInstanceState == null && !intent.hasExtra(EXTRA_TAB) && Store.introDay() != Store.today()
        if (coldStart) Store.setIntroDay(Store.today())
        setContent {
            ReelaxTheme(dark) {
                CompositionLocalProvider(LocalAuth provides ::authenticate) {
                    Box(Modifier.fillMaxSize().background(C.Ink)) {
                        val reduce = LocalReduceMotion.current
                        var intro by remember { mutableStateOf(coldStart && !reduce) }
                        var onboarded by remember { mutableStateOf(Store.onboarded()) }
                        AnimatedContent(
                            targetState = when {
                                intro -> 0
                                !onboarded -> 1
                                !unlocked -> 2
                                else -> 3
                            },
                            transitionSpec = { fadeIn(tween(420, 120)) togetherWith fadeOut(tween(260)) },
                            label = "root",
                        ) { stage ->
                            when (stage) {
                                0 -> Intro { intro = false }
                                1 -> Onboarding { Store.setOnboarded(true); onboarded = true }
                                2 -> LockGate { authenticate("Unlock Reelax") { unlocked = true } }
                                else -> App(tab) { tab = it }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun isDark(): Boolean = when (Store.theme()) {
        "light" -> false
        "system" -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        else -> true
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
    // Saved as a string so the open screen survives a theme switch (which recreates the activity).
    var subKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val sub: Sub? = when (val k = subKey) {
        null -> null
        "settings" -> Sub.Settings
        "seals" -> Sub.Seals
        "story" -> Sub.Story
        else -> Sub.AppDetail(k.removePrefix("app:"))
    }
    val go: (Sub?) -> Unit = { v ->
        subKey = when (v) {
            null -> null
            Sub.Settings -> "settings"
            Sub.Seals -> "seals"
            Sub.Story -> "story"
            is Sub.AppDetail -> "app:" + v.pkg
        }
    }
    val reduce = LocalReduceMotion.current

    BackHandler(enabled = sub != null) { go(null) }

    CompositionLocalProvider(LocalNav provides go) {
        AnimatedContent(
            targetState = sub,
            transitionSpec = {
                if (reduce) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else if (targetState != null) (fadeIn(tween(300)) + scaleIn(Motion.weight(), 0.96f)) togetherWith (fadeOut(tween(200)) + scaleOut(tween(300), 0.98f))
                else (fadeIn(tween(300)) + scaleIn(Motion.weight(), 0.98f)) togetherWith (fadeOut(tween(200)) + scaleOut(tween(300), 0.96f))
            },
            label = "sub",
        ) { s ->
            when (s) {
                null -> Tabs(tab, onTab, tick)
                Sub.Story -> WrappedStory(onClose = { go(null) })
                else -> Page(onBack = { go(null) }) {
                    when (s) {
                        Sub.Settings -> SettingsScreen(tick)
                        Sub.Seals -> SealsScreen()
                        is Sub.AppDetail -> AppDetailScreen(s.pkg, tick)
                        else -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabs(tab: Int, onTab: (Int) -> Unit, tick: Int) {
    val reduce = LocalReduceMotion.current
    Column(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                if (reduce) fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                else (fadeIn(tween(210, 90)) + slideInVertically(tween(300, easing = Motion.Enter)) { it / 40 }) togetherWith fadeOut(tween(90))
            },
            modifier = Modifier.weight(1f),
            label = "tabs",
        ) { t ->
            ScreenColumn {
                when (t) {
                    0 -> TodayScreen(tick, onEarn = { onTab(1) })
                    1 -> GoalsScreen(tick)
                    2 -> InsightsScreen(tick)
                    else -> WrappedScreen(tick)
                }
            }
        }
        // The dock floats over the page; a short fade lets content dissolve beneath it.
        val ink = C.Ink
        Box(
            Modifier
                .drawBehind {
                    val fade = 28.dp.toPx()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, ink), startY = -fade, endY = 0f),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, -fade), size = androidx.compose.ui.geometry.Size(size.width, fade),
                    )
                }
                .background(ink)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
        ) { BottomNav(tab, onTab) }
    }
}

/** The standard scrolling screen body, capped in width on large screens. */
@Composable
fun ScreenColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            content()
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** A pushed screen with a back button. */
@Composable
private fun Page(onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(C.Ink).navigationBarsPadding()) {
        ScreenColumn {
            RoundButton("Back", onBack) { BackGlyph(C.Ivory) }
            content()
        }
    }
}

@Composable
fun BackGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val s = size.minDimension
        drawPath(Path().apply { moveTo(s * 0.62f, s * 0.2f); lineTo(s * 0.32f, s * 0.5f); lineTo(s * 0.62f, s * 0.8f) }, color,
            style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** The cold-start brand moment: the ring's gap closes, the name settles, then Today. */
@Composable
private fun Intro(onDone: () -> Unit) {
    val close = remember { Animatable(0f) }
    val text = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        close.animateTo(1f, tween(650, easing = Motion.Standard))
        text.animateTo(1f, tween(380, easing = Motion.Enter))
        delay(260)
        onDone()
    }
    Backdrop(engraved = true) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Emblem(120.dp, closed = close.value)
            Spacer(Modifier.height(22.dp))
            Box(Modifier.graphicsLayer { alpha = text.value; translationY = (1 - text.value) * 12.dp.toPx() }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Display("Reelax", 34.sp)
                    Spacer(Modifier.height(4.dp))
                    Body("Time, well kept.", C.Muted, 14.sp)
                }
            }
        }
    }
}

/** The locked front door: the emblem and one button. */
@Composable
private fun LockGate(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Backdrop(engraved = true) {
        Column(
            Modifier.fillMaxSize().padding(40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Emblem(96.dp)
            Spacer(Modifier.height(28.dp))
            Display("Reelax", 36.sp)
            Spacer(Modifier.height(8.dp))
            Body("Locked to keep your data private.", center = true)
            Spacer(Modifier.height(36.dp))
            GoldButton("Unlock", Modifier.fillMaxWidth(), onClick = onUnlock)
        }
    }
}

/**
 * The Reelax mark: an arch with a gold ring inside it and a small gap at one o'clock, the pause.
 * [closed] animates the gap shut (the splash moment). Same design as the app icon.
 */
@Composable
fun Emblem(size: Dp, closed: Float = 0f) {
    val gold = C.Gold
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val arch = Path().apply {
            moveTo(s * 0.18f, s * 0.96f); lineTo(s * 0.18f, s * 0.36f)
            arcTo(androidx.compose.ui.geometry.Rect(s * 0.18f, s * 0.04f, s * 0.82f, s * 0.68f), 180f, 180f, false)
            lineTo(s * 0.82f, s * 0.96f)
        }
        drawPath(arch, gold.copy(alpha = 0.55f), style = Stroke(s * 0.014f))
        val r = s * 0.2f
        val c = Offset(s / 2, s * 0.5f)
        val gap = 34f * (1 - closed)
        drawArc(gold, -60f + gap / 2, 360f - gap, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2),
            style = Stroke(s * 0.045f, cap = StrokeCap.Round))
    }
}
