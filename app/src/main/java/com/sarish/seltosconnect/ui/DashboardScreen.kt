package com.sarish.seltosconnect.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import com.sarish.seltosconnect.predict.IvtHealth
import com.sarish.seltosconnect.predict.HealthScore
import com.sarish.seltosconnect.predict.BatteryMath
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothConnected
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.obd.ObdStatus
import java.util.Calendar

@Composable
fun DashboardScreen(modifier: Modifier, goTo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val obd = App.obd
    val status by obd.status.collectAsState()
    val msg by obd.message.collectAsState()
    val live by obd.live.collectAsState()
    val changes by Store.changes.collectAsState()
    var picking by remember { mutableStateOf(false) }
    val dongle = remember(changes) { Store.obdAddress(ctx) }
    val parking = remember(changes) { Store.parking(ctx) }
    val connected = status == ObdStatus.CONNECTED
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    }

    val odo = remember(changes) { Store.estimatedOdometer(ctx) }
    val nextKm = remember(changes, odo) {
        odo?.let { o -> Store.reminders(ctx).mapNotNull { it.dueKm }.filter { it > o }.minOrNull()?.let { it - o } }
    }

    val fuel = remember(changes) { Store.fuel(ctx) }
    val statusLine = buildString {
        append(when (status) {
            ObdStatus.CONNECTED -> if ((live.rpm ?: 0) > 0) "OBD linked · engine running" else "OBD linked"
            ObdStatus.CONNECTING -> "Linking to OBD"
            else -> parking?.let { "Parked ${DateUtils.getRelativeTimeSpanString(it.time)}" } ?: "Offline"
        })
        odo?.let { append(" · ${"%,d".format(it)} km") }
    }

    val battery = remember(changes) { BatteryMath.health(Store.cranks(ctx)) }
    val ivt by IvtHealth.status.collectAsState()
    val score = remember(changes, ivt) { HealthScore.compute(obd.lastReport, battery, ivt, Store.alerts(ctx)).score }
    val lastTrip = remember(changes) { Store.trips(ctx).firstOrNull() }
    val lastRoute = remember(lastTrip) { lastTrip?.let { Store.route(ctx, it.id) } ?: emptyList() }
    val overdue = remember(changes, odo) {
        val now = System.currentTimeMillis()
        Store.reminders(ctx).firstOrNull { r -> (r.dueDate != null && r.dueDate < now) || (r.dueKm != null && odo != null && r.dueKm <= odo) }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp)) {
        // ---- Greeting, the car's name in serif, and glass status chips ----
        Reveal(0) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Caps(greeting)
                Text("Seltos", fontFamily = Serif, color = Ink, fontSize = 48.sp, lineHeight = 50.sp, modifier = Modifier.padding(top = 4.dp))
                Text("HTK(O) · 1.5 IVT" + (odo?.let { " · ${"%,d".format(it)} km" } ?: ""), color = Ink2, fontSize = 13.sp)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassStatus(statusLine.substringBefore(" · ").let { if (connected && (live.rpm ?: 0) > 0) "OBD linked · engine running" else it },
                        color = when (status) { ObdStatus.CONNECTED -> Good; ObdStatus.CONNECTING -> Warn; else -> Ink3 })
                    if (parking != null && !connected) GlassStatus("Find car", color = Ice) { goTo(2) }
                }
            }
        }

        // ---- The car under a spotlight, edge to edge ----
        Reveal(1) {
            Box(Modifier.layout { m, c ->
                // ignore the page's side padding so the car can use the full screen width
                val bleed = 20.dp.roundToPx()
                val w = c.maxWidth + 2 * bleed
                val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
                layout(c.maxWidth, pl.height) { pl.place(-bleed, 0) }
            }) {
                CarHero(caption = null, height = 230.dp)
            }
        }

        // ---- Three glowing gauges on a glass panel ----
        Reveal(2) {
            LuxCard(padding = 14.dp, onClick = { goTo(1) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    GaugeCell("Health", score?.toString() ?: "--", "", score?.let { it / 100f },
                        when { score == null -> Ice; score >= 80 -> Ice; score >= 60 -> Warn; else -> Bad })
                    GaugeCell("Battery V", live.batteryV?.let { "%.1f".format(it) } ?: "--", "",
                        live.batteryV?.let { ((it - 11.0) / 3.5).toFloat() }, if ((live.batteryV ?: 13.0) < 12.0) Bad else Good)
                    GaugeCell("To service", nextKm?.let { if (it >= 1000) "%.1fk".format(it / 1000.0) else it.toString() } ?: "--", "",
                        nextKm?.let { 1f - (it / 10000f).coerceIn(0f, 1f) }, Ice)
                }
            }
        }

        // ---- Large round controls with a metal rim (each does something real) ----
        Reveal(3) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickAction(if (connected) Icons.Outlined.BluetoothConnected else Icons.Outlined.Bluetooth,
                    if (connected) "Disconnect OBD" else "Link OBD dongle", active = connected,
                    caption = when (status) { ObdStatus.CONNECTED -> "Linked"; ObdStatus.CONNECTING -> "Linking"; else -> "Link" }) {
                    when {
                        connected || status == ObdStatus.CONNECTING -> obd.disconnect()
                        dongle != null -> obd.connect(dongle)
                        else -> picking = true
                    }
                }
                QuickAction(Icons.Outlined.MonitorHeart, "Health scan", caption = "Scan") { goTo(1) }
                QuickAction(Icons.Outlined.NearMe, "Find my car", caption = "Locate") { goTo(2) }
                QuickAction(Icons.Outlined.AutoAwesome, "Ask AI", caption = "Ask AI") { goTo(4) }
            }
        }

        // ---- Picture tiles: the last trip's route and what's due ----
        Reveal(4) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PictureTile(Modifier.weight(1.25f), "Last trip",
                    lastTrip?.let { "%.1f km · %d min".format(it.km, ((it.end - it.start) / 60000).toInt()) } ?: "No trips yet",
                    onClick = { goTo(2) }) {
                    if (lastRoute.size >= 2) RouteSketch(lastRoute, lastTrip?.stops ?: emptyList(), Modifier.fillMaxSize(), background = Color.Transparent)
                    else MiniMap(Modifier.fillMaxSize())
                }
                PictureTile(Modifier.weight(1f), if (overdue != null) "Service due" else "Service",
                    overdue?.title ?: nextKm?.let { "In ${"%,d".format(it)} km" } ?: "Nothing due",
                    onClick = { goTo(3) }, warn = overdue != null) {
                    Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.TopEnd) {
                        Icon(if (overdue != null) Icons.Outlined.ReportProblem else Icons.Outlined.Build, null,
                            tint = if (overdue != null) Warn else Ice, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        Reveal(5) { SectionHeader("Live data") }

        // ---- Instrument cluster: rev ring and speed, like the car's own dials ----
        Reveal(5) {
            LuxCard(padding = 18.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    RingGauge(
                        value = (live.rpm ?: 0).toFloat(), max = 7000f, label = "rpm",
                        display = live.rpm?.let { "%,d".format(it) } ?: "--", warnAt = 5500f,
                    )
                    Column(Modifier.weight(1f)) {
                        RollingText(live.speedKmh?.toString() ?: "--",
                            TextStyle(fontFamily = Body, fontSize = 68.sp, fontWeight = FontWeight(200), color = Ink, lineHeight = 68.sp,
                                fontFeatureSettings = TABULAR))
                        Eyebrow("km/h", modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }

        Reveal(5) {
            Column(Modifier.padding(top = 4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f), "Coolant", live.coolantC?.toString(), "°C", warn = (live.coolantC ?: 0) >= 105)
                    Tile(Modifier.weight(1f), "Battery", live.batteryV?.let { "%.1f".format(it) }, "V", warn = live.batteryV?.let { it < 12.0 } ?: false)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f), if (live.fuelEstimated) "Efficiency (est.)" else "Efficiency",
                        live.kmpl?.let { "%.1f".format(it) } ?: live.litresPerHour?.let { "%.2f".format(it) },
                        if (live.kmpl == null && live.litresPerHour != null) "L/h" else "km/l")
                    Tile(Modifier.weight(1f), "IVT ratio", live.rpmPerKmh?.let { "%.0f".format(it) }, "rpm/kmh")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(Modifier.weight(1f), "Engine load", live.loadPct?.toString(), "%")
                    Tile(Modifier.weight(1f), "Throttle", live.throttlePct?.toString(), "%")
                }
            }
        }

        Reveal(6) {
            Column(Modifier.padding(top = 8.dp)) {
                if (!connected) {
                    Text(
                        if (dongle == null) "Plug an ELM327 Bluetooth 3.0 dongle into the OBD port under the dashboard, below the steering column, " +
                            "and pair it in Android Bluetooth settings (PIN 1234 or 0000). Then link it here."
                        else msg,
                        color = if (status == ObdStatus.ERROR) Bad else Ink2, fontSize = 12.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (connected || status == ObdStatus.CONNECTING) {
                        Pill("Health check", Modifier.weight(1f)) { goTo(1) }
                        Pill("Disconnect", Modifier.weight(1f), primary = false) { obd.disconnect() }
                    } else {
                        Pill(if (dongle == null) "Link dongle" else "Connect", Modifier.weight(1f)) {
                            dongle?.let { obd.connect(it) } ?: run { picking = true }
                        }
                        Pill(if (parking != null) "Walk to car" else "Change dongle", Modifier.weight(1f), primary = false) {
                            if (parking != null) goTo(2) else picking = true
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (picking) {
        DevicePicker(
            title = "Choose OBD dongle",
            hint = "Usually named OBDII, OBD2, V-LINK or iCar.",
            devices = remember { pairedDevices(ctx) },
            onPick = { Store.setObdAddress(ctx, it.address); picking = false; obd.connect(it.address) },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun Tile(modifier: Modifier, label: String, value: String?, unit: String, warn: Boolean = false) {
    LuxCard(modifier, accent = if (warn) Bad.copy(alpha = 0.7f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(label, modifier = Modifier.weight(1f))
            if (warn) Dot(Bad, 6.dp)
        }
        Spacer(Modifier.height(10.dp))
        Metric(value ?: "--", if (value != null) unit else "", color = if (warn) Bad else Ink)
    }
}

/** One gauge on the Live panel: a glowing arc around a thin number, tracked small caps under it. */
@Composable
private fun GaugeCell(label: String, value: String, unit: String, fraction: Float?, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        ArcGauge(fraction, size = 64.dp, color = color) {
            Text(value + unit, color = Ink, fontSize = if (value.length > 3) 16.sp else 20.sp, fontWeight = FontWeight(300),
                style = TextStyle(fontFeatureSettings = TABULAR))
        }
        Caps(label, size = 9.5.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/** A tappable tile led by a picture (a route, an icon on a warm gradient), with a caps label and one line. */
@Composable
private fun PictureTile(modifier: Modifier, label: String, line: String, onClick: () -> Unit, warn: Boolean = false, art: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, Motion.press(), label = "tileScale")
    val edge by animateColorAsState(if (hovered || pressed) Ice.copy(alpha = 0.45f) else if (warn) Warn.copy(alpha = 0.35f) else Line, Motion.glide(), label = "tileEdge")
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.height(112.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF2A251B), Color(0xFF141416), Color(0xFF111113))))
            .border(1.dp, edge, shape)
            .clickable(interactionSource = src, indication = ripple(color = Ice), role = Role.Button, onClickLabel = label) { onClick() },
    ) {
        art()
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 12.dp, bottom = 12.dp)) {
            Caps(label, size = 9.sp)
            Text(line, color = Ink, fontSize = 14.5.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
        }
    }
}
