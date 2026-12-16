package com.sarish.seltosconnect.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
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
// "Noir & Champagne" palette, v6: a warm cinematic black, smoked-glass panels and one
// champagne-gold accent, after the black-and-gold canvases of luxury EV makers.
// (Names kept from v1 "Obsidian and Ice": `Ice` is now the champagne accent.)
// ---------------------------------------------------------------------------
val Bg = Color(0xFF0B0B0C)
val BgTop = Color(0xFF2A2419)
val BgMid = Color(0xFF14120F)
val NavBg = Color(0xFF141416)
/** Smoked glass: lighter at the top-left edge, darker below. */
val Card = Color(0xFF151517)
val CardTop = Color(0xFF1F1E1D)
val CardPressed = Color(0xFF2A2824)
/** Opaque surface for dialogs and sheets. */
val Sheet = Color(0xFF19181A)
val Line = Color(0x17FFFFFF)
val LineHi = Color(0x24FFFFFF)
val Divider = Color(0x12FFFFFF)
val Outline = Color(0x29FFFFFF)
/** The one accent: champagne gold. */
val Ice = Color(0xFFC9B28A)
val IceLight = Color(0xFFEADBBB)
val IceDeep = Color(0xFF8E7650)
/** Warm spotlight colour under the car. */
val Bloom = Color(0xFFE8CEA0)
val Ink = Color(0xFFF4F2EE)
val Ink2 = Color(0xFFA9A59D)
val Ink3 = Color(0xFF75726C)
val Good = Color(0xFF8DBFA0)
val Warn = Color(0xFFE0A95E)
val Bad = Color(0xFFE07068)
/** Dark text on gold buttons. */
val OnGold = Color(0xFF17130C)
/** Brushed champagne, top to bottom: for gold buttons and large numerals. */
val GoldBrush = Brush.verticalGradient(listOf(Color(0xFFEADBBB), Color(0xFFC9B28A), Color(0xFFA88F63)))
val GoldText = Brush.verticalGradient(listOf(Color(0xFFFFF6E4), Color(0xFFC9B28A)))
/** The metal rim of a round control: a light catching the edge as it turns. */
val RimBrush = Brush.sweepGradient(listOf(Color(0x59FFFFFF), Color(0x0DFFFFFF), Color(0x80C9B28A), Color(0x0FFFFFFF), Color(0x59FFFFFF)))
val RimBrushOn = Brush.sweepGradient(listOf(Color(0xFFF1DFB8), Color(0xFF8E7650), Color(0xFFE8D2A6), Color(0xFF6E5B3C), Color(0xFFF1DFB8)))

// Older names, kept so every screen shares one palette
val KiaRed = Bad
val Panel = Card

// ---------------------------------------------------------------------------
// Motion: one set of curves and timings for the whole app
// ---------------------------------------------------------------------------
object Motion {
    /** Material "emphasized": quick start, long soft landing. Used for anything that moves. */
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** For things arriving on screen. */
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    const val SHORT = 160
    const val MEDIUM = 320
    const val LONG = 560

    /** Press feedback: a slightly bouncy spring, so a tap feels physical. */
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
    fun <T> glide(ms: Int = MEDIUM): FiniteAnimationSpec<T> = tween(ms, easing = Emphasized)
}

// ---------------------------------------------------------------------------
// Type: Instrument Serif for names and titles, Inter (variable) for numbers and UI,
// Michroma only for the small wide wordmark
// ---------------------------------------------------------------------------
val Display = FontFamily(Font(R.font.michroma))
val Serif = FontFamily(Font(R.font.instrument_serif))

@OptIn(ExperimentalTextApi::class)
private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Body = FontFamily(inter(200), inter(300), inter(400), inter(500), inter(600))

/** Tabular figures, so live numbers don't shuffle sideways as they change. */
const val TABULAR = "tnum"

private val base = Typography()
private fun TextStyle.i() = copy(fontFamily = Body)
private val AppType = Typography(
    displayLarge = base.displayLarge.i(), displayMedium = base.displayMedium.i(), displaySmall = base.displaySmall.i(),
    headlineLarge = base.headlineLarge.i(), headlineMedium = base.headlineMedium.i(), headlineSmall = base.headlineSmall.i(),
    titleLarge = base.titleLarge.copy(fontFamily = Body, fontWeight = FontWeight(400)),
    titleMedium = base.titleMedium.i(), titleSmall = base.titleSmall.i(),
    bodyLarge = base.bodyLarge.copy(fontFamily = Body, fontWeight = FontWeight(300)),
    bodyMedium = base.bodyMedium.copy(fontFamily = Body, fontWeight = FontWeight(300)),
    bodySmall = base.bodySmall.i(), labelLarge = base.labelLarge.i(), labelMedium = base.labelMedium.i(), labelSmall = base.labelSmall.i(),
)

/** Rounded, soft geometry everywhere: text fields, menus, dialogs. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SeltosTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ice, onPrimary = OnGold,
            primaryContainer = Ice.copy(alpha = 0.16f), onPrimaryContainer = IceLight,
            secondary = IceLight, onSecondary = OnGold,
            tertiary = IceDeep, onTertiary = Bg,
            background = Bg, onBackground = Ink,
            surface = Bg, onSurface = Ink,
            surfaceVariant = Sheet, onSurfaceVariant = Ink2,
            surfaceContainerLowest = Bg, surfaceContainerLow = Sheet,
            surfaceContainer = Sheet, surfaceContainerHigh = Sheet, surfaceContainerHighest = CardPressed,
            surfaceTint = Color.Transparent,
            outline = Outline, outlineVariant = Line,
            secondaryContainer = Ice.copy(alpha = 0.16f), onSecondaryContainer = IceLight,
            inverseSurface = IceLight, inverseOnSurface = Bg,
            error = Bad, onError = Bg,
        ),
        typography = AppType,
        shapes = AppShapes,
        content = content,
    )
}

/**
 * The page: a warm black with a soft amber light falling from above, like a car under a
 * showroom spotlight, and a vignette at the edges. Drawn once behind the whole app.
 */
fun Modifier.ambientBackground(): Modifier = drawBehind {
    drawRect(Bg)
    drawRect(Brush.radialGradient(listOf(BgTop, BgMid.copy(alpha = 0.9f), Color.Transparent),
        center = Offset(size.width * 0.5f, -size.height * 0.06f), radius = size.width * 1.15f))
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.5f)),
        center = Offset(size.width * 0.5f, size.height * 0.42f), radius = size.height * 0.75f))
}

// ---------------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------------

/** Small quiet label above a heading or value. */
@Composable
fun Eyebrow(text: String, color: Color = Ink2, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = color, fontSize = 12.sp, letterSpacing = 0.3.sp)
}

/** Tracked small capitals: the label over a title, gauge or panel. */
@Composable
fun Caps(text: String, color: Color = Ink3, modifier: Modifier = Modifier, size: TextUnit = 10.5.sp) {
    // drawn in capitals, but read (by screen readers and UI tests) in the words' own case
    Text(text.uppercase(), modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }, color = color, fontSize = size,
        letterSpacing = (size.value * 0.2f).sp, fontWeight = FontWeight(500), maxLines = 1)
}

/** Large, light, airy heading. */
@Composable
fun DisplayTitle(text: String, size: TextUnit = 28.sp) {
    Text(text, fontFamily = Serif, fontSize = size * 1.25f, fontWeight = FontWeight(400), lineHeight = (size.value * 1.3f).sp, color = Ink)
}

/** The wide automotive wordmark, used small. */
@Composable
fun Wordmark(text: String, size: TextUnit = 12.sp, color: Color = Ink2) {
    Text(text.uppercase(), fontFamily = Display, fontSize = size, letterSpacing = (size.value * 0.3f).sp, color = color)
}

/** Screen heading: a short ice rule and eyebrow, then the wide title. */
@Composable
fun ScreenTitle(eyebrow: String, title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 8.dp, bottom = 22.dp)) {
        Caps(eyebrow)
        Spacer(Modifier.height(6.dp))
        DisplayTitle(title)
        if (subtitle != null) Text(subtitle, color = Ink2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Section label inside a screen, with an optional action on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Caps(title, modifier = Modifier.weight(1f))
        if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
    }
}

/**
 * The page's one big figure (e.g. the odometer): huge, thin numerals with a small unit,
 * a champagne progress line under it and a caption with a chevron. Tapping it opens its detail.
 */
@Composable
fun HeroFigure(
    value: String, unit: String, caption: String, progress: Float?,
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val fill by animateFloatAsState(progress ?: 0f, tween(1400, delayMillis = 300, easing = Motion.Decelerate), label = "heroLine")
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(interactionSource = src, indication = ripple(color = Ice), role = Role.Button) { onClick() } else Modifier)
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            RollingText(value, TextStyle(fontFamily = Body, fontSize = 64.sp, fontWeight = FontWeight(200), brush = GoldText,
                lineHeight = 64.sp, letterSpacing = (-1).sp, fontFeatureSettings = TABULAR))
            Text(unit, color = Ink2, fontSize = 16.sp, fontWeight = FontWeight(300), modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
        }
        if (progress != null) {
            Box(Modifier.padding(top = 6.dp).width(150.dp).height(2.dp).clip(CircleShape).background(Line)) {
                Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(Brush.horizontalGradient(listOf(IceDeep, Ice, IceLight))))
            }
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(caption, color = if (hovered) Ink else Ink2, fontSize = 13.sp)
            if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Ink3, modifier = Modifier.size(16.dp))
        }
    }
}

/** A frosted status capsule that sits under the car: a dot and a short line of state. */
@Composable
fun GlassStatus(text: String, color: Color = Ice, onClick: (() -> Unit)? = null) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val bg by animateColorAsState(if (hovered) CardPressed else CardTop, Motion.glide(), label = "statusBg")
    Row(
        Modifier
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.03f))), CircleShape)
            .background(bg.copy(alpha = 0.5f), CircleShape)
            .border(1.dp, LineHi, CircleShape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = src, indication = ripple(color = Ice), role = Role.Button) { onClick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(color, 7.dp)
        Text(text, color = Ink.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
        if (onClick != null) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Ink3, modifier = Modifier.padding(start = 2.dp).size(14.dp))
    }
}

/**
 * A quick control: a large round button with a brushed-metal rim (a light catching its edge),
 * a dark lacquered face and one thin line icon, its label underneath. The active control's rim
 * turns champagne and glows. Springs on press, lifts on hover, light haptic tick.
 */
@Composable
fun QuickAction(icon: ImageVector, label: String, modifier: Modifier = Modifier, active: Boolean = false, caption: String? = null, size: Dp = 62.dp, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val hovered by src.collectIsHoveredAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, Motion.press(), label = "qaScale")
    val lift by animateDpAsState(if (hovered) (-2).dp else 0.dp, Motion.glide(), label = "qaLift")
    val glow by animateFloatAsState(if (active) 1f else if (hovered || pressed) 0.45f else 0f, Motion.glide(Motion.LONG), label = "qaGlow")
    val tint by animateColorAsState(if (active) IceLight else if (hovered) Ink else Color(0xFFD8CBB2), Motion.glide(), label = "qaTint")
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = label) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift.toPx() }
                .drawBehind {
                    if (glow > 0f) drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.38f * glow), Color.Transparent),
                        radius = this.size.minDimension * 0.85f), radius = this.size.minDimension * 0.85f)
                    // soft drop shadow under the disc
                    drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent),
                        center = Offset(this.size.width / 2, this.size.height * 0.62f), radius = this.size.minDimension * 0.62f),
                        radius = this.size.minDimension * 0.62f, center = Offset(this.size.width / 2, this.size.height * 0.62f))
                }
                .clip(CircleShape)
                .background(if (active) RimBrushOn else RimBrush, CircleShape)
                .padding(1.5.dp)
                .background(Brush.linearGradient(
                    if (active) listOf(Color(0xFF3E3628), Color(0xFF1A1712), Color(0xFF14120F)) else listOf(Color(0xFF36332E), Color(0xFF18171A), Color(0xFF0F0F11))), CircleShape)
                .indication(src, ripple(color = Ice)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = if (caption == null) label else null, tint = tint, modifier = Modifier.size(size * 0.38f))
        }
        if (caption != null) {
            Text(caption, color = if (active) IceLight else Ink2, fontSize = 12.sp, maxLines = 1,
                modifier = Modifier.padding(top = 9.dp).semantics { contentDescription = label })
        }
    }
}

/**
 * Press and hover feedback for a plain tappable row or link (ripple, a small spring, a faint hover tint),
 * so lists and links behave like the rest of the app.
 */
fun Modifier.pressable(onClickLabel: String? = null, onClick: () -> Unit): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val hovered by src.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, Motion.press(), label = "pressScale")
    val bg by animateColorAsState(if (hovered) Card else Color.Transparent, Motion.glide(), label = "pressHover")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clip(RoundedCornerShape(8.dp))
        .background(bg)
        .clickable(interactionSource = src, indication = ripple(color = Color.White), role = Role.Button, onClickLabel = onClickLabel) { onClick() }
}

/**
 * One row of a list: a champagne icon badge, a title and a short live subtitle, a chevron.
 * The whole row is the touch target, with ripple, a small spring and a faint hover tint.
 */
@Composable
fun MenuRow(icon: ImageVector, title: String, subtitle: String?, tint: Color = Ice, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val pressed by src.collectIsPressedAsState()
    val bg by animateColorAsState(if (hovered) Color.White.copy(alpha = 0.04f) else Color.Transparent, Motion.glide(), label = "rowBg")
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, Motion.press(), label = "rowScale")
    Row(
        Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(interactionSource = src, indication = ripple(color = Ice), role = Role.Button) { onClick() }
            .padding(horizontal = 4.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = if (tint == Ink2) Ice else tint, size = 40.dp)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, color = Ink, fontSize = 15.sp)
            if (subtitle != null) Text(subtitle, color = Ink3, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Ink3, modifier = Modifier.size(18.dp))
    }
}

/** One cell of the vehicle status strip: line icon, small label and a value tinted by its state. */
@Composable
fun StatusCell(icon: ImageVector, label: String, value: String, color: Color = Ink, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = if (color == Ink) Ink2 else color, modifier = Modifier.size(20.dp))
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight(500), modifier = Modifier.padding(top = 8.dp),
            style = TextStyle(fontFeatureSettings = TABULAR))
        Text(label, color = Ink3, fontSize = 10.sp, letterSpacing = 0.3.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/**
 * Text whose characters roll vertically when they change, like a mechanical odometer.
 * Screen readers and UI tests still see the whole string as one piece of text.
 */
@Composable
fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Row(modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }) {
        text.forEachIndexed { i, ch ->
            // keyed from the right, so units digits stay units digits when the number grows
            key(text.length - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val up = (targetState.digitToIntOrNull() ?: 0) >= (initialState.digitToIntOrNull() ?: 0)
                        (slideInVertically(Motion.glide()) { h -> if (up) h / 2 else -h / 2 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
                            (slideOutVertically(Motion.glide()) { h -> if (up) -h / 2 else h / 2 } + fadeOut(tween(Motion.SHORT))) using
                            SizeTransform(clip = false)
                    },
                    label = "roll",
                ) { c -> Text(c.toString(), style = style) }
            }
        }
    }
}

/** A big light number with a small unit after it. The number rolls when it changes. */
@Composable
fun Metric(value: String, unit: String = "", size: TextUnit = 24.sp, color: Color = Ink) {
    Row(verticalAlignment = Alignment.Bottom) {
        RollingText(value, TextStyle(fontFamily = Body, fontSize = size, fontWeight = FontWeight(250), color = color,
            fontFeatureSettings = TABULAR, lineHeight = size))
        if (unit.isNotEmpty()) Text(" $unit", fontSize = 12.sp, color = Ink2, fontFamily = Body,
            modifier = Modifier.padding(bottom = (size.value * 0.14f).dp))
    }
}

/**
 * The main surface: a smoked-glass panel. Lighter at its top-left edge, a bright hairline along
 * the top like a bevel, and a soft deep shadow under it so it floats above the page.
 * When it can be tapped it springs down on press with a champagne ripple, and its edge warms
 * to champagne under a mouse or trackpad pointer (hover). Cards without [onClick] stay still.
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
    val tappable = onClick != null
    val pressed by src.collectIsPressedAsState()
    val hovered by src.collectIsHoveredAsState()
    val hot = tappable && (pressed || hovered)
    val scale by animateFloatAsState(if (tappable && pressed) 0.985f else 1f, Motion.press(), label = "cardScale")
    val lift by animateDpAsState(if (tappable && hovered) (-2).dp else 0.dp, Motion.glide(), label = "cardLift")
    val edge by animateColorAsState(if (hot) Ice.copy(alpha = 0.45f) else accent ?: Line, Motion.glide(), label = "cardEdge")
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift.toPx() }
            .drawBehind {
                // deep soft shadow under the panel
                drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)), startY = size.height * 0.4f, endY = size.height + 18.dp.toPx()),
                    topLeft = Offset(8.dp.toPx(), 10.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width - 16.dp.toPx(), size.height + 6.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()))
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.085f), Color.White.copy(alpha = 0.025f), Color.White.copy(alpha = 0.04f)),
                start = Offset.Zero, end = Offset(900f, 1300f)))
            .background(Card.copy(alpha = 0.55f))
            .border(1.dp, Brush.verticalGradient(listOf(if (accent != null || hot) edge else LineHi, edge)), shape)
            .then(
                if (onClick != null) Modifier.clickable(interactionSource = src, indication = ripple(color = Ice), role = Role.Button, onClick = onClick)
                else Modifier,
            )
            .padding(horizontal = padding + 2.dp, vertical = padding),
        content = content,
    )
}

/** Old name used by a few panes. */
@Composable
fun Section(modifier: Modifier = Modifier, content: @Composable () -> Unit) = LuxCard(modifier) { content() }

/**
 * Pill button. Primary: brushed champagne with dark text, a soft gold glow and a slow sheen
 * of light that crosses it every few seconds. Secondary: a smoked capsule with a hairline edge.
 * Springs on press with a ripple and a light haptic tick; brightens under a hover pointer.
 * At least 48 dp tall so it's an easy target.
 */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val hovered by src.collectIsHoveredAsState()
    val haptic = LocalHapticFeedback.current
    val hot = enabled && (pressed || hovered)
    val scale by animateFloatAsState(if (enabled && pressed) 0.97f else 1f, Motion.press(), label = "pillScale")
    val edge by animateColorAsState(if (hot) Ice.copy(alpha = 0.6f) else Outline, Motion.glide(), label = "pillEdge")
    val sheen = if (primary && enabled) {
        val t = rememberInfiniteTransition(label = "sheen")
        t.animateFloat(-0.6f, 1.8f, infiniteRepeatable(tween(3600, easing = Motion.Emphasized), RepeatMode.Restart), label = "sheenX").value
    } else -1f
    val ink = when { !enabled -> Ink3; primary -> OnGold; else -> Ink }
    val shape = CircleShape
    Box(
        modifier
            .defaultMinSize(minHeight = 50.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                // a soft gold glow pooled under the button
                if (primary && enabled) {
                    val glowH = size.height * 0.9f
                    withTransform({ scale(1f, glowH / size.width, pivot = Offset(size.width / 2, size.height * 0.75f)) }) {
                        drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = if (hot) 0.32f else 0.2f), Color.Transparent),
                            center = Offset(size.width / 2, size.height * 0.75f), radius = size.width * 0.5f),
                            radius = size.width * 0.5f, center = Offset(size.width / 2, size.height * 0.75f))
                    }
                }
            }
            .clip(shape)
            .then(
                when {
                    !enabled -> Modifier.background(Card, shape)
                    primary -> Modifier.background(GoldBrush, shape).drawBehind {
                        if (hot) drawRect(Color.White.copy(alpha = 0.12f))
                        val x = sheen * size.width
                        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent),
                            start = Offset(x - size.width * 0.2f, 0f), end = Offset(x + size.width * 0.05f, size.height)))
                    }
                    else -> Modifier.background(if (hot) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.04f), shape).border(1.dp, edge, shape)
                },
            )
            .clickable(
                interactionSource = src, indication = ripple(color = if (primary) Color.White else Ice), enabled = enabled, role = Role.Button,
            ) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 18.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = if (primary || !enabled) ink else Ice, modifier = Modifier.size(17.dp))
            Text(text, fontSize = 14.5.sp, textAlign = TextAlign.Center, fontWeight = FontWeight(500), color = ink, maxLines = 1)
        }
    }
}

/** A quiet text action (e.g. "Clear alerts"), ice coloured, with ripple and hover. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = Ice, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Text(
        text, color = if (!enabled) Ink3 else if (hovered) IceLight else color, fontSize = 12.sp, fontWeight = FontWeight(500), letterSpacing = 0.3.sp,
        modifier = modifier
            .clip(CircleShape)
            .clickable(interactionSource = src, indication = ripple(color = Ice), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
    )
}

/** Selectable chip: hairline at rest, ice-tinted with a check when chosen. Never truncates its label. */
@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val fill by animateColorAsState(if (selected) Ice.copy(alpha = 0.16f) else if (hovered) CardPressed else Color.Transparent, Motion.glide(), label = "chipFill")
    val edge by animateColorAsState(if (selected) Ice.copy(alpha = 0.6f) else if (hovered) Outline else Line, Motion.glide(), label = "chipEdge")
    Row(
        Modifier
            .clip(CircleShape)
            .background(fill, CircleShape)
            .border(1.dp, edge, CircleShape)
            .selectable(selected, interactionSource = src, indication = ripple(color = Ice), role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(selected, enter = expandHorizontally(Motion.glide()) + fadeIn(), exit = shrinkHorizontally(Motion.glide()) + fadeOut()) {
            Icon(Icons.Filled.Check, null, tint = IceLight, modifier = Modifier.padding(end = 6.dp).size(14.dp))
        }
        Text(text, color = if (selected) IceLight else Ink2, fontSize = 12.sp, fontWeight = FontWeight(if (selected) 500 else 400), maxLines = 1, softWrap = false)
    }
}

/** Chips that wrap onto new lines instead of scrolling off the edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

/** Round icon button with a soft halo on hover and press. */
@Composable
fun RoundIconButton(icon: ImageVector, description: String, modifier: Modifier = Modifier, tint: Color = Ice, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val hovered by src.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, Motion.press(), label = "iconScale")
    val halo by animateColorAsState(
        when { filled && enabled -> if (pressed || hovered) IceLight else Ice; pressed || hovered -> Ice.copy(alpha = 0.14f); else -> Color.Transparent },
        Motion.glide(), label = "iconHalo")
    Box(
        modifier
            .size(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (!enabled && filled) Line else halo, CircleShape)
            .clickable(interactionSource = src, indication = ripple(color = if (filled) Bg else Ice), enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = when { !enabled -> Ink3; filled -> OnGold; else -> tint }, modifier = Modifier.size(22.dp))
    }
}

/** Back arrow and a wide title, for sub-pages. */
@Composable
fun BackHeader(title: String, back: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        RoundIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = back)
        Spacer(Modifier.width(6.dp))
        Text(title, fontFamily = Body, fontSize = 20.sp, fontWeight = FontWeight(400), color = Ink, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Three ice dots breathing in turn, with a label: "thinking" for AI calls and scans. */
@Composable
fun ThinkingDots(text: String, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "thinking")
    Row(modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val a by t.animateFloat(
                0.2f, 1f,
                infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse, StartOffset(i * 170)),
                label = "dot$i",
            )
            Box(Modifier.padding(end = 5.dp).size(6.dp).graphicsLayer { scaleX = 0.7f + a * 0.3f; scaleY = 0.7f + a * 0.3f }.alpha(a).background(Ice, CircleShape))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, color = Ink2, fontSize = 12.sp, letterSpacing = 0.3.sp)
    }
}

/** Champagne-tinted round badge holding an icon, with a faint glow, for tool tiles and list rows. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color = Ice, size: Dp = 40.dp) {
    Box(
        Modifier.size(size)
            .drawBehind { drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.22f), Color.Transparent)), radius = this.size.minDimension * 0.85f) }
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.20f), tint.copy(alpha = 0.05f))), CircleShape)
            .border(1.dp, tint.copy(alpha = 0.28f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (tint == Ice) IceLight else tint, modifier = Modifier.size(size * 0.48f)) }
}

/** Small note under a section: muted, for disclaimers and hints. */
@Composable
fun Footnote(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 11.sp, color = Ink3, lineHeight = 16.sp, modifier = modifier)
}

/** Error line with a red dot, used after failed AI calls and scans. */
@Composable
fun ErrorLine(text: String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 5.dp).size(6.dp).background(Bad, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(text, color = Bad, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
fun Hairline() = Box(Modifier.fillMaxWidth().height(1.dp).background(Divider))

/**
 * Staggered entrance: fades, rises and settles into place once, the first time the screen shows.
 * [index] sets the delay so blocks arrive one after another.
 */
@Composable
fun Reveal(index: Int, content: @Composable () -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = fadeIn(tween(Motion.LONG, delayMillis = index * 70, easing = LinearEasing)) +
            slideInVertically(tween(Motion.LONG + 120, delayMillis = index * 70, easing = Motion.Decelerate)) { it / 6 } +
            scaleIn(tween(Motion.LONG + 120, delayMillis = index * 70, easing = Motion.Decelerate), initialScale = 0.985f),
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
        title = { Text(title, color = Ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(hint, fontSize = 13.sp, color = Ink2, lineHeight = 19.sp)
                if (devices.isEmpty()) Text("\nNo paired devices. Pair it in Android Bluetooth settings first.", color = Ink)
                devices.forEach { d ->
                    LuxCard(onClick = { onPick(d) }, padding = 12.dp) {
                        Text(d.name, color = Ink, fontSize = 14.sp)
                        Text(d.address, color = Ink2, fontSize = 11.sp, style = TextStyle(fontFeatureSettings = TABULAR))
                    }
                }
            }
        },
        confirmButton = { TextButton(shape = RoundedCornerShape(8.dp), onClick = onDismiss) { Text("Cancel", color = Ice) } },
    )
}
