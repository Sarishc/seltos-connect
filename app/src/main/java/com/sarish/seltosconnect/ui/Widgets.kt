package com.sarish.seltosconnect.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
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

/** 270° ring that glides to new values. */
@Composable
fun RingGauge(value: Float, max: Float, label: String, display: String, size: Dp = 96.dp, warnAt: Float? = null) {
    val target = (value / max).coerceIn(0f, 1f)
    val frac by animateFloatAsState(target, tween(600, easing = FastOutSlowInEasing), label = "ring")
    val col = if (warnAt != null && value >= warnAt) Bad else Ice
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 5.dp.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
            drawArc(Divider, 135f, 270f, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(col, 135f, 270f * frac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(display, color = Ink, fontSize = 18.sp, fontWeight = FontWeight(400))
            Text(label.uppercase(), color = Ink2, fontSize = 9.sp, letterSpacing = 2.sp)
        }
    }
}

/** Full-circle score ring, e.g. the health score out of 100. */
@Composable
fun ScoreRing(score: Int?, size: Dp = 120.dp) {
    val frac by animateFloatAsState((score ?: 0) / 100f, tween(1200, easing = FastOutSlowInEasing), label = "score")
    val col = when { score == null -> Ink3; score >= 80 -> Ice; score >= 60 -> Warn; else -> Bad }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 4.dp.toPx()
            val d = this.size.minDimension - sw
            val tl = Offset(sw / 2, sw / 2)
            drawArc(Divider, -90f, 360f, false, tl, Size(d, d), style = Stroke(sw))
            drawArc(col, -90f, 360f * frac, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score?.toString() ?: "--", color = Ink, fontSize = 32.sp, fontWeight = FontWeight(200))
            Text("OF 100", color = Ink2, fontSize = 8.sp, letterSpacing = 2.sp)
        }
    }
}

/** A status dot that breathes slowly, for "connected" / "recording" states. */
@Composable
fun PulseDot(color: Color, on: Boolean) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "pulseA")
    Box(Modifier.size(7.dp).alpha(if (on) a else 1f).background(color, CircleShape))
}

/** Small rounded chip with a dot and tracked label. */
@Composable
fun StatusChip(text: String, dot: Color, pulsing: Boolean = false) {
    Row(
        Modifier.border(1.dp, Line, CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        PulseDot(dot, pulsing)
        Text(text.uppercase(), color = Ice, fontSize = 9.sp, letterSpacing = 2.sp)
    }
}

/** Thin progress bar. */
@Composable
fun ProgressLine(fraction: Float, color: Color = Ice) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(900, easing = FastOutSlowInEasing), label = "progress")
    Box(Modifier.fillMaxWidth().height(3.dp).background(Divider, CircleShape)) {
        Box(Modifier.fillMaxWidth(f).height(3.dp).background(color, CircleShape))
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
