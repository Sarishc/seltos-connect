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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeviceThermostat
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.ReportProblem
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

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Reveal(0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Eyebrow(greeting, color = Ink3)
                    Spacer(Modifier.height(6.dp))
                    Wordmark("SELTOS", size = 20.sp, color = Ink)
                }
                StatusChip(
                    when (status) { ObdStatus.CONNECTED -> "OBD linked"; ObdStatus.CONNECTING -> "Linking"; else -> "Offline" },
                    when (status) { ObdStatus.CONNECTED -> Good; ObdStatus.CONNECTING -> Warn; ObdStatus.ERROR -> Bad; else -> Ink3 },
                    pulsing = status == ObdStatus.CONNECTED || status == ObdStatus.CONNECTING,
                )
            }
        }

        // ---- Hero figure: the odometer, big and thin, with a gold line to the next service ----
        Reveal(1) {
            HeroFigure(
                value = odo?.let { "%,d".format(it) } ?: "--",
                unit = "km",
                caption = when {
                    odo == null -> "Set your odometer"
                    nextKm != null -> "Next service in ${"%,d".format(nextKm)} km"
                    else -> "Odometer · HTK(O) ${Store.carEngine(ctx).substringBefore(",")}"
                },
                progress = nextKm?.let { 1f - (it / 10_000f).coerceIn(0f, 1f) },
                onClick = { goTo(3) },
                modifier = Modifier.padding(top = 18.dp),
            )
        }

        Reveal(2) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CarHero(caption = null, height = 190.dp)
                GlassStatus(
                    text = when {
                        connected -> "Engine data live"
                        parking != null -> "Parked ${DateUtils.getRelativeTimeSpanString(parking.time)}"
                        else -> "Ready"
                    },
                    color = if (connected) Good else Ice,
                    onClick = if (parking != null) ({ goTo(2) }) else null,
                )
            }
        }

        // ---- Vehicle status strip, like a connected-car app's status row (only what OBD can really read) ----
        Reveal(3) {
            val alerts = remember(changes) { Store.alerts(ctx).size }
            LuxCard(Modifier.padding(top = 14.dp), padding = 14.dp) {
                Row(Modifier.fillMaxWidth()) {
                    StatusCell(Icons.Outlined.PowerSettingsNew, "Engine",
                        when { !connected -> "--"; (live.rpm ?: 0) > 0 -> "Running"; else -> "Off" },
                        if (connected && (live.rpm ?: 0) > 0) Good else Ink, Modifier.weight(1f))
                    StatusCell(Icons.Outlined.BatteryChargingFull, "Battery",
                        live.batteryV?.let { "%.1f V".format(it) } ?: "--",
                        live.batteryV?.let { if (it < 12.0) Bad else Ink } ?: Ink, Modifier.weight(1f))
                    StatusCell(Icons.Outlined.DeviceThermostat, "Coolant",
                        live.coolantC?.let { "$it°C" } ?: "--",
                        if ((live.coolantC ?: 0) >= 105) Bad else Ink, Modifier.weight(1f))
                    StatusCell(Icons.Outlined.ReportProblem, "Alerts",
                        if (alerts == 0) "None" else "$alerts", if (alerts == 0) Good else Warn, Modifier.weight(1f))
                }
            }
        }

        // ---- Controls: round glass buttons ----
        Reveal(3) {
            Column {
                SectionHeader("Controls")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    QuickAction(Icons.Outlined.MonitorHeart, "Scan") { goTo(1) }
                    QuickAction(Icons.Outlined.NearMe, "Find car") { goTo(2) }
                    QuickAction(Icons.Outlined.Route, "Journeys") { goTo(2) }
                    QuickAction(Icons.Outlined.Build, "Servicing") { goTo(3) }
                    QuickAction(Icons.Outlined.AutoAwesome, "Ask AI") { goTo(4) }
                }
            }
        }

        // ---- Vehicle management menu ----
        Reveal(4) {
            Column {
                SectionHeader("Vehicle management")
                LuxCard(padding = 8.dp) {
                    MenuRow(Icons.Outlined.MonitorHeart, "Vehicle diagnostics", "Health score, fault codes, systems") { goTo(1) }
                    Hairline()
                    MenuRow(Icons.Outlined.Route, "Driving info", "Journeys, efficiency and AI coaching") { goTo(2) }
                    Hairline()
                    MenuRow(Icons.Outlined.LocationOn, "Find my car",
                        parking?.let { "Parked ${DateUtils.getRelativeTimeSpanString(it.time)}" } ?: "Save where you parked") { goTo(2) }
                    Hairline()
                    MenuRow(Icons.Outlined.Build, "Maintenance",
                        nextKm?.let { "Next service in ${"%,d".format(it)} km" } ?: "Service, insurance and PUC") { goTo(3) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))

        // ---- Instrument cluster: rev ring and speed, like the car's own dials ----
        Reveal(4) {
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
            Column {
                SectionHeader("Vitals")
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
