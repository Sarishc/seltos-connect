package com.sarish.seltosconnect.ui

import android.Manifest
import android.content.Context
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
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

/**
 * The chat survives switching tabs (kept here) and app restarts (saved in the Store, last 40 messages,
 * on this phone only).
 */
private object AiSession {
    private const val KEY = "ai_chat"
    private const val KEEP = 40
    val chat = mutableStateListOf<ChatMsg>()
    private var loaded = false
    var pendingAuditImage: String? = null

    fun load(c: Context) {
        if (loaded) return
        loaded = true
        try {
            val a = JSONArray(Store.str(c, KEY, "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { chat += ChatMsg(it.optBoolean("u"), it.optString("t")) }
        } catch (_: Exception) { }
    }

    fun save(c: Context) {
        val a = JSONArray()
        chat.takeLast(KEEP).forEach { a.put(JSONObject().put("u", it.fromUser).put("t", it.text)) }
        Store.setStr(c, KEY, a.toString())
    }
}

@Composable
fun AiScreen(modifier: Modifier) {
    var pane by remember { mutableStateOf(AiPane.HOME) }
    BackHandler(enabled = pane != AiPane.HOME) { pane = AiPane.HOME }
    val back = { pane = AiPane.HOME }
    // Sub-pages push in from the right and fall back to the left, like a navigation stack.
    AnimatedContent(
        targetState = pane,
        transitionSpec = {
            val forward = targetState != AiPane.HOME
            val dir = if (forward) 1 else -1
            (slideInHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { w -> dir * w / 5 } + fadeIn(tween(Motion.MEDIUM, delayMillis = 40))) togetherWith
                (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w -> -dir * w / 10 } + fadeOut(tween(Motion.SHORT))) using
                SizeTransform(clip = false)
        },
        label = "aiPane",
        modifier = modifier.fillMaxSize(),
    ) { p ->
        when (p) {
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Reveal(0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(start = 0.dp, end = 6.dp, bottom = 14.dp)) { GoldOrb(54.dp) }
                ScreenTitle("AI garage", "Concierge", "Gemini, grounded in your own car's data")
            }
        }
        if (!hasKey) Reveal(1) {
            LuxCard(accent = Ice.copy(alpha = 0.5f), onClick = { open(AiPane.SETTINGS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Outlined.Key)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Set up", color = Ice)
                        Text("Add your free Gemini API key from aistudio.google.com to turn on the AI features.",
                            color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        Reveal(2) {
            // Hero: the AI mechanic, with a soft ice halo around the mic
            LuxCard(onClick = { open(AiPane.CHAT) }, padding = 20.dp, accent = Ice.copy(alpha = 0.3f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("AI mechanic", color = Ice)
                        Text("Ask anything about your Seltos", color = Ink, fontSize = 18.sp, fontWeight = FontWeight(300),
                            lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))
                        Text("Text or voice · English, Hindi, Hinglish", color = Ink2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier.size(56.dp)
                            .background(Brush.radialGradient(listOf(Ice.copy(alpha = 0.35f), Color.Transparent)), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(44.dp).background(Brush.linearGradient(listOf(IceLight, Ice)), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Mic, null, tint = Bg)
                        }
                    }
                }
            }
        }
        Reveal(3) {
            Column {
                SectionHeader("Tools")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTile(Modifier.weight(1f), Icons.AutoMirrored.Outlined.ReceiptLong, "Audit a service bill", "Photo of the invoice") { open(AiPane.AUDIT) }
                    ToolTile(Modifier.weight(1f), Icons.Outlined.WarningAmber, "Read a warning light", "Photo of the dashboard") { open(AiPane.LIGHTS) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTile(Modifier.weight(1f), Icons.Outlined.DocumentScanner, "Scan a document", "Receipts, insurance, PUC") { open(AiPane.DOCS) }
                    ToolTile(Modifier.weight(1f), Icons.Outlined.GraphicEq, "Check a noise", "Record 5–10 seconds") { open(AiPane.NOISE) }
                }
            }
        }
        Reveal(4) {
            Column {
                LuxCard(onClick = { open(AiPane.SETTINGS) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.Tune, size = 36.dp)
                        Spacer(Modifier.width(14.dp))
                        Text("Settings · API key, manual, car details", color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight, null, tint = Ink3)
                    }
                }
                Footnote("Fault codes get AI explanations on the Health tab, and journeys get coaching on My car.", Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ToolTile(modifier: Modifier, icon: ImageVector, label: String, caption: String, onClick: () -> Unit) {
    LuxCard(modifier, onClick = onClick) {
        IconBadge(icon)
        Text(label, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 14.dp))
        Text(caption, color = Ink3, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

fun urgencyColor(u: String?): Color = when (u?.lowercase()) {
    "stop" -> KiaRed
    "soon", "early", "upsell", "monitor" -> Warn
    "unclear" -> Ink3
    else -> Good
}

/** A small capsule label for verdicts and urgencies. */
@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text.uppercase(), color = color, fontSize = 9.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight(600),
        modifier = Modifier.background(color.copy(alpha = 0.10f), CircleShape).border(1.dp, color.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Shared layout for the AI tool pages. */
@Composable
private fun ToolPage(title: String, intro: String, back: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)) {
        BackHeader(title, back)
        Text(intro, fontSize = 13.sp, color = Ink2, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        Spacer(Modifier.height(12.dp))
        content()
        Spacer(Modifier.height(16.dp))
    }
}

/** Camera and gallery buttons that hand back a photo URI. */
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
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(label, Modifier.weight(1f), icon = Icons.Outlined.PhotoCamera) { val u = Media.newPhotoUri(ctx); pending = u; camera.launch(u) }
        Pill("From gallery", Modifier.weight(1f), primary = false, icon = Icons.Outlined.PhotoLibrary) {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}

/**
 * Light markdown for AI replies: **bold** becomes bold, and "* " / "- " list items become bullets.
 * Headings lose their #s. Anything else is shown as written.
 */
private fun markdownLite(src: String): AnnotatedString = buildAnnotatedString {
    src.lines().forEachIndexed { i, raw ->
        if (i > 0) append("\n")
        var line = raw
        val t = line.trimStart()
        if (t.startsWith("* ") || t.startsWith("- ")) line = "•  " + t.drop(2)
        line = line.replace(Regex("^#{1,6}\\s*"), "")
        var rest = line
        while (true) {
            val a = rest.indexOf("**")
            val b = if (a >= 0) rest.indexOf("**", a + 2) else -1
            if (a < 0 || b < 0) { append(rest); break }
            append(rest.substring(0, a))
            withStyle(SpanStyle(fontWeight = FontWeight(600), color = IceLight)) { append(rest.substring(a + 2, b)) }
            rest = rest.substring(b + 2)
        }
    }
}

// =============================== AI mechanic chat ===============================

@Composable
private fun ChatPane(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { AiSession.load(ctx) }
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
                AiSession.save(ctx)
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

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 14.dp, vertical = 12.dp)) {
        BackHeader("AI mechanic", back) {
            if (msgs.isNotEmpty()) RoundIconButton(Icons.Outlined.EditNote, "New chat") { msgs.clear(); AiSession.save(ctx); error = null }
            RoundIconButton(if (speak) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, "Speak replies",
                tint = if (speak) Ice else Ink3) { speak = !speak; if (!speak) tts?.stop() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            ChoiceChip("English / Hinglish", selected = !hindi) { hindi = false }
            ChoiceChip("हिंदी", selected = hindi) { hindi = true }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), state = listState) {
            if (msgs.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 24.dp)) {
                    IconBadge(Icons.Outlined.AutoAwesome, size = 48.dp)
                    Text("How can I help with your Seltos?", color = Ink, fontSize = 18.sp, fontWeight = FontWeight(300),
                        modifier = Modifier.padding(top = 16.dp))
                    Text("I can see your trips, fuel log, reminders, alerts and the last scan.", color = Ink2, fontSize = 12.sp,
                        lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                    Eyebrow("Try asking", modifier = Modifier.padding(bottom = 10.dp))
                    ChipGroup {
                        listOf(
                            "Is my car healthy right now?",
                            "How much did I spend on fuel this month?",
                            "When is my next service due?",
                            "Mera mileage kam kyun ho gaya?",
                            "Explain my latest alert",
                        ).forEach { s -> ChoiceChip(s, selected = false) { send(s, voice = false) } }
                    }
                }
            }
            items(msgs) { m -> ChatBubble(m, Modifier.animateItem()) }
            if (busy) item {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar()
                    Spacer(Modifier.width(10.dp))
                    ThinkingDots("Thinking…")
                }
            }
        }
        error?.let { ErrorLine(it) }
        // Composer: a capsule with mic, text and a send button that lights up when there's something to send
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                .background(Brush.verticalGradient(listOf(CardTop, Card)), RoundedCornerShape(28.dp))
                .border(1.dp, Line, RoundedCornerShape(28.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            RoundIconButton(Icons.Outlined.Mic, "Speak") {
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hindi) "hi-IN" else "en-IN")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your AI mechanic")
                try { mic.launch(i) } catch (_: Exception) {
                    Toast.makeText(ctx, "Voice input isn't available on this phone", Toast.LENGTH_SHORT).show()
                }
            }
            OutlinedTextField(
                input, { input = it }, placeholder = { Text("Ask about your Seltos…", color = Ink3) },
                modifier = Modifier.weight(1f), maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                ),
            )
            RoundIconButton(Icons.AutoMirrored.Filled.Send, "Send", filled = true, enabled = !busy && input.isNotBlank()) { send(input, voice = false) }
        }
    }
}

@Composable
private fun Avatar() {
    Box(
        Modifier.size(28.dp).background(Brush.linearGradient(listOf(Ice.copy(alpha = 0.28f), Ice.copy(alpha = 0.08f))), CircleShape)
            .border(1.dp, Ice.copy(alpha = 0.3f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.AutoAwesome, null, tint = Ice, modifier = Modifier.size(14.dp)) }
}

@Composable
private fun ChatBubble(m: ChatMsg, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!m.fromUser) { Avatar(); Spacer(Modifier.width(10.dp)) }
        val shape = if (m.fromUser) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp)
        Text(
            if (m.fromUser) AnnotatedString(m.text) else markdownLite(m.text),
            color = Ink, fontSize = 14.sp, lineHeight = 21.sp,
            modifier = Modifier.widthIn(max = 290.dp)
                .background(
                    if (m.fromUser) Brush.linearGradient(listOf(Ice.copy(alpha = 0.24f), Ice.copy(alpha = 0.12f)))
                    else Brush.verticalGradient(listOf(CardTop, Card)),
                    shape,
                )
                .border(1.dp, if (m.fromUser) Ice.copy(alpha = 0.35f) else Line, shape)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        )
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

    ToolPage("Service-bill auditor", "Add one photo per page of the invoice or estimate. Best before you approve the work.", back) {
        PhotoButtons(if (images.isEmpty()) "Photograph bill" else "Add page") { uri ->
            scope.launch {
                try { images += withContext(Dispatchers.IO) { Media.imageBase64(ctx, uri, 2000) }; result = null }
                catch (e: Exception) { error = e.message }
            }
        }
        if (images.isNotEmpty()) {
            Eyebrow("${images.size} page(s) ready", color = Ice, modifier = Modifier.padding(top = 16.dp, bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Audit bill", Modifier.weight(1f), enabled = !busy, icon = Icons.Outlined.AutoAwesome) {
                    busy = true; error = null
                    scope.launch {
                        try { result = AiFeatures.auditBill(ctx, images.toList()) } catch (e: Exception) { error = e.message }
                        busy = false
                    }
                }
                Pill("Clear", Modifier.weight(1f), primary = false) { images.clear(); result = null }
            }
        }
        if (busy) ThinkingDots("Checking each line against the service schedule…")
        error?.let { ErrorLine(it) }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            LuxCard(accent = Ice.copy(alpha = 0.4f), padding = 18.dp) {
                Eyebrow("Invoice", color = Ice)
                Text(r.optString("workshop").ifBlank { "Invoice" }, color = Ink, fontSize = 18.sp, fontWeight = FontWeight(300), modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.padding(top = 12.dp)) {
                    if (r.has("total_inr") && !r.isNull("total_inr")) Column { Eyebrow("Total"); Metric("₹%,.0f".format(r.optDouble("total_inr")), size = 22.sp) }
                    val save = r.optDouble("possible_savings_inr", 0.0)
                    if (save > 0) Column { Eyebrow("Could save", color = Warn); Metric("₹%,.0f".format(save), size = 22.sp, color = Warn) }
                }
                Text(r.optString("summary"), color = Ink2, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp))
            }
            val items = r.optJSONArray("items") ?: JSONArray()
            if (items.length() > 0) SectionHeader("Line by line")
            for (i in 0 until items.length()) {
                val row = items.getJSONObject(i)
                val v = row.optString("verdict")
                LuxCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.optString("item"), color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        if (row.has("amount_inr") && !row.isNull("amount_inr")) Text("₹%,.0f".format(row.optDouble("amount_inr")), color = Ink, fontSize = 14.sp)
                    }
                    Row(Modifier.padding(top = 8.dp)) { Tag(v, urgencyColor(v)) }
                    Text(row.optString("reason"), fontSize = 12.sp, color = Ink2, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            r.optJSONArray("questions_to_ask")?.let { q ->
                if (q.length() > 0) {
                    SectionHeader("Ask the service advisor")
                    LuxCard {
                        for (i in 0 until q.length()) Text("•  ${q.getString(i)}", color = Ink, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
            Footnote("AI review of a photo. It can misread lines and doesn't know what the mechanic found, so use it to ask questions, not to accuse.")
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

    ToolPage("Warning-light scanner", "Park safely first. Photograph the instrument cluster with the lights showing.", back) {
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
        if (busy) ThinkingDots("Reading the dashboard…")
        error?.let { ErrorLine(it) }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            val lights = r.optJSONArray("lights") ?: JSONArray()
            if (lights.length() == 0) LuxCard { Text("No warning lights recognised.", color = Ink, fontSize = 14.sp) }
            for (i in 0 until lights.length()) {
                val l = lights.getJSONObject(i)
                val col = urgencyColor(l.optString("urgency"))
                LuxCard(accent = col.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(l.optString("name"), color = col, fontSize = 16.sp, fontWeight = FontWeight(400), modifier = Modifier.weight(1f))
                        Tag(when (l.optString("urgency")) { "stop" -> "Stop"; "soon" -> "Soon"; else -> "Info" }, col)
                    }
                    Text(l.optString("meaning"), color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
                    Text("What to do: " + l.optString("action"), color = Ink2, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            r.optString("note").takeIf { it.isNotBlank() }?.let { Footnote(it) }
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

    ToolPage("Scan a document",
        "Fuel receipts go to your fuel log; insurance, PUC and FASTag expiry dates become reminders. You confirm before anything is saved.", back) {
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
        if (busy) ThinkingDots("Reading the document…")
        error?.let { ErrorLine(it) }
        result?.let { r ->
            val type = r.optString("type")
            Spacer(Modifier.height(12.dp))
            LuxCard(accent = Ice.copy(alpha = 0.4f), padding = 18.dp) {
                Eyebrow(type.replace('_', ' ').ifBlank { "Document" }, color = Ice)
                Text(r.optString("summary").ifBlank { type }, color = Ink, fontSize = 16.sp, fontWeight = FontWeight(300),
                    lineHeight = 22.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                listOf("date" to "Date", "expiry_date" to "Valid till", "amount_inr" to "Amount ₹", "litres" to "Litres",
                    "price_per_litre" to "₹/litre", "odometer_km" to "Odometer", "provider" to "From").forEach { (k, label) ->
                    if (r.has(k) && !r.isNull(k) && r.optString(k).isNotBlank()) {
                        Hairline()
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                            Text(label, color = Ink2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(r.optString(k), color = Ink, fontSize = 13.sp)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (type == "fuel_bill" && r.optDouble("litres", 0.0) > 0) {
                    Pill("Add to fuel log", Modifier.fillMaxWidth(), icon = Icons.Outlined.LocalGasStation) {
                        fuelDialog = newFuelEntry().copy(
                            time = parseDay(r.optString("date")) ?: System.currentTimeMillis(),
                            litres = r.optDouble("litres"),
                            amountInr = r.optDouble("amount_inr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                            odometer = if (r.has("odometer_km") && !r.isNull("odometer_km")) r.optInt("odometer_km") else null,
                        )
                    }
                }
                val expiry = parseDay(r.optString("expiry_date"))
                if (expiry != null) {
                    val title = when (type) {
                        "insurance" -> "Insurance renewal"; "puc" -> "PUC certificate"; "fastag" -> "FASTag recharge"
                        "registration" -> "Registration renewal"; else -> "Document expiry"
                    }
                    Pill("Remind me before it expires", Modifier.fillMaxWidth(), primary = false, icon = Icons.Outlined.NotificationsActive) {
                        Store.saveReminder(ctx, Reminder(System.currentTimeMillis(), title, expiry, null, r.optString("provider")))
                        Toast.makeText(ctx, "Reminder added: $title", Toast.LENGTH_SHORT).show()
                    }
                }
                if (type == "service_invoice") {
                    Pill("Audit this bill", Modifier.fillMaxWidth(), primary = false, icon = Icons.AutoMirrored.Outlined.ReceiptLong) {
                        AiSession.pendingAuditImage = lastImage; openAudit()
                    }
                }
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

    ToolPage("Noise check",
        "Experimental. Have someone else drive, hold the phone near where the noise comes from, and record 5–10 seconds.", back) {
        Eyebrow("When does it happen?", modifier = Modifier.padding(bottom = 10.dp))
        // Wraps onto new lines, so every option is readable (no chip cut off at the screen edge)
        ChipGroup {
            listOf("While driving", "Braking", "Turning", "Over bumps", "Accelerating", "Idling", "Cold start").forEach { s ->
                ChoiceChip(s, selected = situation == s) { situation = s }
            }
        }
        OutlinedTextField(desc, { desc = it }, label = { Text("Describe it (optional)") }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
        Spacer(Modifier.height(14.dp))
        if (recording) {
            LuxCard(accent = Bad.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(Bad, true)
                    Spacer(Modifier.width(10.dp))
                    Text("Recording… (max 15 s)", color = Bad, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
                Pill("Stop", Modifier.fillMaxWidth().padding(top = 12.dp), icon = Icons.Outlined.Stop) {
                    recording = false
                    try { audio = recorder.stop() } catch (e: Exception) { error = e.message }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(if (audio == null) "Record" else "Record again", Modifier.weight(1f), primary = audio == null, icon = Icons.Outlined.Mic) {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        try { recorder.start(); recording = true; audio = null; result = null; error = null }
                        catch (e: Exception) { error = "Couldn't start recording: ${e.message}" }
                    }
                }
                if (audio != null) {
                    Pill("Analyse", Modifier.weight(1f), enabled = !busy, icon = Icons.Outlined.AutoAwesome) {
                        busy = true; error = null
                        scope.launch {
                            try { result = AiFeatures.diagnoseNoise(ctx, audio!!, "audio/aac", situation, desc) } catch (e: Exception) { error = e.message }
                            busy = false
                        }
                    }
                }
            }
        }
        if (busy) ThinkingDots("Listening…")
        error?.let { ErrorLine(it) }
        result?.let { r ->
            Spacer(Modifier.height(12.dp))
            val col = urgencyColor(r.optString("urgency"))
            LuxCard(accent = col.copy(alpha = 0.45f), padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("What I heard", color = Ice, modifier = Modifier.weight(1f))
                    Tag(r.optString("urgency").ifBlank { "monitor" }, col)
                }
                Text(r.optString("heard"), color = Ink, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
                Text(r.optString("advice"), color = col, fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight(500), modifier = Modifier.padding(top = 8.dp))
            }
            val causes = r.optJSONArray("likely_causes") ?: JSONArray()
            if (causes.length() > 0) SectionHeader("Likely causes")
            for (i in 0 until causes.length()) {
                val cse = causes.getJSONObject(i)
                LuxCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(cse.optString("cause"), color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Tag(cse.optString("likelihood"), if (cse.optString("likelihood") == "high") Warn else Ink2)
                    }
                    Text("Check: " + cse.optString("how_to_check"), fontSize = 12.sp, color = Ink2, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Footnote(r.optString("confidence_note"))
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp)) {
        BackHeader("AI settings", back)

        SectionHeader("Gemini")
        LuxCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(key, { key = it }, label = { Text("API key (from aistudio.google.com)") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Footnote("Default ${AiSettings.DEFAULT_MODEL}. Use gemini-3.5-flash-lite to spend less.")
                OutlinedTextField(cap, { cap = it.filter(Char::isDigit) }, label = { Text("Daily request limit") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Used today: $calls", fontSize = 12.sp, color = Ink2)
                Footnote("The key is stored only on this phone. Photos, recordings and your car data are sent to Google when you use an AI feature.")
            }
        }

        SectionHeader("Owner's manual")
        LuxCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Outlined.PictureAsPdf, if (manual != null) Good else Ice, 36.dp)
                Spacer(Modifier.width(14.dp))
                Text(if (manual != null) "Uploaded. The AI mechanic and bill auditor will use it." else
                    "Optional. Add the Seltos owner's manual PDF so answers follow Kia's own schedule and procedures. " +
                        "Google keeps uploads for about 2 days; the app re-uploads when needed.",
                    fontSize = 12.sp, color = Ink2, lineHeight = 18.sp, modifier = Modifier.weight(1f))
            }
            if (uploading) ThinkingDots("Uploading manual…") else
                Pill(if (manual == null) "Choose PDF" else "Replace PDF", Modifier.padding(top = 12.dp), primary = false) {
                    pdf.launch(arrayOf("application/pdf"))
                }
        }

        SectionHeader("Your car")
        LuxCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(engine, { engine = it }, label = { Text("Engine") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(gearbox, { gearbox = it }, label = { Text("Gearbox") }, modifier = Modifier.fillMaxWidth())
            }
        }

        SectionHeader("IVT fluid temperature · advanced")
        LuxCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Footnote("Kia doesn't publish this reading. Enter values documented for your gearbox by the Hyundai/Kia OBD community " +
                    "and compare with the dealer's scanner before trusting it. Leave blank to keep it off.")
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
        }

        Pill("Save settings", Modifier.fillMaxWidth().padding(top = 8.dp)) { save() }
        Spacer(Modifier.height(16.dp))
    }
}
