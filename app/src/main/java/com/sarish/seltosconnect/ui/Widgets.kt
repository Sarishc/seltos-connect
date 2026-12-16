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
import androidx.compose.ui.graphics.drawscope.rotate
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
                Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(20.dp))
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
            Box(
                Modifier.fillMaxWidth().height(height)
                    .background(Brush.radialGradient(listOf(Ice.copy(alpha = 0.08f), Card), radius = 600f), RoundedCornerShape(20.dp))
                    .drawBehind {
                        drawRoundRect(Outline, style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))),
                            cornerRadius = CornerRadius(20.dp.toPx()))
                    }
                    .combinedClickable(onClick = pick),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, tint = Ice)
                    Text("Add a photo of your Seltos", color = Ink, fontSize = 13.sp)
                    Text("Side or three-quarter view works best", color = Ink2, fontSize = 11.sp)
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

/** Full-circle score ring, e.g. the health score out of 100: an ice sweep with a glow and fine ticks. */
@Composable
fun ScoreRing(score: Int?, size: Dp = 132.dp) {
    val frac by animateFloatAsState((score ?: 0) / 100f, tween(1400, easing = Motion.Emphasized), label = "score")
    val col = when { score == null -> Ink3; score >= 80 -> Ice; score >= 60 -> Warn; else -> Bad }
    val shown by animateIntAsState(score ?: 0, tween(1400, easing = Motion.Emphasized), label = "scoreCount")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 4.dp.toPx()
            val inset = 10.dp.toPx()
            val d = this.size.minDimension - inset * 2
            val tl = Offset(inset, inset)
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val rOut = this.size.minDimension / 2 - 1.dp.toPx()
            for (i in 0 until 60) {
                val ang = Math.toRadians(-90.0 + i * 6.0)
                val rIn = rOut - (if (i % 5 == 0) 4.dp else 2.dp).toPx()
                drawLine(
                    if (i / 60f < frac) col.copy(alpha = 0.5f) else Outline.copy(alpha = 0.45f),
                    Offset(c.x + rIn * cos(ang).toFloat(), c.y + rIn * sin(ang).toFloat()),
                    Offset(c.x + rOut * cos(ang).toFloat(), c.y + rOut * sin(ang).toFloat()),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            drawArc(Divider, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            if (frac > 0.001f) {
                drawArc(col.copy(alpha = 0.15f), -90f, 360f * frac, false, tl, Size(d, d), style = Stroke(sw * 3.5f, cap = StrokeCap.Round))
                rotate(-90f, pivot = c) {
                    drawArc(
                        Brush.sweepGradient(0f to col.copy(alpha = 0.5f), frac.coerceAtLeast(0.01f) to col, 1f to col, center = c),
                        0f, 360f * frac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (score == null) "--" else shown.toString(), color = Ink, fontSize = 36.sp, fontWeight = FontWeight(200),
                style = TextStyle(fontFeatureSettings = TABULAR))
            Text("OF 100", color = Ink2, fontSize = 8.sp, letterSpacing = 2.sp)
        }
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
        drawRect(Color(0xFF0D1116))
        val road = Color(0xFF161C25)
        listOf(
            Offset(0f, h * 0.27f) to Offset(w, h * 0.38f), Offset(0f, h * 0.75f) to Offset(w, h * 0.64f),
            Offset(w * 0.2f, 0f) to Offset(w * 0.28f, h), Offset(w * 0.62f, 0f) to Offset(w * 0.55f, h),
        ).forEach { (s, e) -> drawLine(road, s, e, strokeWidth = 18f); drawLine(Color(0xFF222A36), s, e, strokeWidth = 1.5f) }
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
) {
    Canvas(modifier) {
        drawRect(Bg)
        if (points.size < 2) return@Canvas
        val pr = com.sarish.seltosconnect.location.RouteProjection(points, size.width, size.height, 14.dp.toPx())
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(pr.x(points[0].lon), pr.y(points[0].lat))
            points.drop(1).forEach { lineTo(pr.x(it.lon), pr.y(it.lat)) }
        }
        drawPath(path, Ice.copy(alpha = 0.25f), style = Stroke(7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Ice, style = Stroke(2.5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        stops.forEach { drawCircle(Warn, 4.dp.toPx(), Offset(pr.x(it.lon), pr.y(it.lat))) }
        drawCircle(Ink, 4.dp.toPx(), Offset(pr.x(points.first().lon), pr.y(points.first().lat)))
        drawCircle(Ice, 6.dp.toPx(), Offset(pr.x(points.last().lon), pr.y(points.last().lat)))
        drawCircle(Bg, 2.5.dp.toPx(), Offset(pr.x(points.last().lon), pr.y(points.last().lat)))
    }
}
