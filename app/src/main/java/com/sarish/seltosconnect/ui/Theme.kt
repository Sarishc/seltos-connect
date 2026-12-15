package com.sarish.seltosconnect.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sarish.seltosconnect.R

// ---------------------------------------------------------------------------
// "Obsidian and Ice" palette
// ---------------------------------------------------------------------------
val Bg = Color(0xFF07090C)
val NavBg = Color(0xFF0A0D12)
val Card = Color(0xFF10141A)
val CardPressed = Color(0xFF141A22)
val Line = Color(0xFF1E2530)
val Divider = Color(0xFF1A212B)
val Outline = Color(0xFF334156)
val Ice = Color(0xFF9FC3E6)
val IceLight = Color(0xFFCFE3F5)
val Ink = Color(0xFFEEF2F6)
val Ink2 = Color(0xFF8C97A6)
val Ink3 = Color(0xFF7A8596)
val Good = Color(0xFF7FB89A)
val Warn = Color(0xFFD9A441)
val Bad = Color(0xFFE07A78)

// Older names, kept so every screen shares one palette
val KiaRed = Bad
val Panel = Card

// ---------------------------------------------------------------------------
// Type: Michroma for wide automotive headings, Inter (variable) for everything else
// ---------------------------------------------------------------------------
val Display = FontFamily(Font(R.font.michroma))

@OptIn(ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Body = FontFamily(inter(200), inter(300), inter(400), inter(500))

private val base = Typography()
private fun TextStyle.i() = copy(fontFamily = Body)
private val AppType = Typography(
    displayLarge = base.displayLarge.i(), displayMedium = base.displayMedium.i(), displaySmall = base.displaySmall.i(),
    headlineLarge = base.headlineLarge.i(), headlineMedium = base.headlineMedium.i(), headlineSmall = base.headlineSmall.i(),
    titleLarge = base.titleLarge.i(), titleMedium = base.titleMedium.i(), titleSmall = base.titleSmall.i(),
    bodyLarge = base.bodyLarge.copy(fontFamily = Body, fontWeight = FontWeight(300)),
    bodyMedium = base.bodyMedium.copy(fontFamily = Body, fontWeight = FontWeight(300)),
    bodySmall = base.bodySmall.i(), labelLarge = base.labelLarge.i(), labelMedium = base.labelMedium.i(), labelSmall = base.labelSmall.i(),
)

@Composable
fun SeltosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ice, onPrimary = Bg,
            secondary = IceLight, onSecondary = Bg,
            background = Bg, onBackground = Ink,
            surface = Bg, onSurface = Ink,
            surfaceVariant = Card, onSurfaceVariant = Ink2,
            surfaceContainer = Card, surfaceContainerHigh = CardPressed, surfaceContainerHighest = CardPressed,
            outline = Outline, outlineVariant = Line,
            secondaryContainer = Ice.copy(alpha = 0.18f), onSecondaryContainer = IceLight,
            error = Bad,
        ),
        typography = AppType,
        content = content,
    )
}

// ---------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------

/** Small tracked capitals above a heading or value. */
@Composable
fun Eyebrow(text: String, color: Color = Ink2, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier = modifier, color = color, fontSize = 10.sp, letterSpacing = 2.4.sp, fontWeight = FontWeight(400))
}

/** Wide automotive heading. */
@Composable
fun DisplayTitle(text: String, size: TextUnit = 20.sp) {
    Text(text.uppercase(), fontFamily = Display, fontSize = size, letterSpacing = (size.value * 0.14f).sp, color = Ink)
}

@Composable
fun ScreenTitle(eyebrow: String, title: String) {
    Column(Modifier.padding(bottom = 16.dp)) {
        Eyebrow(eyebrow)
        Spacer6()
        DisplayTitle(title)
    }
}

@Composable private fun Spacer6() = Box(Modifier.size(6.dp))

/** A big light number with a small unit after it. */
@Composable
fun Metric(value: String, unit: String = "", size: TextUnit = 24.sp) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, fontSize = size, fontWeight = FontWeight(300), color = Ink)
        if (unit.isNotEmpty()) Text(" $unit", fontSize = 12.sp, color = Ink2, modifier = Modifier.padding(bottom = (size.value * 0.12f).dp))
    }
}

/**
 * Card that eases down a touch and picks up an ice-blue edge while pressed
 * (the touch-screen version of the design's hover effect).
 */
@Composable
fun LuxCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    accent: Color? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, tween(250), label = "cardScale")
    val border by animateColorAsState(if (pressed) Ice else accent ?: Line, tween(250), label = "cardBorder")
    val bg by animateColorAsState(if (pressed) CardPressed else Card, tween(250), label = "cardBg")
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .scale(scale)
            .background(bg, RoundedCornerShape(16.dp))
            .border(BorderStroke(1.dp, border), RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(interactionSource = src, indication = null, onClick = onClick) else Modifier)
            .padding(horizontal = padding + 2.dp, vertical = padding),
        content = content,
    )
}

/** Old name used by the AI and dialog screens. */
@Composable
fun Section(modifier: Modifier = Modifier, content: @Composable () -> Unit) = LuxCard(modifier) { content() }

/** Pill button: filled ice (primary) or hairline outline. Springs on press. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(180), label = "pillScale")
    val fill by animateColorAsState(
        when { !enabled -> Line; primary && pressed -> IceLight; primary -> Ice; pressed -> CardPressed; else -> Color.Transparent },
        tween(200), label = "pillFill",
    )
    Box(
        modifier
            .scale(scale)
            .background(fill, CircleShape)
            .then(if (!primary) Modifier.border(1.dp, if (pressed) Ice else Outline, CircleShape) else Modifier)
            .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.uppercase(), fontSize = 11.sp, letterSpacing = 2.2.sp, textAlign = TextAlign.Center,
            fontWeight = FontWeight(if (primary) 500 else 400),
            color = when { !enabled -> Ink3; primary -> Bg; else -> Ink },
        )
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))

/**
 * Staggered entrance: fades and rises into place once, the first time the screen shows.
 * [index] sets the delay so blocks arrive one after another.
 */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(600, delayMillis = index * 80)) +
            slideInVertically(tween(700, delayMillis = index * 80)) { it / 8 },
    ) { content() }
}

// ---------------------------------------------------------------------------
// Bluetooth device picker (shared by Live and My car)
// ---------------------------------------------------------------------------

data class PairedDevice(val name: String, val address: String)

@SuppressLint("MissingPermission")
fun pairedDevices(c: Context): List<PairedDevice> = try {
    c.getSystemService(BluetoothManager::class.java).adapter?.bondedDevices
        ?.map { PairedDevice(it.name ?: it.address, it.address) }
        ?.sortedBy { it.name }
        ?: emptyList()
} catch (_: SecurityException) {
    emptyList()
}

@Composable
fun DevicePicker(
    title: String,
    hint: String,
    devices: List<PairedDevice>,
    onPick: (PairedDevice) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Text(title, color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(hint, fontSize = 13.sp, color = Ink2)
                if (devices.isEmpty()) Text("\nNo paired devices. Pair it in Android Bluetooth settings first.", color = Ink)
                devices.forEach { d ->
                    TextButton(onClick = { onPick(d) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(d.name, color = Ink)
                            Text(d.address, color = Ink2, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Ice) } },
    )
}
