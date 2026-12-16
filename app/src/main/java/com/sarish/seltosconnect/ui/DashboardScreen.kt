package com.sarish.seltosconnect.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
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

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 22.dp)) {
        // ---- Name and one status line ----
        Reveal(0) {
            Column {
                Text("Seltos", color = Ink, fontSize = 34.sp, fontWeight = FontWeight(400), letterSpacing = (-0.5).sp)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (status == ObdStatus.CONNECTED || status == ObdStatus.CONNECTING) {
                        PulseDot(if (connected) Good else Warn, true)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(statusLine, color = Ink2, fontSize = 14.sp)
                }
            }
        }

        // ---- The car: large and edge to edge, like a studio shot ----
        Reveal(1) {
            Box(Modifier.layout { m, c ->
                // ignore the page's side padding so the car can use the full screen width
                val bleed = 24.dp.roundToPx()
                val w = c.maxWidth + 2 * bleed
                val pl = m.measure(c.copy(minWidth = w, maxWidth = w))
                layout(c.maxWidth, pl.height) { pl.place(-bleed, 0) }
            }) {
                CarHero(caption = null, height = 250.dp)
            }
        }

        // ---- One row of quiet icon controls (each does something real) ----
        Reveal(2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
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

        // ---- The list: thin icons, plain words, lots of air ----
        Reveal(3) {
            Column(Modifier.padding(top = 10.dp)) {
                MenuRow(Icons.Outlined.MonitorHeart, "Health", "Score, fault codes and systems") { goTo(1) }
                MenuRow(Icons.Outlined.LocationOn, "Location",
                    parking?.let { "Parked ${DateUtils.getRelativeTimeSpanString(it.time)}" } ?: "Save where you park") { goTo(2) }
                MenuRow(Icons.Outlined.Route, "Trips", "Journeys, routes and AI coaching") { goTo(2) }
                MenuRow(Icons.Outlined.LocalGasStation, "Fuel",
                    fuel.maxByOrNull { it.time }?.let { "Last fill ${"%.1f".format(it.litres)} L" } ?: "Log fill-ups, see km/l") { goTo(2) }
                MenuRow(Icons.Outlined.Build, "Service",
                    nextKm?.let { "Next service in ${"%,d".format(it)} km" } ?: "Service, insurance and PUC") { goTo(3) }
                MenuRow(Icons.Outlined.AutoAwesome, "Assistant", "Ask anything about your car") { goTo(4) }
            }
        }

        Reveal(4) { SectionHeader("Live data") }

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
