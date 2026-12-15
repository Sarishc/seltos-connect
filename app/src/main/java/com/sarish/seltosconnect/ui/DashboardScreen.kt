package com.sarish.seltosconnect.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Reveal(0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Eyebrow(greeting)
                    Spacer(Modifier.height(6.dp))
                    DisplayTitle("Seltos", 22.sp)
                    Text("HTK(O) · ${Store.carEngine(ctx).substringBefore(",")} · ${Store.carGearbox(ctx).substringBefore(" ")}",
                        color = Ink2, fontSize = 12.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 4.dp))
                }
                StatusChip(
                    when (status) { ObdStatus.CONNECTED -> "OBD linked"; ObdStatus.CONNECTING -> "Linking"; else -> "Offline" },
                    when (status) { ObdStatus.CONNECTED -> Good; ObdStatus.CONNECTING -> Warn; ObdStatus.ERROR -> Bad; else -> Ink3 },
                    pulsing = status == ObdStatus.CONNECTED || status == ObdStatus.CONNECTING,
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        Reveal(1) {
            CarHero(caption = parking?.let { "Parked ${DateUtils.getRelativeTimeSpanString(it.time)}" })
        }
        Spacer(Modifier.height(14.dp))

        Reveal(2) {
            Column {
                Hairline()
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    RingGauge(
                        value = (live.rpm ?: 0).toFloat(), max = 7000f, label = "rpm",
                        display = live.rpm?.let { "%,d".format(it) } ?: "--", warnAt = 5500f,
                    )
                    Column {
                        Text(live.speedKmh?.toString() ?: "--", fontSize = 64.sp, fontWeight = FontWeight(200), color = Ink, lineHeight = 64.sp)
                        Eyebrow("km/h", modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Hairline()
            }
        }
        Spacer(Modifier.height(14.dp))

        Reveal(3) {
            Column {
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

        Reveal(4) {
            Column(Modifier.padding(top = 6.dp)) {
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
    LuxCard(modifier, accent = if (warn) Bad else null, onClick = {}) {
        Eyebrow(label)
        Spacer(Modifier.height(8.dp))
        Metric(value ?: "--", if (value != null) unit else "")
    }
}
