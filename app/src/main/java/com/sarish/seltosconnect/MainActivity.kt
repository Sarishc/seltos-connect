package com.sarish.seltosconnect

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sarish.seltosconnect.ui.AiScreen
import com.sarish.seltosconnect.ui.CarScreen
import com.sarish.seltosconnect.ui.DashboardScreen
import com.sarish.seltosconnect.ui.DiagnosticsScreen
import com.sarish.seltosconnect.ui.CardTop
import com.sarish.seltosconnect.ui.CardPressed
import com.sarish.seltosconnect.ui.Ice
import com.sarish.seltosconnect.ui.IceDeep
import com.sarish.seltosconnect.ui.IceLight
import com.sarish.seltosconnect.ui.Ink
import com.sarish.seltosconnect.ui.Ink2
import com.sarish.seltosconnect.ui.Ink3
import com.sarish.seltosconnect.ui.Line
import com.sarish.seltosconnect.ui.LineHi
import com.sarish.seltosconnect.ui.Motion
import com.sarish.seltosconnect.ui.NavBg
import com.sarish.seltosconnect.ui.ambientBackground
import com.sarish.seltosconnect.ui.RemindersScreen
import com.sarish.seltosconnect.ui.SeltosTheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.animateFloatAsState

class MainActivity : ComponentActivity() {

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= 31) perms += Manifest.permission.BLUETOOTH_CONNECT
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        askPermissions.launch(perms.toTypedArray())

        val startTab = intent.getIntExtra("tab", 0)
        if (intent.getBooleanExtra("demo", false)) com.sarish.seltosconnect.data.DemoData.seedIfEmpty(this)
        // Test-only builds (gradle -PtestHooks=true, used by the emulator test) take test extras; the
        // APKs CI publishes are built without it, so other apps can't drive these hooks.
        if (BuildConfig.TEST_HOOKS && (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) testHooks()

        setContent {
            SeltosTheme {
                var tab by rememberSaveable { mutableIntStateOf(startTab) }
                Box(Modifier.fillMaxSize().ambientBackground()) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = { BottomNav(tab) { tab = it } },
                    ) { pad ->
                        // Tabs slide in the direction you travel along the nav bar, with a soft cross-fade.
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val dir = if (targetState > initialState) 1 else -1
                                (slideInHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { w -> dir * w / 9 } +
                                    fadeIn(tween(Motion.MEDIUM, delayMillis = 60))) togetherWith
                                    (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w -> -dir * w / 14 } +
                                        fadeOut(tween(Motion.SHORT))) using SizeTransform(clip = false)
                            },
                            label = "tabs",
                            modifier = Modifier.padding(pad).fillMaxSize(),
                        ) { t ->
                            val m = Modifier
                            when (t) {
                                0 -> DashboardScreen(m) { tab = it }
                                1 -> DiagnosticsScreen(m) { tab = it }
                                2 -> CarScreen(m)
                                3 -> RemindersScreen(m) { tab = it }
                                else -> AiScreen(m)
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Test builds only (BuildConfig.TEST_HOOKS, see ci/e2e.sh). Extras:
     * `--ez obd_sim true` links the simulated ELM327; `--es ai_base URL` and `--es ai_key KEY`
     * point the AI features at a mock Gemini server. Never use a real key here in CI.
     * `--es obd_replay FILE [--es obd_replay_speed 1]` makes the simulator replay a recorded drive
     * (a CSV pushed to the app's external files folder); `--ez run_reminders true` runs the reminder check now.
     */
    private fun testHooks() {
        // "google" = the real endpoint (an empty extra gets lost on the adb command line)
        intent.getStringExtra("ai_base")?.let {
            val v = if (it == "google") "" else it
            if (v.isEmpty() || com.sarish.seltosconnect.ai.GeminiClient.isLocalAddress(v)) com.sarish.seltosconnect.data.Store.setStr(this, "ai_base", v)
        }
        intent.getStringExtra("ai_key")?.let { com.sarish.seltosconnect.data.Store.setStr(this, "ai_key", it) }
        val replay = intent.getStringExtra("obd_replay")
        if (replay != null) {
            // switch the simulator to a recorded drive (a file in the app's external files folder)
            com.sarish.seltosconnect.data.Store.setStr(this, "obd_replay", replay)
            com.sarish.seltosconnect.data.Store.setStr(this, "obd_replay_speed", intent.getStringExtra("obd_replay_speed") ?: "1")
            App.obd.disconnect()
        }
        if (intent.getBooleanExtra("obd_sim", false)) App.obd.connect(com.sarish.seltosconnect.obd.FakeElm327.ADDRESS)
        // run the daily reminder check now, so a test can see its notifications
        if (intent.getBooleanExtra("run_reminders", false)) {
            androidx.work.WorkManager.getInstance(this).enqueue(
                androidx.work.OneTimeWorkRequestBuilder<com.sarish.seltosconnect.reminders.ReminderWorker>().build())
        }
    }
}

private val tabs: List<Pair<String, ImageVector>> = listOf(
    "Live" to Icons.Outlined.Speed,
    "Health" to Icons.Outlined.MonitorHeart,
    "My car" to Icons.Outlined.DirectionsCar,
    "Service" to Icons.Outlined.Event,
    "AI" to Icons.Outlined.AutoAwesome,
)

/**
 * Floating glass tab bar: a smoked capsule above the page with a bright hairline on top.
 * The active tab glows champagne with a small lit dot under it. Tabs ripple on touch,
 * brighten under a hover pointer, and give a light haptic tick.
 */
@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)) {
        val shape = RoundedCornerShape(34.dp)
        Row(
            Modifier.fillMaxWidth()
                .drawBehind {
                    drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)), startY = size.height * 0.2f, endY = size.height + 22.dp.toPx()),
                        topLeft = Offset(10.dp.toPx(), 10.dp.toPx()), size = Size(size.width - 20.dp.toPx(), size.height + 8.dp.toPx()),
                        cornerRadius = CornerRadius(34.dp.toPx()))
                }
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xF0282624), Color(0xF5121214))))
                .border(1.dp, Brush.verticalGradient(listOf(LineHi, Line)), shape)
                .padding(horizontal = 6.dp),
        ) {
            tabs.forEachIndexed { i, (label, icon) ->
                val active = i == selected
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                val color by animateColorAsState(if (active) IceLight else if (hovered) Ink else Ink3, tween(Motion.MEDIUM), label = "navColor")
                val glow by animateFloatAsState(if (active) 1f else 0f, tween(Motion.LONG, easing = Motion.Emphasized), label = "navGlow")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(66.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .selectable(active, interactionSource = src, indication = ripple(color = Ice), role = Role.Tab) {
                            if (!active) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) }
                        }
                        .drawBehind {
                            if (glow > 0f) {
                                drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.3f * glow), Color.Transparent),
                                    center = Offset(size.width / 2, size.height * 0.36f), radius = 26.dp.toPx()),
                                    radius = 26.dp.toPx(), center = Offset(size.width / 2, size.height * 0.36f))
                                drawCircle(Ice.copy(alpha = glow), 2.dp.toPx(), Offset(size.width / 2, size.height - 6.dp.toPx()))
                                drawCircle(Ice.copy(alpha = 0.35f * glow), 5.dp.toPx(), Offset(size.width / 2, size.height - 6.dp.toPx()))
                            }
                        },
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Text(label, color = color, fontSize = 10.sp, letterSpacing = 0.5.sp,
                        fontWeight = FontWeight(if (active) 500 else 400), modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                }
            }
        }
    }
}
