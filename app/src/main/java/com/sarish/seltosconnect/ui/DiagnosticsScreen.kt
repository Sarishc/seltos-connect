package com.sarish.seltosconnect.ui

import android.text.format.DateUtils
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.ai.AiFeatures
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.obd.DtcDescriptions
import com.sarish.seltosconnect.obd.DtcReport
import com.sarish.seltosconnect.obd.ObdStatus
import com.sarish.seltosconnect.predict.AnomalyDetector
import com.sarish.seltosconnect.predict.BatteryMath
import com.sarish.seltosconnect.predict.HealthScore
import com.sarish.seltosconnect.predict.IvtHealth
import kotlinx.coroutines.launch
import org.json.JSONArray

private fun levelColor(l: Int) = when (l) { 0 -> Good; 1 -> Warn; else -> Bad }

@Composable
fun DiagnosticsScreen(modifier: Modifier, goTo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val obd = App.obd
    val status by obd.status.collectAsState()
    val changes by Store.changes.collectAsState()
    val ivt by IvtHealth.status.collectAsState()
    val learned by AnomalyDetector.progress.collectAsState()
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<DtcReport?>(obd.lastReport) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var explaining by remember { mutableStateOf(false) }
    var explained by remember { mutableStateOf<JSONArray?>(null) }
    val connected = status == ObdStatus.CONNECTED
    val battery = remember(changes) { BatteryMath.health(Store.cranks(ctx)) }
    val alerts = remember(changes) { Store.alerts(ctx) }
    val summary = HealthScore.compute(report, battery, ivt, alerts)

    fun read() {
        busy = true; error = null; explained = null
        scope.launch {
            try { report = obd.readDtcs() } catch (e: Exception) { error = e.message }
            busy = false
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Reveal(0) {
            ScreenTitle("Vehicle health", if (summary.score == null) "Learning" else if (summary.score >= 80) "All systems" else "Needs attention",
                if (connected) "Live from the OBD port" else "From your last scan and drives")
        }

        Reveal(1) {
            Box(Modifier.fillMaxWidth().padding(bottom = 18.dp), contentAlignment = Alignment.Center) {
                ScoreRing(summary.score, size = 224.dp, caption = "HEALTH INDEX")
            }
        }

        Reveal(1) {
            LuxCard(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (summary.lines.isEmpty()) {
                            Text("Connect the dongle and scan to get your first score.", color = Ink2, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                        summary.lines.forEach { l ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(levelColor(l.level), 7.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(l.label, color = Ink, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        Reveal(2) {
            Column {
                SectionHeader("Systems")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LuxCard(Modifier.weight(1f)) {
                        Eyebrow("Battery")
                        Spacer(Modifier.height(8.dp))
                        if (battery.samples < 3) {
                            Metric("${battery.samples}/3", "starts")
                            Text("Learning", color = Ink2, fontSize = 11.sp)
                        } else {
                            Metric("%.1f".format(battery.lastMinV), "V crank")
                            Text(
                                battery.daysToFailure?.let { "~$it days left" } ?: "No downward trend",
                                color = if ((battery.daysToFailure ?: 999) < 60) Warn else Good, fontSize = 11.sp,
                            )
                        }
                    }
                    LuxCard(Modifier.weight(1f)) {
                        Eyebrow("IVT gearbox")
                        Spacer(Modifier.height(8.dp))
                        Metric(ivt.flares.toString(), "flares")
                        Text("in %.0f km · ${ivt.ratioLearned}/4 learned".format(ivt.km), color = Ink2, fontSize = 11.sp)
                    }
                }
            }
        }

        Reveal(3) {
            Column {
                val ready = learned.count { it.value >= 300 }
                if (alerts.isEmpty()) {
                    LuxCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(Good); Spacer(Modifier.width(12.dp))
                            Column {
                                Text("No unusual readings", color = Ink, fontSize = 13.sp)
                                Text("Learning ${learned.size} signals · $ready ready", color = Ink2, fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    alerts.take(3).forEach { a ->
                        LuxCard(onClick = { goTo(4) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Dot(Warn); Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    val f = if (a.value >= 100) "%,.0f" else "%.1f"
                                    Text("${a.label.replaceFirstChar { it.uppercase() }}: ${f.format(a.value)}", color = Ink, fontSize = 13.sp)
                                    Text("${DateUtils.getRelativeTimeSpanString(a.time)} · normal ${f.format(a.expectedLow)}–${f.format(a.expectedHigh)}",
                                        color = Ink2, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    TextAction("Clear alerts") { Store.clearAlerts(ctx) }
                }
            }
        }

        // ---- Fault codes ----
        Reveal(4) {
            Column {
                SectionHeader("Fault codes")
                report?.let { r ->
                    LuxCard(accent = if (r.milOn) Bad.copy(alpha = 0.5f) else Good.copy(alpha = 0.35f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PulseDot(if (r.milOn) Bad else Good, r.milOn)
                            Spacer(Modifier.width(10.dp))
                            Text(if (r.milOn) "Check-engine light is ON" else "Check-engine light is off",
                                color = if (r.milOn) Bad else Good, fontSize = 15.sp)
                        }
                        if (r.stored.isEmpty() && r.pending.isEmpty()) Text("No fault codes stored.", color = Ink2, fontSize = 12.sp)
                    }
                    val ex = explained
                    if (ex != null) {
                        for (i in 0 until ex.length()) ExplainedCode(ex.getJSONObject(i))
                    } else {
                        r.stored.forEach { CodeCard(it, pending = false) }
                        r.pending.forEach { CodeCard(it, pending = true) }
                    }
                    if ((r.stored.isNotEmpty() || r.pending.isNotEmpty()) && explained == null) {
                        Pill(if (explaining) "Asking AI…" else "Explain with AI", Modifier.fillMaxWidth().padding(bottom = 10.dp), enabled = !explaining,
                            icon = Icons.Outlined.AutoAwesome) {
                            explaining = true; error = null
                            scope.launch {
                                try { explained = AiFeatures.explainCodes(ctx, r.stored, r.pending, r.milOn) } catch (e: Exception) { error = e.message }
                                explaining = false
                            }
                        }
                    }
                }
                if (!connected) Text("Connect the dongle on the Live tab with the ignition ON to scan.", color = Ink2, fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill(if (busy) "Scanning…" else "Scan now", Modifier.weight(1f), enabled = connected && !busy) { read() }
                    Pill("Clear codes", Modifier.weight(1f), primary = false, enabled = connected && !busy) { confirmClear = true }
                }
                if (explaining) ThinkingDots("Reading the codes against your car's data…")
                error?.let { ErrorLine(it) }
                Footnote(
                    "Kia-specific codes (P1xxx) and airbag or body codes may need the dealer's scanner. A code tells you where to look, not always the faulty part.",
                    Modifier.padding(top = 16.dp),
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear fault codes?", color = Ink) },
            text = {
                Text("This turns off the check-engine light but doesn't fix anything. It also resets emission readiness monitors, so don't do it right before a PUC test.",
                    color = Ink2)
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(8.dp), onClick = {
                    confirmClear = false; busy = true
                    scope.launch {
                        try {
                            val ok = obd.clearDtcs()
                            error = if (ok) null else "The car didn't confirm. Try with engine off, ignition ON."
                            busy = false
                            read()
                        } catch (e: Exception) { error = e.message; busy = false }
                    }
                }) { Text("Clear", color = Bad) }
            },
            dismissButton = { TextButton(shape = RoundedCornerShape(8.dp), onClick = { confirmClear = false }) { Text("Cancel", color = Ice) } },
        )
    }
}

@Composable
private fun CodeCard(code: String, pending: Boolean) {
    LuxCard(accent = Bad.copy(alpha = 0.35f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(code, fontSize = 16.sp, fontWeight = FontWeight(600), letterSpacing = 0.4.sp, color = Bad)
            Eyebrow(if (pending) "Pending" else "Stored", color = if (pending) Warn else Bad)
        }
        Text(DtcDescriptions.describe(code), color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ExplainedCode(o: org.json.JSONObject) {
    val urgency = o.optString("urgency")
    val col: Color = urgencyColor(urgency)
    LuxCard(accent = col.copy(alpha = 0.4f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(o.optString("code"), fontSize = 16.sp, fontWeight = FontWeight(600), letterSpacing = 0.4.sp, color = col)
            Eyebrow(when (urgency) { "stop" -> "Stop driving"; "soon" -> "Fix soon"; else -> "Next service" }, color = col)
        }
        Text(o.optString("meaning"), color = Ink, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        o.optJSONArray("likely_causes")?.let { lc ->
            for (j in 0 until lc.length()) Text("· ${lc.getString(j)}", color = Ink2, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Text(o.optString("what_to_do"), color = Ink, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
        Text("Dealer ${o.optString("dealer_cost_inr")} · local garage ${o.optString("local_garage_cost_inr")}",
            color = IceLight, fontSize = 12.sp, fontWeight = FontWeight(500), modifier = Modifier.padding(top = 8.dp))
        Text("AI confidence ${o.optString("confidence")} · costs are estimates", color = Ink3, fontSize = 10.sp)
    }
}
