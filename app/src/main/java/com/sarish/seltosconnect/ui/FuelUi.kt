package com.sarish.seltosconnect.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sarish.seltosconnect.data.FuelEntry
import com.sarish.seltosconnect.data.Store
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun num(s: String) = s.filter { it.isDigit() || it == '.' }

/** Add or edit a fill-up. [initial] can be prefilled from a scanned fuel receipt. */
@Composable
fun FuelDialog(initial: FuelEntry, isNew: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var litres by remember { mutableStateOf(if (initial.litres > 0) initial.litres.toString() else "") }
    var amount by remember { mutableStateOf(if (initial.amountInr > 0) initial.amountInr.toString() else "") }
    var odo by remember { mutableStateOf(initial.odometer?.toString() ?: Store.estimatedOdometer(ctx)?.toString() ?: "") }
    var full by remember { mutableStateOf(initial.fullTank) }
    var time by remember { mutableStateOf(initial.time) }
    val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (isNew) "Add fill-up" else "Edit fill-up") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(litres, { litres = num(it) }, label = { Text("Litres") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(amount, { amount = num(it) }, label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(odo, { odo = it.filter(Char::isDigit) }, label = { Text("Odometer (km)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(full, { full = it }); Text("Filled to full (needed for accurate km/l)")
                }
                OutlinedButton(shape = RoundedCornerShape(8.dp), onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = time }
                    DatePickerDialog(ctx, { _, y, m, d ->
                        time = Calendar.getInstance().apply { set(y, m, d, 12, 0, 0) }.timeInMillis
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("Date: ${fmt.format(Date(time))}") }
            }
        },
        confirmButton = {
            Button(shape = RoundedCornerShape(8.dp), onClick = {
                val l = litres.toDoubleOrNull()
                if (l != null && l > 0) {
                    Store.saveFuel(ctx, initial.copy(time = time, litres = l, amountInr = amount.toDoubleOrNull() ?: 0.0,
                        odometer = odo.toIntOrNull(), fullTank = full))
                }
                onDone()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(shape = RoundedCornerShape(8.dp), onClick = { Store.deleteFuel(ctx, initial.id); onDone() }) { Text("Delete", color = KiaRed) }
                TextButton(shape = RoundedCornerShape(8.dp), onClick = onDone) { Text("Cancel") }
            }
        },
    )
}

fun newFuelEntry() = FuelEntry(System.currentTimeMillis(), System.currentTimeMillis(), 0.0, 0.0, null, true)
