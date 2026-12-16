package com.sarish.seltosconnect.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

// ---------------------------------------------------------------------------
// Car hero: the owner's own photo of their black Seltos
// ---------------------------------------------------------------------------

private fun carFile(c: Context) = File(c.filesDir, "car.jpg")

private fun loadCar(c: Context): ImageBitmap? {
    val f = carFile(c)
    if (!f.exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, o)
    var s = 1
    while (o.outWidth / (s * 2) >= 1400) s *= 2
    return BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
}

private fun saveCar(c: Context, uri: Uri) {
    c.contentResolver.openInputStream(uri)?.use { input -> carFile(c).outputStream().use { input.copyTo(it) } }
}

/**
 * Shows the owner's car photo with a soft ice glow behind it and a fade into the page.
 * Tap the empty frame to add a photo; long-press the photo to change it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CarHero(caption: String?, height: Dp = 200.dp) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var bmp by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(version) { bmp = withContext(Dispatchers.IO) { loadCar(ctx) } }
    val shown by animateFloatAsState(if (bmp != null) 1f else 0f, tween(900), label = "carFade")

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try { saveCar(ctx, uri); version++ } catch (_: Exception) { }
        }
    }
    val pick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val image = bmp
        if (image != null) {
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(height).clip(RoundedCornerShape(20.dp))
                    .combinedClickable(onClick = {}, onLongClick = pick)
                    .drawBehind {
                        drawRect(Brush.radialGradient(listOf(Ice.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width / 2, size.height * 0.75f), radius = size.width * 0.6f))
                    },
            ) {
                Image(image, contentDescription = "Your Seltos", contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(shown))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Bg.copy(alpha = 0.85f)))))
            }
        } else {
            // No photo yet: show the studio render, with a small chip to add your own photo
            Box(Modifier.fillMaxWidth().height(height)) {
                StudioCar(Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.TopEnd).padding(end = 16.dp).size(40.dp).clip(CircleShape)
                        .combinedClickable(onClick = pick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = "Use your own car photo", tint = Ink3, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (caption != null) Text(caption, color = Ink2, fontSize = 11.sp, letterSpacing = 0.6.sp,
            modifier = Modifier.align(Alignment.End))
    }
}

// ---------------------------------------------------------------------------
// Gauges
// ---------------------------------------------------------------------------

/**
 * 270° instrument ring that glides to new values: an ice sweep with a soft glow under it,
 * fine tick marks around the dial, and a bright needle tip at the current value.
 */
@Composable
fun RingGauge(value: Float, max: Float, label: String, display: String, size: Dp = 112.dp, warnAt: Float? = null) {
    val target = (value / max).coerceIn(0f, 1f)
    val frac by animateFloatAsState(target, tween(700, easing = Motion.Emphasized), label = "ring")
    val warn = warnAt != null && value >= warnAt
    val hi by animateColorAsState(if (warn) Bad else IceLight, tween(Motion.MEDIUM), label = "ringHi")
    val lo by animateColorAsState(if (warn) Bad else IceDeep, tween(Motion.MEDIUM), label = "ringLo")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 5.dp.toPx()
            val inset = 9.dp.toPx()
            val d = this.size.minDimension - inset * 2
            val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            val c = Offset(this.size.width / 2, this.size.height / 2)
            // ticks
            val rOut = this.size.minDimension / 2 - 1.dp.toPx()
            for (i in 0..27) {
                val ang = Math.toRadians((135.0 + i * 10.0))
                val major = i % 3 == 0
                val rIn = rOut - (if (major) 4.dp else 2.dp).toPx()
                drawLine(
                    if (i / 27f <= frac) Ice.copy(alpha = 0.55f) else Outline.copy(alpha = 0.6f),
                    Offset(c.x + rIn * cos(ang).toFloat(), c.y + rIn * sin(ang).toFloat()),
                    Offset(c.x + rOut * cos(ang).toFloat(), c.y + rOut * sin(ang).toFloat()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            drawArc(Divider, 135f, 270f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            if (frac > 0.001f) {
                // the sweep gradient starts at 3 o'clock, so turn the canvas to start it where the dial starts
                val sweep = Brush.sweepGradient(0f to lo, (0.75f * frac).coerceAtLeast(0.01f) to hi, 0.9f to hi, 1f to lo, center = c)
                drawArc(hi.copy(alpha = 0.16f), 135f, 270f * frac, false, tl, Size(d, d), style = Stroke(sw * 3.2f, cap = StrokeCap.Round))
                rotate(135f, pivot = c) { drawArc(sweep, 0f, 270f * frac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round)) }
                val ang = Math.toRadians(135.0 + 270.0 * frac)
                val tip = Offset(c.x + d / 2 * cos(ang).toFloat(), c.y + d / 2 * sin(ang).toFloat())
                drawCircle(hi.copy(alpha = 0.3f), sw * 1.4f, tip)
                drawCircle(Ink, sw * 0.45f, tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RollingText(display, TextStyle(color = Ink, fontSize = 19.sp, fontWeight = FontWeight(300), fontFamily = Body, fontFeatureSettings = TABULAR))
            Text(label.uppercase(), color = Ink2, fontSize = 9.sp, letterSpacing = 2.sp)
        }
    }
}

/**
 * The health score as a large instrument: a lacquered dial with fine ticks around it and a
 * champagne ring that draws itself in with a soft glow, the score in thin gold numerals.
 * Amber or red instead of gold when the score is low.
 */
@Composable
fun ScoreRing(score: Int?, size: Dp = 132.dp, caption: String = "OF 100") {
    val frac by animateFloatAsState((score ?: 0) / 100f, tween(1600, easing = Motion.Emphasized), label = "score")
    val col = when { score == null -> Ink3; score >= 80 -> Ice; score >= 60 -> Warn; else -> Bad }
    val shown by animateIntAsState(score ?: 0, tween(1600, easing = Motion.Emphasized), label = "scoreCount")
    val big = size >= 180.dp
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = (if (big) 8.dp else 4.dp).toPx()
            val inset = (if (big) 16.dp else 10.dp).toPx()
            val d = this.size.minDimension - inset * 2
            val tl = Offset(inset, inset)
            val c = Offset(this.size.width / 2, this.size.height / 2)
            // warm halo behind the dial
            if (big) drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.22f), Color.Transparent), center = c, radius = this.size.minDimension * 0.75f),
                radius = this.size.minDimension * 0.75f, center = c)
            val rOut = this.size.minDimension / 2 - 1.dp.toPx()
            for (i in 0 until 60) {
                val ang = Math.toRadians(-90.0 + i * 6.0)
                val rIn = rOut - (if (i % 5 == 0) 5.dp else 2.5.dp).toPx()
                drawLine(
                    if (i / 60f < frac) col.copy(alpha = 0.55f) else Ink.copy(alpha = if (i % 5 == 0) 0.3f else 0.12f),
                    Offset(c.x + rIn * cos(ang).toFloat(), c.y + rIn * sin(ang).toFloat()),
                    Offset(c.x + rOut * cos(ang).toFloat(), c.y + rOut * sin(ang).toFloat()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            // the lacquered face inside the ring
            if (big) {
                val face = d / 2 - sw * 2.2f
                drawCircle(Color.Black.copy(alpha = 0.6f), face + 3.dp.toPx(), Offset(c.x, c.y + 8.dp.toPx()))
                drawCircle(Brush.linearGradient(listOf(Color(0xFF2A2620), Color(0xFF121214), Color(0xFF0D0D0F)),
                    start = Offset(c.x - face, c.y - face), end = Offset(c.x + face, c.y + face)), face, c)
                drawCircle(Color.White.copy(alpha = 0.07f), face, c, style = Stroke(1.dp.toPx()))
            }
            drawArc(Color.White.copy(alpha = 0.06f), -90f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            if (frac > 0.001f) {
                drawArc(col.copy(alpha = 0.22f), -90f, 360f * frac, false, tl, Size(d, d), style = Stroke(sw * 3.2f, cap = StrokeCap.Round))
                rotate(-90f, pivot = c) {
                    drawArc(
                        Brush.sweepGradient(0f to col.copy(alpha = 0.55f), (frac * 0.6f).coerceAtLeast(0.01f) to col,
                            frac.coerceAtLeast(0.02f) to (if (col == Ice) IceLight else col), 1f to col, center = c),
                        0f, 360f * frac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round),
                    )
                }
                val ang = Math.toRadians(-90.0 + 360.0 * frac)
                val tip = Offset(c.x + d / 2 * cos(ang).toFloat(), c.y + d / 2 * sin(ang).toFloat())
                drawCircle(col.copy(alpha = 0.35f), sw * 1.3f, tip)
                drawCircle(Ink, sw * 0.42f, tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (score == null) "--" else shown.toString(), fontSize = if (big) 68.sp else 36.sp, fontWeight = FontWeight(200),
                style = TextStyle(fontFeatureSettings = TABULAR, brush = if (col == Ice) GoldText else Brush.verticalGradient(listOf(Ink, col)),
                    lineHeight = if (big) 70.sp else 38.sp))
            Text(caption, color = Ink2, fontSize = if (big) 9.5.sp else 8.sp, letterSpacing = 2.sp)
        }
    }
}

/**
 * A small 270° gauge for a glass panel: a champagne (or given colour) arc that draws in with a
 * soft glow, around whatever [content] sits in the middle (a number or an icon).
 */
@Composable
fun ArcGauge(fraction: Float?, modifier: Modifier = Modifier, size: Dp = 62.dp, color: Color = Ice, content: @Composable () -> Unit) {
    val f by animateFloatAsState((fraction ?: 0f).coerceIn(0f, 1f), tween(1400, delayMillis = 200, easing = Motion.Emphasized), label = "arc")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 4.dp.toPx()
            val d = this.size.minDimension - sw * 2
            val tl = Offset(sw, sw)
            drawArc(Color.White.copy(alpha = 0.07f), 135f, 270f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            if (fraction != null && f > 0.001f) {
                val c = Offset(this.size.width / 2, this.size.height / 2)
                drawArc(color.copy(alpha = 0.2f), 135f, 270f * f, false, tl, Size(d, d), style = Stroke(sw * 2.6f, cap = StrokeCap.Round))
                rotate(135f, pivot = c) {
                    drawArc(Brush.sweepGradient(0f to color.copy(alpha = 0.45f), (0.75f * f).coerceAtLeast(0.01f) to lerp(color, Color.White, 0.35f), 1f to color, center = c),
                        0f, 270f * f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
                }
            }
        }
        content()
    }
}

/** A status dot that breathes slowly, with a soft halo, for "connected" / "recording" states. */
@Composable
fun PulseDot(color: Color, on: Boolean) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "pulseA")
    Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(12.dp).graphicsLayer { scaleX = 0.6f + a * 0.4f; scaleY = 0.6f + a * 0.4f }.alpha((1f - a) * 0.5f).background(color, CircleShape))
        Box(Modifier.size(7.dp).alpha(if (on) 0.55f + a * 0.45f else 1f).background(color, CircleShape))
    }
}

/** Small glassy chip with a status dot and tracked label; its colours cross-fade as the state changes. */
@Composable
fun StatusChip(text: String, dot: Color, pulsing: Boolean = false) {
    val edge by animateColorAsState(dot.copy(alpha = 0.35f), tween(Motion.MEDIUM), label = "chipEdge")
    Row(
        Modifier
            .background(Brush.verticalGradient(listOf(CardTop, Card)), CircleShape)
            .border(1.dp, edge, CircleShape)
            .padding(start = 10.dp, end = 13.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PulseDot(dot, pulsing)
        Text(text.uppercase(), color = IceLight, fontSize = 9.sp, letterSpacing = 2.sp, fontWeight = FontWeight(500))
    }
}

/** Thin progress bar with an ice gradient and a lit tip. */
@Composable
fun ProgressLine(fraction: Float, color: Color = Ice) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(1100, easing = Motion.Emphasized), label = "progress")
    Box(Modifier.fillMaxWidth().height(4.dp).background(Divider, CircleShape)) {
        Box(Modifier.fillMaxWidth(f).height(4.dp).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.45f), color)), CircleShape))
    }
}

/** Decorative map tile with a dashed route to the parked car. */
@Composable
fun MiniMap(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "map")
    val r by t.animateFloat(8f, 22f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "ripple")
    val a by t.animateFloat(0.5f, 0f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "rippleA")
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1C1A17), Color(0xFF0F0F10))))
        val road = Color(0xFF262420)
        listOf(
            Offset(0f, h * 0.27f) to Offset(w, h * 0.38f), Offset(0f, h * 0.75f) to Offset(w, h * 0.64f),
            Offset(w * 0.2f, 0f) to Offset(w * 0.28f, h), Offset(w * 0.62f, 0f) to Offset(w * 0.55f, h),
        ).forEach { (s, e) -> drawLine(road, s, e, strokeWidth = 18f); drawLine(Color(0xFF34312B), s, e, strokeWidth = 1.5f) }
        val you = Offset(w * 0.18f, h * 0.92f); val car = Offset(w * 0.58f, h * 0.45f)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(you.x, you.y); quadraticTo(w * 0.4f, h * 0.8f, w * 0.44f, h * 0.62f); quadraticTo(w * 0.5f, h * 0.48f, car.x, car.y)
        }
        drawPath(path, Ice, style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 12f))))
        drawCircle(Ink, 6f, you)
        drawCircle(Ice.copy(alpha = a), r.dp.toPx(), car)
        drawCircle(Ice, 7.dp.toPx() / 1.2f, car)
    }
}

/**
 * A trip's route drawn to scale, without map tiles (no network, nothing leaves the phone):
 * the line, a start dot, the end in ice, and its stops as amber dots.
 */
@Composable
fun RouteSketch(
    points: List<com.sarish.seltosconnect.location.RoutePoint>,
    stops: List<com.sarish.seltosconnect.location.Stop>,
    modifier: Modifier = Modifier,
    background: Color = Bg,
) {
    Canvas(modifier) {
        drawRect(background)
        if (points.size < 2) return@Canvas
        val pr = com.sarish.seltosconnect.location.RouteProjection(points, size.width, size.height, 14.dp.toPx())
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(pr.x(points[0].lon), pr.y(points[0].lat))
            points.drop(1).forEach { lineTo(pr.x(it.lon), pr.y(it.lat)) }
        }
        drawPath(path, Ice.copy(alpha = 0.22f), style = Stroke(9.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Ice, style = Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        stops.forEach { drawCircle(Warn, 4.dp.toPx(), Offset(pr.x(it.lon), pr.y(it.lat))) }
        drawCircle(Ink, 4.dp.toPx(), Offset(pr.x(points.first().lon), pr.y(points.first().lat)))
        drawCircle(Ice, 6.dp.toPx(), Offset(pr.x(points.last().lon), pr.y(points.last().lat)))
        drawCircle(Bg, 2.5.dp.toPx(), Offset(pr.x(points.last().lon), pr.y(points.last().lat)))
    }
}

// ---------------------------------------------------------------------------
// The owner's car photo, staged like a studio shot
// ---------------------------------------------------------------------------

/**
 * The owner's own side-view photo of their black Seltos (res/drawable-nodpi/seltos_side.webp,
 * background already cut out), staged on the dark page: a soft backdrop light so the black paint
 * separates from the page, a light pool and contact shadow on the floor, a faint mirror reflection,
 * a glide-in the first time it shows and a slow band of light across the paint.
 */
@Composable
fun StudioCar(modifier: Modifier = Modifier) {
    val car = ImageBitmap.imageResource(com.sarish.seltosconnect.R.drawable.seltos_side)
    val t = rememberInfiniteTransition(label = "studioCar")
    val sweep by t.animateFloat(-0.5f, 1.5f, infiniteRepeatable(tween(6500, easing = LinearEasing), RepeatMode.Restart), label = "carSweep")
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(1100, easing = Motion.Decelerate)) }
    Canvas(modifier.clipToBounds().semantics { contentDescription = "Your Seltos" }) {
        val e = enter.value
        val w = minOf(size.width * 0.94f, size.height * 0.62f * car.width / car.height)
        val h = w * car.height / car.width
        val left = (size.width - w) / 2 + (1f - e) * size.width * 0.05f
        val top = size.height * 0.72f - h
        val floorY = top + h * 0.985f
        val cx = left + w / 2

        // a spotlight falling from above, and a warm backdrop light so black paint reads against the dark page
        withTransform({ scale(0.45f, 1f, pivot = Offset(cx, 0f)) }) {
            drawCircle(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.10f * e), Bloom.copy(alpha = 0.03f * e), Color.Transparent),
                center = Offset(cx, top * 0.4f), radius = floorY), floorY, Offset(cx, top * 0.4f))
        }
        drawOval(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.22f * e), Bloom.copy(alpha = 0.06f * e), Color.Transparent), center = Offset(cx, top + h * 0.6f), radius = w * 0.66f),
            topLeft = Offset(cx - w * 0.72f, top - h * 0.35f), size = Size(w * 1.44f, h * 1.6f))
        // light pool on the floor
        drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.09f * e), Color.Transparent), center = Offset(cx, floorY), radius = w * 0.55f),
            topLeft = Offset(cx - w * 0.62f, floorY - h * 0.16f), size = Size(w * 1.24f, h * 0.32f))
        // faint mirror reflection that fades to nothing, kept inside the hero's bounds
        val reflEnd = minOf(size.height, floorY + h * 0.42f)
        if (reflEnd > floorY + 1f) {
            val band = Rect(0f, floorY, size.width, reflEnd)
            drawIntoCanvas { it.saveLayer(band, Paint()) }
            clipRect(band.left, band.top, band.right, band.bottom) {
                withTransform({ scale(1f, -1f, pivot = Offset(0f, floorY)) }) {
                    drawImage(car, dstOffset = IntOffset(left.toInt(), (floorY - h).toInt()), dstSize = IntSize(w.toInt(), h.toInt()),
                        alpha = 0.14f * e, filterQuality = FilterQuality.Medium)
                }
                drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = floorY, endY = reflEnd),
                    topLeft = band.topLeft, size = band.size, blendMode = BlendMode.DstIn)
            }
            drawIntoCanvas { it.restore() }
        }
        // a thin champagne line of light along the floor
        drawOval(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.7f * e), Color.Transparent), center = Offset(cx, floorY + h * 0.03f), radius = w * 0.4f),
            topLeft = Offset(cx - w * 0.4f, floorY + h * 0.02f), size = Size(w * 0.8f, h * 0.02f))
        // contact shadow under the tyres
        drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.85f * e), Color.Transparent), center = Offset(cx, floorY), radius = w * 0.5f),
            topLeft = Offset(left + w * 0.02f, floorY - h * 0.035f), size = Size(w * 0.96f, h * 0.07f))

        // the car, with a slow band of light across the paint (drawn only where the car is)
        val dst = Rect(left, top, left + w, top + h)
        drawIntoCanvas { it.saveLayer(dst, Paint()) }
        drawImage(car, dstOffset = IntOffset(left.toInt(), top.toInt()), dstSize = IntSize(w.toInt(), h.toInt()), alpha = e, filterQuality = FilterQuality.High)
        val bx = left + sweep * w
        drawRect(Brush.linearGradient(listOf(Color.Transparent, Color(0xFFFFF4DC).copy(alpha = 0.2f), Color.Transparent),
            start = Offset(bx - w * 0.12f, top), end = Offset(bx + w * 0.04f, top + h)),
            topLeft = dst.topLeft, size = dst.size, blendMode = BlendMode.SrcAtop)
        drawIntoCanvas { it.restore() }
    }
}

// ---------------------------------------------------------------------------
// Car artwork (original, drawn in code: a compact SUV in a studio)
// ---------------------------------------------------------------------------

/**
 * Side view of a compact SUV on a studio floor: lavender-silver metallic body, dark glass,
 * LED light strips, five-spoke wheels, a floor reflection and shadow. A soft band of light
 * sweeps slowly across the paint, and the car glides in the first time it shows.
 * Original artwork drawn from paths, not a photo or anyone's logo.
 */
@Composable
fun CarRender(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "studio")
    val sweep by t.animateFloat(-0.4f, 1.4f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "sweep")
    val glow by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse), label = "led")
    val enter = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(1100, easing = Motion.Decelerate)) }
    Canvas(modifier) {
        // Fit a 1 : 0.42 car box into the canvas, centred, leaving room for the floor
        val u = minOf(size.width * 0.94f, size.height / 0.47f)
        val ox = (size.width - u) / 2 + (1f - enter.value) * u * 0.08f
        val oy = (size.height - u * 0.42f) / 2 + u * 0.01f
        fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        val fade = enter.value

        // floor: glow pool and contact shadow
        val floorY = oy + 0.386f * u
        drawOval(Brush.radialGradient(listOf(Bloom.copy(alpha = 0.30f * fade), Color.Transparent), center = Offset(ox + 0.5f * u, floorY), radius = 0.6f * u),
            topLeft = Offset(ox - 0.05f * u, floorY - 0.09f * u), size = Size(1.1f * u, 0.18f * u))
        drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.75f * fade), Color.Transparent), center = Offset(ox + 0.5f * u, floorY), radius = 0.48f * u),
            topLeft = Offset(ox + 0.02f * u, floorY - 0.03f * u), size = Size(0.96f * u, 0.06f * u))

        val R = 0.08f * u
        val cyW = oy + 0.306f * u
        val fx = 0.77f; val rx = 0.235f
        val arch = 1.17f * R
        val sill = 0.335f

        val body = Path().apply {
            moveTo(p(0.05f, 0.325f).x, p(0.05f, 0.325f).y)
            cubicTo(p(0.03f, 0.30f).x, p(0.03f, 0.30f).y, p(0.03f, 0.22f).x, p(0.03f, 0.22f).y, p(0.04f, 0.17f).x, p(0.04f, 0.17f).y)
            cubicTo(p(0.05f, 0.125f).x, p(0.05f, 0.125f).y, p(0.085f, 0.082f).x, p(0.085f, 0.082f).y, p(0.165f, 0.064f).x, p(0.165f, 0.064f).y)
            cubicTo(p(0.30f, 0.050f).x, p(0.30f, 0.050f).y, p(0.48f, 0.048f).x, p(0.48f, 0.048f).y, p(0.565f, 0.056f).x, p(0.565f, 0.056f).y)
            cubicTo(p(0.61f, 0.075f).x, p(0.61f, 0.075f).y, p(0.66f, 0.13f).x, p(0.66f, 0.13f).y, p(0.71f, 0.165f).x, p(0.71f, 0.165f).y)
            cubicTo(p(0.80f, 0.175f).x, p(0.80f, 0.175f).y, p(0.89f, 0.185f).x, p(0.89f, 0.185f).y, p(0.935f, 0.205f).x, p(0.935f, 0.205f).y)
            cubicTo(p(0.965f, 0.22f).x, p(0.965f, 0.22f).y, p(0.97f, 0.27f).x, p(0.97f, 0.27f).y, p(0.965f, 0.305f).x, p(0.965f, 0.305f).y)
            lineTo(p(0.945f, 0.335f).x, p(0.945f, 0.335f).y)
            lineTo(ox + fx * u + arch, oy + sill * u)
            arcTo(Rect(Offset(ox + fx * u, cyW), arch), 17f, -214f, false)
            lineTo(ox + rx * u + arch, oy + sill * u)
            arcTo(Rect(Offset(ox + rx * u, cyW), arch), 17f, -214f, false)
            close()
        }
        // reflection of the body on the floor
        withTransform({ scale(1f, -0.35f, pivot = Offset(0f, floorY)) }) {
            drawPath(body, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f * fade), Color.Transparent), startY = floorY, endY = oy))
        }
        // paint: lavender silver metallic
        drawPath(body, Brush.verticalGradient(
            0f to Color(0xFFFAFAFA), 0.30f to Color(0xFFDCDDE0), 0.55f to Color(0xFF9A9DA5), 1f to Color(0xFF3A3D44),
            startY = oy + 0.05f * u, endY = oy + 0.34f * u), alpha = fade)
        clipPath(body) {
            // dark lower cladding and sill
            drawRect(Color(0xFF1A1C21), topLeft = Offset(ox, oy + 0.292f * u), size = Size(u, 0.06f * u), alpha = fade)
            // moving studio light across the paint
            val bx = ox + sweep * u
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                start = Offset(bx - 0.12f * u, oy), end = Offset(bx + 0.02f * u, oy + 0.35f * u)), topLeft = Offset(ox, oy), size = Size(u, 0.42f * u))
            // shoulder crease highlight
            drawLine(Color.White.copy(alpha = 0.55f * fade), p(0.06f, 0.185f), p(0.93f, 0.215f), strokeWidth = 0.0035f * u)
            drawLine(Color.Black.copy(alpha = 0.25f * fade), p(0.08f, 0.255f), p(0.94f, 0.27f), strokeWidth = 0.003f * u)
        }
        // glasshouse
        val glass = Path().apply {
            moveTo(p(0.115f, 0.165f).x, p(0.115f, 0.165f).y)
            cubicTo(p(0.12f, 0.128f).x, p(0.12f, 0.128f).y, p(0.145f, 0.094f).x, p(0.145f, 0.094f).y, p(0.195f, 0.082f).x, p(0.195f, 0.082f).y)
            lineTo(p(0.545f, 0.072f).x, p(0.545f, 0.072f).y)
            cubicTo(p(0.585f, 0.085f).x, p(0.585f, 0.085f).y, p(0.63f, 0.13f).x, p(0.63f, 0.13f).y, p(0.665f, 0.168f).x, p(0.665f, 0.168f).y)
            close()
        }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF3B4352), Color(0xFF0B0C10)), startY = oy + 0.07f * u, endY = oy + 0.17f * u), alpha = fade)
        clipPath(glass) {
            drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
                start = p(0.30f, 0.06f), end = p(0.42f, 0.18f)), topLeft = Offset(ox, oy), size = Size(u, 0.2f * u))
            // pillars
            drawRect(Color(0xFF0A0B0E), topLeft = p(0.385f, 0.06f), size = Size(0.016f * u, 0.12f * u), alpha = fade)
            drawRect(Color(0xFF0A0B0E), topLeft = p(0.24f, 0.06f), size = Size(0.014f * u, 0.12f * u), alpha = fade)
        }
        // roof rails, mirror, door handles
        drawLine(Color(0xFF22252B).copy(alpha = fade), p(0.20f, 0.052f), p(0.52f, 0.045f), strokeWidth = 0.008f * u, cap = StrokeCap.Round)
        drawRoundRect(Color(0xFF22252B).copy(alpha = fade), topLeft = p(0.635f, 0.150f), size = Size(0.04f * u, 0.022f * u), cornerRadius = CornerRadius(0.01f * u))
        drawLine(Color.Black.copy(alpha = 0.35f * fade), p(0.335f, 0.205f), p(0.365f, 0.205f), strokeWidth = 0.006f * u, cap = StrokeCap.Round)
        drawLine(Color.Black.copy(alpha = 0.35f * fade), p(0.535f, 0.207f), p(0.565f, 0.207f), strokeWidth = 0.006f * u, cap = StrokeCap.Round)
        // LED head and tail lights, breathing softly
        drawLine(IceLight.copy(alpha = 0.35f * glow * fade), p(0.885f, 0.197f), p(0.955f, 0.222f), strokeWidth = 0.022f * u, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = fade), p(0.885f, 0.197f), p(0.955f, 0.222f), strokeWidth = 0.007f * u, cap = StrokeCap.Round)
        drawLine(Bad.copy(alpha = 0.4f * glow * fade), p(0.037f, 0.155f), p(0.075f, 0.150f), strokeWidth = 0.02f * u, cap = StrokeCap.Round)
        drawLine(Bad.copy(alpha = fade), p(0.037f, 0.155f), p(0.075f, 0.150f), strokeWidth = 0.007f * u, cap = StrokeCap.Round)
        // wheels
        listOf(fx, rx).forEach { wx ->
            val c = Offset(ox + wx * u, cyW)
            drawCircle(Color(0xFF070709).copy(alpha = fade), R, c)
            drawCircle(Color(0xFF1E2026).copy(alpha = fade), R * 0.96f, c, style = Stroke(R * 0.06f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE9E9EC), Color(0xFF8E9098), Color(0xFF35373E)), center = c, radius = R * 0.68f), R * 0.66f, c, alpha = fade)
            for (k in 0 until 5) {
                val a = Math.toRadians(k * 72.0 - 90.0)
                drawLine(Color(0xFF131418).copy(alpha = 0.75f * fade), c,
                    Offset(c.x + (R * 0.6f) * cos(a).toFloat(), c.y + (R * 0.6f) * sin(a).toFloat()), strokeWidth = R * 0.16f, cap = StrokeCap.Round)
            }
            drawCircle(Color(0xFFD9D9DD).copy(alpha = fade), R * 0.13f, c)
        }
    }
}

/** A point of interest on the top-down car: position as fractions of the car's box, and a status colour. */
data class CarSpot(val x: Float, val y: Float, val color: Color)

/**
 * Top-down outline of the car (nose at the top) with glowing status spots on it,
 * e.g. engine, battery, tyres and exhaust for the service plan.
 */
@Composable
fun CarTopView(spots: List<CarSpot>, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "spots")
    val pulse by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "spotPulse")
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val bw = w * 0.62f; val bh = h * 0.94f
        val l = (w - bw) / 2; val tp = (h - bh) / 2
        // tyres peeking out
        listOf(0.17f, 0.80f).forEach { ty ->
            listOf(l - bw * 0.05f, l + bw * 0.93f).forEach { tx ->
                drawRoundRect(Color(0xFF0A0B0E), topLeft = Offset(tx, tp + bh * ty), size = Size(bw * 0.12f, bh * 0.13f), cornerRadius = CornerRadius(bw * 0.04f))
            }
        }
        // body
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8A8D95), Color(0xFFF4F4F6), Color(0xFF8A8D95)), startX = l, endX = l + bw),
            topLeft = Offset(l, tp), size = Size(bw, bh), cornerRadius = CornerRadius(bw * 0.32f, bw * 0.38f))
        // windscreen, roof, rear glass
        drawRoundRect(Color(0xFF15171C), topLeft = Offset(l + bw * 0.12f, tp + bh * 0.26f), size = Size(bw * 0.76f, bh * 0.15f), cornerRadius = CornerRadius(bw * 0.12f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A2E37), Color(0xFF1C1F26))), topLeft = Offset(l + bw * 0.14f, tp + bh * 0.42f),
            size = Size(bw * 0.72f, bh * 0.30f), cornerRadius = CornerRadius(bw * 0.08f))
        drawRoundRect(Color(0xFF15171C), topLeft = Offset(l + bw * 0.15f, tp + bh * 0.74f), size = Size(bw * 0.70f, bh * 0.09f), cornerRadius = CornerRadius(bw * 0.1f))
        // mirrors
        drawRoundRect(Color(0xFFB4B6BD), topLeft = Offset(l - bw * 0.08f, tp + bh * 0.28f), size = Size(bw * 0.1f, bh * 0.035f), cornerRadius = CornerRadius(bw * 0.03f))
        drawRoundRect(Color(0xFFB4B6BD), topLeft = Offset(l + bw * 0.98f, tp + bh * 0.28f), size = Size(bw * 0.1f, bh * 0.035f), cornerRadius = CornerRadius(bw * 0.03f))
        // head and tail lights
        drawLine(Color.White, Offset(l + bw * 0.16f, tp + bh * 0.02f), Offset(l + bw * 0.36f, tp + bh * 0.03f), strokeWidth = bw * 0.03f, cap = StrokeCap.Round)
        drawLine(Color.White, Offset(l + bw * 0.84f, tp + bh * 0.02f), Offset(l + bw * 0.64f, tp + bh * 0.03f), strokeWidth = bw * 0.03f, cap = StrokeCap.Round)
        drawLine(Bad, Offset(l + bw * 0.14f, tp + bh * 0.985f), Offset(l + bw * 0.86f, tp + bh * 0.985f), strokeWidth = bw * 0.025f, cap = StrokeCap.Round)
        // status spots with an expanding ring
        spots.forEach { sp ->
            val c = Offset(l + bw * sp.x, tp + bh * sp.y)
            val r = bw * 0.07f
            drawCircle(sp.color.copy(alpha = (1f - pulse) * 0.6f), r * (1f + pulse * 1.6f), c, style = Stroke(bw * 0.012f))
            drawCircle(sp.color.copy(alpha = 0.3f), r * 1.4f, c)
            drawCircle(sp.color, r * 0.75f, c)
            drawCircle(Color.White.copy(alpha = 0.85f), r * 0.28f, c)
        }
    }
}

/**
 * The assistant's mark: a small gold orb with a slowly turning metallic rim and a halo that breathes.
 */
@Composable
fun GoldOrb(size: Dp = 56.dp) {
    val t = rememberInfiniteTransition(label = "orb")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "orbTurn")
    val breathe by t.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1600, easing = Motion.Emphasized), RepeatMode.Reverse), label = "orbHalo")
    Canvas(Modifier.size(size + 24.dp)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = size.toPx() / 2
        drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.45f * breathe), Color.Transparent), center = c, radius = r * 1.5f * breathe), r * 1.5f, c)
        rotate(turn, pivot = c) {
            drawCircle(Brush.sweepGradient(listOf(Color(0xFFF3E3C0), Color(0xFF8E7650), Color(0xFFE8D2A6), Color(0xFF4A3D2A), Color(0xFFF3E3C0)), center = c), r, c)
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3DA), Ice, Color(0xFF3C3121)), center = Offset(c.x - r * 0.3f, c.y - r * 0.4f), radius = r * 1.5f), r - 3.dp.toPx(), c)
    }
}
