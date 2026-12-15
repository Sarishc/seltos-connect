package com.sarish.seltosconnect.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.sarish.seltosconnect.ai.AiFeatures
import com.sarish.seltosconnect.ai.AiSettings
import com.sarish.seltosconnect.ai.ChatMsg
import com.sarish.seltosconnect.ai.GeminiClient
import com.sarish.seltosconnect.ai.Media
import com.sarish.seltosconnect.ai.NoiseRecorder
import com.sarish.seltosconnect.data.Reminder
import com.sarish.seltosconnect.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

private enum class AiPane { HOME, CHAT, AUDIT, LIGHTS, DOCS, NOISE, SETTINGS }

/** Chat survives switching tabs. */
private object AiSession {
    val chat = mutableStateListOf<ChatMsg>()
    var pendingAuditImage: String? = null
}

@Composable
fun AiScreen(modifier: Modifier) {
    var pane by remember { mutableStateOf(AiPane.HOME) }
    BackHandler(enabled = pane != AiPane.HOME) { pane = AiPane.HOME }
    val back = { pane = AiPane.HOME }
    Box(modifier.fillMaxSize()) {
        when (pane) {
            AiPane.HOME -> AiHome { pane = it }
            AiPane.CHAT -> ChatPane(back)
            AiPane.AUDIT -> AuditPane(back)
            AiPane.LIGHTS -> LightsPane(back)
            AiPane.DOCS -> DocsPane(back) { pane = AiPane.AUDIT }
            AiPane.NOISE -> NoisePane(back)
            AiPane.SETTINGS -> AiSettingsPane(back)
        }
    }
}

@Composable
private fun AiHome(open: (AiPane) -> Unit) {
    val ctx = LocalContext.current
    val changes by Store.changes.collectAsState()
    val hasKey = remember(changes) { AiSettings.apiKey(ctx).isNotBlank() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Reveal(0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f)) { ScreenTitle("AI garage", "Concierge") }
                Text("GEMINI", color = Ink3, fontSize = 9.sp, letterSpacing = 2.sp, modifier = Modifier.padding(bottom = 20.dp))
            }
        }
        if (!hasKey) Reveal(1) {
            LuxCard(accent = Ice.copy(alpha = 0.5f), onClick = { open(AiPane.SETTINGS) }) {
                Eyebrow("Set up", color = Ice)
                Text("Add your free Gemini API key from aistudio.google.com to turn on the AI features.",
                    color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Reveal(2) {
            LuxCard(onClick = { open(AiPane.CHAT) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("AI mechanic")
                        Text("Ask anything about your Seltos", color = Ink, fontSize = 16.sp, fontWeight = FontWeight(300),
                            modifier = Modifier.padding(top = 8.dp))
                        Text("Text or voice · English, Hindi, Hinglish", color = Ink2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    Box(Modifier.size(48.dp).background(Ice, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Mic, null, tint = Bg)
                    }
                }
            }
        }
        Reveal(3) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTile(Modifier.weight(1f), Icons.Outlined.ReceiptLong, "Audit a service bill") { open(AiPane.AUDIT) }
                    ToolTile(Modifier.weight(1f), Icons.Outlined.WarningAmber, "Read a warning light") { open(AiPane.LIGHTS) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTile(Modifier.weight(1f), Icons.Outlined.DocumentScanner, "Scan a document") { open(AiPane.DOCS) }
                    ToolTile(Modifier.weight(1f), Icons.Outlined.GraphicEq, "Check a noise") { open(AiPane.NOISE) }
                }
            }
        }
        Reveal(4) {
            Column {
                LuxCard(onClick = { open(AiPane.SETTINGS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Tune, null, tint = Ice)
                        Spacer(Modifier.size(12.dp))
                        Text("Settings · API key, manual, car details", color = Ink, fontSize = 13.sp)
                    }
                }
                Text("Fault codes get AI explanations on the Health tab, and journeys get coaching on My car.",
                    fontSize = 11.sp, color = Ink3, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun ToolTile(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    LuxCard(modifier, onClick = onClick) {
        Icon(icon, null, tint = Ice)
        Text(label, color = Ink, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun PaneHeader(title: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ice) }
        Text(title.uppercase(), fontFamily = Display, fontSize = 15.sp, letterSpacing = 2.sp, color = Ink)
    }
}

fun urgencyColor(u: String?): Color = when (u?.lowercase()) {
    "stop" -> KiaRed
    "soon", "early", "upsell", "monitor" -> Warn
    "unclear" -> Color.Gray
    else -> Good
}

/** Camera + gallery buttons that hand back a photo URI. */
@Composable
private fun PhotoButtons(label: String = "Take photo", onPicked: (Uri) -> Unit) {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) pending?.let(onPicked)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPicked)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { val u = Media.newPhotoUri(ctx); pending = u; camera.launch(u) }) { Text(label) }
        OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("From gallery")
        }
    }
}

@Composable
private fun Busy(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text("  $text")
    }
}

// =============================== AI mechanic chat ===============================

@Composable
private fun ChatPane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs = AiSession.chat
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var speak by remember { mutableStateOf(false) }
    var hindi by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(ctx) { status -> if (status == TextToSpeech.SUCCESS) tts = engine }
        onDispose { engine?.stop(); engine?.shutdown() }
    }
    LaunchedEffect(msgs.size, busy) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1 + if (busy) 1 else 0) }

    fun send(text: String, voice: Boolean) {
        if (text.isBlank() || busy) return
        msgs += ChatMsg(true, text.trim()); input = ""; busy = true; error = null
        scope.launch {
            try {
                val reply = AiFeatures.chat(ctx, msgs.toList(), voice)
                msgs += ChatMsg(false, reply)
                if (voice || speak) {
                    tts?.language = if (hindi) Locale("hi", "IN") else Locale("en", "IN")
                    tts?.speak(reply.replace(Regex("[*#_`]"), ""), TextToSpeech.QUEUE_FLUSH, null, "reply")
                }
            } catch (e: Exception) {
                error = e.message
                msgs.removeAt(msgs.lastIndex)
                input = text
            }
            busy = false
        }
    }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { send(it, voice = true) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PaneHeader("AI mechanic", back) }
            IconButton(onClick = { speak = !speak; if (!speak) tts?.stop() }) {
                Icon(if (speak) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff, "Speak replies")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !hindi, onClick = { hindi = false }, label = { Text("English / Hinglish") })
            FilterChip(selected = hindi, onClick = { hindi = true }, label = { Text("हिंदी") })
            if (msgs.isNotEmpty()) OutlinedButton(onClick = { msgs.clear() }) { Text("New chat") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
            if (msgs.isEmpty()) item {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Text("Try asking:", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(
                        "Is my car healthy right now?",
                        "How much did I spend on fuel this month?",
                        "When is my next service due?",
                        "Mera mileage kam kyun ho gaya?",
                        "Explain my latest alert",
                    ).forEach { s ->
                        Text(s, modifier = Modifier.padding(vertical = 4.dp).border(1.dp, Line, CircleShape).clickable { send(s, voice = false) }.padding(horizontal = 14.dp, vertical = 9.dp), color = Ink2, fontSize = 13.sp)
                    }
                }
            }
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
                    Text(
                        m.text,
                        modifier = Modifier.widthIn(max = 300.dp)
                            .background(if (m.fromUser) Ice.copy(alpha = 0.14f) else Card, RoundedCornerShape(18.dp))
                            .border(1.dp, if (m.fromUser) Ice.copy(alpha = 0.35f) else Line, RoundedCornerShape(18.dp))
                            .padding(12.dp),
                    )
                }
            }
            if (busy) item { Busy("Thinking…") }
        }
        error?.let { Text(it, color = KiaRed, fontSize = 13.sp) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            IconButton(onClick = {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your AI mechanic")
                try { mic.launch(i) } catch (_: Exception) {
                    Toast.makeText(ctx, "Voice input isn't available on this phone", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Filled.Mic, "Speak", tint = Ice) }
            OutlinedTextField(input, { input = it }, placeholder = { Text("Ask about your Seltos…") }, modifier = Modifier.weight(1f), maxLines = 4)
            IconButton(onClick = { send(input, voice = false) }, enabled = !busy) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
        }
    }
}

// =============================== Service-bill auditor ===============================

@Composable
private fun AuditPane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val images = remember { mutableStateListOf<String>().also { l -> AiSession.pendingAuditImage?.let { l += it; AiSession.pendingAuditImage = null } } }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JSONObject?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        PaneHeader("Service-bill auditor", back)
        Text("Add one photo per page of the invoice or estimate. Best before you approve the work.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.padding(4.dp))
        PhotoButtons(if (images.isEmpty()) "Photograph bill" else "Add page") { uri ->
            scope.launch {
                try { images += withContext(Dispatchers.IO) { Media.imageBase64(ctx, uri, 2000) }; result = null }
                catch (e: Exception) { error = e.message }
            }
        }
        if (images.isNotEmpty()) {
            Text("${images.size} page(s) ready", modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        try { result = AiFeatures.auditBill(ctx, images.toList()) } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                }) { Text("Audit bill") }
                OutlinedButton(onClick = { images.clear(); result = null }) { Text("Clear") }
            }
        }
        if (busy) Busy("Checking each line against the service schedule…")
        error?.let { Text(it, color = KiaRed) }
        result?.let { r ->
            Section(Modifier.padding(top = 12.dp)) {
                Text(r.optString("workshop").ifBlank { "Invoice" }, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                if (r.has("total_inr") && !r.isNull("total_inr")) Text("Total ₹%,.0f".format(r.optDouble("total_inr")))
                val save = r.optDouble("possible_savings_inr", 0.0)
                if (save > 0) Text("Possible savings ₹%,.0f".format(save), color = Warn, fontWeight = FontWeight.Bold)
                Text(r.optString("summary"), modifier = Modifier.padding(top = 6.dp))
            }
            val items = r.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val row = items.getJSONObject(i)
                val v = row.optString("verdict")
                Section {
                    Row {
                        Text(row.optString("item"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        if (row.has("amount_inr") && !row.isNull("amount_inr")) Text("₹%,.0f".format(row.optDouble("amount_inr")))
                    }
                    Text(v.uppercase(), color = urgencyColor(v), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(row.optString("reason"), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            r.optJSONArray("questions_to_ask")?.let { q ->
                if (q.length() > 0) Section {
                    Text("Ask the service advisor", fontWeight = FontWeight.Bold)
                    for (i in 0 until q.length()) Text("• ${q.getString(i)}")
                }
            }
            Text("AI review of a photo. It can misread lines and doesn't know what the mechanic found, so use it to ask questions, not to accuse.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// =============================== Warning-light scanner ===============================

@Composable
private fun LightsPane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JSONObject?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        PaneHeader("Warning-light scanner", back)
        Text("Park safely first. Photograph the instrument cluster with the lights showing.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.padding(4.dp))
        PhotoButtons { uri ->
            busy = true; error = null; result = null
            scope.launch {
                try {
                    val img = withContext(Dispatchers.IO) { Media.imageBase64(ctx, uri) }
                    result = AiFeatures.scanWarningLights(ctx, img)
                } catch (e: Exception) { error = e.message }
                busy = false
            }
        }
        if (busy) Busy("Reading the dashboard…")
        error?.let { Text(it, color = KiaRed) }
        result?.let { r ->
            val lights = r.optJSONArray("lights") ?: JSONArray()
            if (lights.length() == 0) Section { Text("No warning lights recognised.") }
            for (i in 0 until lights.length()) {
                val l = lights.getJSONObject(i)
                Section {
                    Text(l.optString("name"), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = urgencyColor(l.optString("urgency")))
                    Text(l.optString("meaning"))
                    Text("What to do: " + l.optString("action"), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            r.optString("note").takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// =============================== Document capture ===============================

private val isoDay = SimpleDateFormat("yyyy-MM-dd", Locale.US)
private fun parseDay(s: String?): Long? = try { s?.takeIf { it.length == 10 }?.let { isoDay.parse(it)?.time } } catch (_: Exception) { null }

@Composable
private fun DocsPane(back: () -> Unit, openAudit: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var lastImage by remember { mutableStateOf<String?>(null) }
    var fuelDialog by remember { mutableStateOf<com.sarish.seltosconnect.data.FuelEntry?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        PaneHeader("Scan a document", back)
        Text("Fuel receipts go to your fuel log; insurance, PUC and FASTag expiry dates become reminders. You confirm before anything is saved.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.padding(4.dp))
        PhotoButtons { uri ->
            busy = true; error = null; result = null
            scope.launch {
                try {
                    val img = withContext(Dispatchers.IO) { Media.imageBase64(ctx, uri) }
                    lastImage = img
                    result = AiFeatures.readDocument(ctx, img)
                } catch (e: Exception) { error = e.message }
                busy = false
            }
        }
        if (busy) Busy("Reading the document…")
        error?.let { Text(it, color = KiaRed) }
        result?.let { r ->
            val type = r.optString("type")
            Section(Modifier.padding(top = 12.dp)) {
                Text(r.optString("summary").ifBlank { type }, fontWeight = FontWeight.Bold)
                listOf("date" to "Date", "expiry_date" to "Valid till", "amount_inr" to "Amount ₹", "litres" to "Litres",
                    "price_per_litre" to "₹/litre", "odometer_km" to "Odometer", "provider" to "From").forEach { (k, label) ->
                    if (r.has(k) && !r.isNull(k) && r.optString(k).isNotBlank()) Text("$label: ${r.optString(k)}", fontSize = 14.sp)
                }
            }
            if (type == "fuel_bill" && r.optDouble("litres", 0.0) > 0) {
                Button(onClick = {
                    fuelDialog = newFuelEntry().copy(
                        time = parseDay(r.optString("date")) ?: System.currentTimeMillis(),
                        litres = r.optDouble("litres"),
                        amountInr = r.optDouble("amount_inr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        odometer = if (r.has("odometer_km") && !r.isNull("odometer_km")) r.optInt("odometer_km") else null,
                    )
                }) { Text("Add to fuel log") }
            }
            val expiry = parseDay(r.optString("expiry_date"))
            if (expiry != null) {
                val title = when (type) {
                    "insurance" -> "Insurance renewal"; "puc" -> "PUC certificate"; "fastag" -> "FASTag recharge"
                    "registration" -> "Registration renewal"; else -> "Document expiry"
                }
                Button(onClick = {
                    Store.saveReminder(ctx, Reminder(System.currentTimeMillis(), title, expiry, null, r.optString("provider")))
                    Toast.makeText(ctx, "Reminder added: $title", Toast.LENGTH_SHORT).show()
                }) { Text("Remind me before it expires") }
            }
            if (type == "service_invoice") {
                Button(onClick = { AiSession.pendingAuditImage = lastImage; openAudit() }) { Text("Audit this bill") }
            }
        }
    }
    fuelDialog?.let { f -> FuelDialog(f, isNew = true) { fuelDialog = null } }
}

// =============================== Noise diagnosis ===============================

@Composable
private fun NoisePane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { NoiseRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var audio by remember { mutableStateOf<String?>(null) }
    var situation by remember { mutableStateOf("While driving") }
    var desc by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) error = "Microphone permission is needed to record the noise."
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        PaneHeader("Noise check", back)
        Text("Experimental. Have someone else drive, hold the phone near where the noise comes from, and record 5–10 seconds.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("While driving", "Braking", "Turning", "Over bumps", "Accelerating", "Idling", "Cold start").forEach { s ->
                FilterChip(selected = situation == s, onClick = { situation = s }, label = { Text(s) })
            }
        }
        OutlinedTextField(desc, { desc = it }, label = { Text("Describe it (optional)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            if (!recording) {
                Button(onClick = {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        try { recorder.start(); recording = true; audio = null; result = null; error = null }
                        catch (e: Exception) { error = "Couldn't start recording: ${e.message}" }
                    }
                }) { Text(if (audio == null) "Record" else "Record again") }
            } else {
                Button(onClick = {
                    recording = false
                    try { audio = recorder.stop() } catch (e: Exception) { error = e.message }
                }) { Text("Stop") }
                Text("Recording… (max 15 s)", color = Bad, modifier = Modifier.align(Alignment.CenterVertically))
            }
            if (audio != null && !recording) {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        try { result = AiFeatures.diagnoseNoise(ctx, audio!!, "audio/aac", situation, desc) } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                }) { Text("Analyse") }
            }
        }
        if (busy) Busy("Listening…")
        error?.let { Text(it, color = KiaRed) }
        result?.let { r ->
            Section(Modifier.padding(top = 12.dp)) {
                Text("Heard: " + r.optString("heard"))
                Text(r.optString("advice"), fontWeight = FontWeight.SemiBold, color = urgencyColor(r.optString("urgency")),
                    modifier = Modifier.padding(top = 6.dp))
            }
            val causes = r.optJSONArray("likely_causes") ?: JSONArray()
            for (i in 0 until causes.length()) {
                val cse = causes.getJSONObject(i)
                Section {
                    Text(cse.optString("cause"), fontWeight = FontWeight.Bold)
                    Text("Likelihood: " + cse.optString("likelihood"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Check: " + cse.optString("how_to_check"), fontSize = 13.sp)
                }
            }
            Text(r.optString("confidence_note"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// =============================== Settings ===============================

@Composable
private fun AiSettingsPane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val changes by Store.changes.collectAsState()
    var key by remember { mutableStateOf(AiSettings.apiKey(ctx)) }
    var model by remember { mutableStateOf(AiSettings.model(ctx)) }
    var cap by remember { mutableStateOf(AiSettings.dailyCap(ctx).toString()) }
    var engine by remember { mutableStateOf(Store.carEngine(ctx)) }
    var gearbox by remember { mutableStateOf(Store.carGearbox(ctx)) }
    var hdr by remember { mutableStateOf(Store.str(ctx, "ivt_pid_header")) }
    var cmd by remember { mutableStateOf(Store.str(ctx, "ivt_pid_cmd")) }
    var byteIdx by remember { mutableStateOf(Store.str(ctx, "ivt_pid_byte")) }
    var scale by remember { mutableStateOf(Store.str(ctx, "ivt_pid_scale", "1")) }
    var offset by remember { mutableStateOf(Store.str(ctx, "ivt_pid_offset", "-40")) }
    var limit by remember { mutableStateOf(Store.str(ctx, "ivt_temp_limit")) }
    var uploading by remember { mutableStateOf(false) }
    val manual = remember(changes) { AiSettings.manualUri(ctx) }
    val calls = remember(changes) { AiSettings.callsToday(ctx) }

    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        Store.setStr(ctx, "ai_key", key.trim())
        uploading = true
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { Media.readBytes(ctx, uri) }
                withContext(Dispatchers.IO) { java.io.File(ctx.filesDir, "manual.pdf").writeBytes(bytes) }
                val fileUri = GeminiClient.uploadFile(ctx, bytes, "application/pdf", "Seltos owner's manual")
                Store.setStr(ctx, "manual_uri", fileUri)
                Store.setStr(ctx, "manual_exp", (System.currentTimeMillis() + 46 * 3600_000L).toString())
                Toast.makeText(ctx, "Manual uploaded", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, e.message ?: "Upload failed", Toast.LENGTH_LONG).show()
            }
            uploading = false
        }
    }

    fun save() {
        Store.setStr(ctx, "ai_key", key.trim()); Store.setStr(ctx, "ai_model", model.trim())
        Store.setStr(ctx, "ai_cap", cap.ifBlank { "60" })
        Store.setStr(ctx, "car_engine", engine.trim()); Store.setStr(ctx, "car_gearbox", gearbox.trim())
        Store.setStr(ctx, "ivt_pid_header", hdr.trim().uppercase()); Store.setStr(ctx, "ivt_pid_cmd", cmd.trim().uppercase())
        Store.setStr(ctx, "ivt_pid_byte", byteIdx.trim()); Store.setStr(ctx, "ivt_pid_scale", scale.trim())
        Store.setStr(ctx, "ivt_pid_offset", offset.trim()); Store.setStr(ctx, "ivt_temp_limit", limit.trim())
        Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaneHeader("AI settings", back)

        Section {
            Text("Gemini", fontWeight = FontWeight.Bold)
            OutlinedTextField(key, { key = it }, label = { Text("API key (from aistudio.google.com)") },
                visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Default ${AiSettings.DEFAULT_MODEL}. Use gemini-3.5-flash-lite to spend less.", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(cap, { cap = it.filter(Char::isDigit) }, label = { Text("Daily request limit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Used today: $calls", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("The key is stored only on this phone. Photos, recordings and your car data are sent to Google when you use an AI feature.",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Section {
            Text("Owner's manual", fontWeight = FontWeight.Bold)
            Text(if (manual != null) "Uploaded. The AI mechanic and bill auditor will use it." else
                "Optional. Add the Seltos owner's manual PDF so answers follow Kia's own schedule and procedures. " +
                    "Google keeps uploads for about 2 days; the app re-uploads when needed.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (uploading) Busy("Uploading manual…") else
                OutlinedButton(onClick = { pdf.launch(arrayOf("application/pdf")) }) { Text(if (manual == null) "Choose PDF" else "Replace PDF") }
        }

        Section {
            Text("Your car", fontWeight = FontWeight.Bold)
            OutlinedTextField(engine, { engine = it }, label = { Text("Engine") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(gearbox, { gearbox = it }, label = { Text("Gearbox") }, modifier = Modifier.fillMaxWidth())
        }

        Section {
            Text("IVT fluid temperature (advanced)", fontWeight = FontWeight.Bold)
            Text("Kia doesn't publish this reading. Enter values documented for your gearbox by the Hyundai/Kia OBD community " +
                "and compare with the dealer's scanner before trusting it. Leave blank to keep it off.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(hdr, { hdr = it }, label = { Text("Header, e.g. 7E1") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(cmd, { cmd = it }, label = { Text("Request") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(byteIdx, { byteIdx = it.filter(Char::isDigit) }, label = { Text("Byte #") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(scale, { scale = it }, label = { Text("× scale") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(offset, { offset = it }, label = { Text("+ offset") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(limit, { limit = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Alert above °C (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }

        Button(onClick = { save() }, modifier = Modifier.fillMaxWidth()) { Text("Save settings") }
    }
}
