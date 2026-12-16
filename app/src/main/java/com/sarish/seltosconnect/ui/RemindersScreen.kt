package com.sarish.seltosconnect.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TireRepair
import androidx.compose.material.icons.outlined.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sarish.seltosconnect.data.Reminder
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.reminders.Due
import com.sarish.seltosconnect.reminders.DueState
import com.sarish.seltosconnect.reminders.ReminderWorker
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val presets = listOf("Periodic service", "Insurance renewal", "PUC certificate", "Tyre rotation", "Battery check", "FASTag recharge")

private fun dotFor(st: DueState) = when (st) { DueState.OVERDUE -> Bad; DueState.SOON -> Warn; else -> Good }

/** An icon for each kind of reminder, so the list scans at a glance. */
private fun iconFor(title: String): ImageVector {
    val t = title.lowercase()
    return when {
        "service" in t -> Icons.Outlined.Build
        "insurance" in t -> Icons.Outlined.Shield
        "puc" in t || "pollution" in t -> Icons.Outlined.Eco
        "tyre" in t || "tire" in t || "wheel" in t -> Icons.Outlined.TireRepair
        "battery" in t -> Icons.Outlined.BatteryChargingFull
        "fastag" in t || "toll" in t -> Icons.Outlined.Toll
        "registration" in t || "rc " in t -> Icons.Outlined.Description
        else -> Icons.Outlined.Event
    }
}

@Composable
fun RemindersScreen(modifier: Modifier, goTo: (Int) -> Unit) {
    val ctx = LocalContext.current
    val changes by Store.changes.collectAsState()
    val reminders = remember(changes) { Store.reminders(ctx) }
    val odo = remember(changes) { Store.estimatedOdometer(ctx) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var odoDialog by remember { mutableStateOf(false) }
    val sorted = reminders.sortedWith(compareByDescending<Reminder> { Due.state(it, odo).ordinal }.thenBy { it.dueDate ?: Long.MAX_VALUE })
    val service = reminders.firstOrNull { it.title.contains("service", ignoreCase = true) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Reveal(0) { ScreenTitle("Service and documents", "Care plan") }

        // ---- Care map: the car from above, each area lit by its reminders' state ----
        Reveal(1) {
            fun worst(vararg words: String): DueState? = reminders
                .filter { r -> words.any { r.title.contains(it, ignoreCase = true) } }
                .map { Due.state(it, odo) }.maxByOrNull { it.ordinal }
            val zones = listOf(
                Triple("Engine", worst("service", "oil"), listOf(0.5f to 0.13f)),
                Triple("Battery", worst("battery"), listOf(0.27f to 0.20f)),
                Triple("Tyres", worst("tyre", "tire", "wheel", "alignment"), listOf(0.02f to 0.235f, 0.98f to 0.865f)),
                Triple("Papers", worst("insurance", "puc", "pollution", "fastag", "registration"), listOf(0.5f to 0.57f)),
            )
            fun colorOf(st: DueState?) = when (st) { null, DueState.NONE -> Ink3; else -> dotFor(st) }
            LuxCard(padding = 18.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CarTopView(
                        spots = zones.filter { it.second != null }.flatMap { (_, st, pts) -> pts.map { (x, y) -> CarSpot(x, y, colorOf(st)) } },
                        modifier = Modifier.width(112.dp).height(210.dp),
                    )
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Odometer")
                        Spacer(Modifier.height(4.dp))
                        Metric(odo?.let { "%,d".format(it) } ?: "--", "km", 34.sp)
                        Spacer(Modifier.height(12.dp))
                        zones.forEach { (name, st, _) ->
                            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Dot(colorOf(st), 7.dp)
                                Text(name, color = Ink, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
                                Text(
                                    when (st) { null, DueState.NONE -> "No reminder"; DueState.OK -> "Good"; DueState.SOON -> "Due soon"; DueState.OVERDUE -> "Overdue" },
                                    color = colorOf(st), fontSize = 11.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Pill("Update", primary = false) { odoDialog = true }
                    }
                }
            }
        }

        if (service != null) Reveal(2) {
            val st = Due.state(service, odo)
            // progress through the service interval: 10,000 km or 1 year, whichever applies
            val frac = when {
                service.dueKm != null && odo != null -> 1f - ((service.dueKm - odo) / 10_000f)
                service.dueDate != null -> 1f - ((service.dueDate - System.currentTimeMillis()) / (365f * 86_400_000f))
                else -> 0f
            }
            LuxCard(accent = Ice.copy(alpha = 0.45f), onClick = { editing = service }, padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Next service", color = Ice)
                        Text(service.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight(300), modifier = Modifier.padding(top = 8.dp))
                    }
                    IconBadge(Icons.Outlined.Build, if (st == DueState.OVERDUE) Bad else Ice)
                }
                Spacer(Modifier.height(14.dp))
                ProgressLine(frac, if (st == DueState.OVERDUE) Bad else Ice)
                Text(ReminderWorker.describe(service, odo), color = Ink2, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }

        Reveal(3) {
            Column {
                SectionHeader("Reminders")
                if (reminders.isEmpty()) {
                    Text("Add your next service, insurance and PUC dates, or scan the documents with AI.", color = Ink2, fontSize = 13.sp,
                        lineHeight = 19.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
                sorted.filter { it.id != service?.id }.forEach { r ->
                    val st = Due.state(r, odo)
                    LuxCard(onClick = { editing = r }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                IconBadge(iconFor(r.title), if (st == DueState.OVERDUE) Bad else Ice, 38.dp)
                                Box(Modifier.align(Alignment.TopEnd).size(10.dp).background(Card, CircleShape).padding(2.dp).background(dotFor(st), CircleShape))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.title, color = Ink, fontSize = 14.sp)
                                Text(
                                    if (st == DueState.OVERDUE) "Overdue · ${ReminderWorker.describe(r, odo)}" else ReminderWorker.describe(r, odo),
                                    color = if (st == DueState.OVERDUE) Bad else Ink2, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                            if (st == DueState.OVERDUE) {
                                Text("RENEW", color = Bad, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight(600),
                                    modifier = Modifier.border(1.dp, Bad.copy(alpha = 0.5f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }
        }

        Reveal(4) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                Pill("Add reminder", Modifier.weight(1f), icon = Icons.Filled.Add) { editing = Reminder(System.currentTimeMillis(), "", null, null, "") }
                Pill("Scan document", Modifier.weight(1f), primary = false, icon = Icons.Outlined.DocumentScanner) { goTo(4) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    editing?.let { r -> ReminderDialog(r, isNew = reminders.none { it.id == r.id }, onDone = { editing = null }) }

    if (odoDialog) {
        var text by remember { mutableStateOf(odo?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { odoDialog = false },
            title = { Text("Current odometer", color = Ink) },
            text = {
                OutlinedTextField(text, { text = it.filter(Char::isDigit) }, label = { Text("km") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            },
            confirmButton = {
                TextButton(shape = RoundedCornerShape(8.dp), onClick = { text.toIntOrNull()?.let { Store.setOdometer(ctx, it) }; odoDialog = false }) { Text("Save", color = Ice) }
            },
            dismissButton = { TextButton(shape = RoundedCornerShape(8.dp), onClick = { odoDialog = false }) { Text("Cancel", color = Ink2) } },
        )
    }
}

@Composable
private fun ReminderDialog(initial: Reminder, isNew: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf(initial.title) }
    var date by remember { mutableStateOf(initial.dueDate) }
    var km by remember { mutableStateOf(initial.dueKm?.toString() ?: "") }
    var notes by remember { mutableStateOf(initial.notes) }
    val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (isNew) "New reminder" else "Edit reminder") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isNew) {
                    ChipGroup(Modifier.padding(bottom = 4.dp)) {
                        presets.forEach { p -> ChoiceChip(p, selected = title == p) { title = p } }
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("What") }, modifier = Modifier.fillMaxWidth())
                OutlinedButton(shape = RoundedCornerShape(8.dp), onClick = {
                    val cal = Calendar.getInstance().apply { date?.let { timeInMillis = it } }
                    DatePickerDialog(ctx, { _, y, m, d ->
                        date = Calendar.getInstance().apply { set(y, m, d, 9, 0, 0) }.timeInMillis
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(date?.let { "Due ${fmt.format(Date(it))}" } ?: "Set due date (optional)")
                }
                OutlinedTextField(km, { km = it.filter(Char::isDigit) }, label = { Text("Due at odometer km (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (policy no., dealer…)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(shape = RoundedCornerShape(8.dp), onClick = {
                if (title.isNotBlank()) {
                    Store.saveReminder(ctx, initial.copy(title = title.trim(), dueDate = date, dueKm = km.toIntOrNull(), notes = notes.trim()))
                }
                onDone()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(shape = RoundedCornerShape(8.dp), onClick = { Store.deleteReminder(ctx, initial.id); onDone() }) { Text("Delete", color = KiaRed) }
                TextButton(shape = RoundedCornerShape(8.dp), onClick = onDone) { Text("Cancel") }
            }
        },
    )
}
