package com.sarish.seltosconnect.ai

import android.content.Context
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.data.Trip
import org.json.JSONArray
import org.json.JSONObject

data class ChatMsg(val fromUser: Boolean, val text: String)

/** Prompts and calls for every Gemini-backed feature. */
object AiFeatures {

    private fun persona(c: Context) = """
        You are an experienced, honest car mechanic in India who specialises in Kia and Hyundai.
        The owner's car: ${Store.carDescription(c)}. It has no factory telematics (no Kia Connect).
        Rules:
        - Base answers on the CAR DATA provided. Never invent readings, codes or history that are not in it.
        - If something could be unsafe (overheating, brake or steering faults, flashing check-engine light,
          fuel smell, smoke), say clearly to stop driving and get help, before anything else.
        - Costs are rough ranges in Indian rupees (₹). Say they are estimates; prices vary by city.
        - If you're unsure, say so and suggest what to check or which question to ask the workshop.
        - Kia-specific details you aren't sure of: say "check your owner's manual or the dealer".
    """.trimIndent()

    // ---- 1. AI mechanic chat + ask your data + voice -----------------------
    suspend fun chat(c: Context, history: List<ChatMsg>, voice: Boolean): String {
        val system = persona(c) + """

            You also answer questions about the owner's own data (trips, fuel spend, mileage, reminders,
            battery, alerts) by calculating from the CAR DATA JSON. Show the numbers you used.
            Reply in the same language and style as the owner: English, Hindi or Hinglish.
        """.trimIndent() + if (voice) {
            "\nThis is a spoken conversation while driving: answer in at most 3 short sentences, no lists, no markdown, no emojis."
        } else "\nKeep answers short and practical. Use simple markdown only when a list helps."

        val first = mutableListOf<Part>(Part.Text("CAR DATA (JSON):\n" + AiContext.build(c)))
        AiSettings.ensureManual(c)?.let {
            first += Part.FileRef("application/pdf", it)
            first += Part.Text("The attached PDF is this car's owner's manual. Prefer it for maintenance intervals, fluids, warning lights and procedures, and mention the section.")
        }
        val turns = mutableListOf(Turn("user", first), Turn("model", listOf(Part.Text("Got it. I have the car data."))))
        history.takeLast(20).forEach { turns += Turn(if (it.fromUser) "user" else "model", listOf(Part.Text(it.text))) }
        return GeminiClient.generate(c, system, turns)
    }

    // ---- 2. Fault-code explainer with cost estimate -------------------------
    suspend fun explainCodes(c: Context, stored: List<String>, pending: List<String>, milOn: Boolean): JSONArray {
        val prompt = """
            Fault codes read from the car. Check-engine light ${if (milOn) "ON" else "off"}.
            Stored: ${stored.joinToString().ifEmpty { "none" }}
            Pending: ${pending.joinToString().ifEmpty { "none" }}
            CAR DATA: ${AiContext.build(c)}

            Return JSON: {"items":[{"code":"P0301","meaning":"plain English",
              "likely_causes":["most likely first"],"urgency":"drive" | "soon" | "stop",
              "what_to_do":"one or two sentences","dealer_cost_inr":"₹x–₹y","local_garage_cost_inr":"₹x–₹y",
              "confidence":"high" | "medium" | "low"}]}
            urgency: "stop" = unsafe or could damage the engine now; "soon" = within a week or two; "drive" = can wait for the next service.
            For Kia-specific codes you don't know exactly, say so in meaning and use confidence "low".
        """.trimIndent()
        return GeminiClient.generateJson(c, persona(c), listOf(Turn("user", listOf(Part.Text(prompt))))).optJSONArray("items") ?: JSONArray()
    }

    // ---- 3. Service-bill auditor -------------------------------------------
    suspend fun auditBill(c: Context, imagesB64: List<String>): JSONObject {
        val parts = mutableListOf<Part>()
        imagesB64.forEach { parts += Part.Inline("image/jpeg", it) }
        val manual = AiSettings.ensureManual(c)
        manual?.let { parts += Part.FileRef("application/pdf", it) }
        parts += Part.Text("""
            These photos are a service invoice / estimate from a workshop for this car.
            CAR DATA: ${AiContext.build(c)}
            ${if (manual != null) "The PDF is the owner's manual; use its maintenance schedule." else "Use Kia India's typical maintenance schedule for this engine and gearbox, and say where you're unsure."}

            Audit every line. Return JSON:
            {"workshop":"name if visible","date":"yyyy-mm-dd or null","odometer_on_bill":number or null,
             "items":[{"item":"as written","amount_inr":number or null,
               "verdict":"needed" | "early" | "upsell" | "unclear",
               "reason":"short: e.g. due every 10,000 km / 1 year; not in schedule; fair if X was found"}],
             "total_inr":number or null,"possible_savings_inr":number,
             "summary":"2-3 sentences: what to question at the counter, politely",
             "questions_to_ask":["specific questions for the service advisor"]}
            "upsell" = add-ons not in the schedule (e.g. engine flush, injector cleaning, AC disinfectant, extra coatings)
            unless the bill shows a reason. "early" = in the schedule but not yet due at this odometer/age.
            Mandatory labour and consumables tied to a needed job are "needed". If a line is unreadable, use "unclear".
        """.trimIndent())
        return GeminiClient.generateJson(c, persona(c), listOf(Turn("user", parts)))
    }

    // ---- 4. Warning-light scanner -------------------------------------------
    suspend fun scanWarningLights(c: Context, imageB64: String): JSONObject {
        val parts = listOf(
            Part.Inline("image/jpeg", imageB64),
            Part.Text("""
                This is a photo of the car's instrument cluster. Identify every warning or indicator light that is lit.
                Return JSON: {"lights":[{"name":"e.g. Engine coolant temperature warning","color":"red" | "amber" | "green" | "blue" | "white",
                  "meaning":"one sentence","urgency":"stop" | "soon" | "info","action":"what to do now"}],
                  "note":"anything else visible, e.g. a message on the display, or that the photo is unclear"}
                Red lights generally mean stop safely. If no warning light is lit, return an empty list and say so in note.
            """.trimIndent()),
        )
        return GeminiClient.generateJson(c, persona(c), listOf(Turn("user", parts)))
    }

    // ---- 5. Smart document capture ------------------------------------------
    suspend fun readDocument(c: Context, imageB64: String): JSONObject {
        val parts = listOf(
            Part.Inline("image/jpeg", imageB64),
            Part.Text("""
                Read this car-related document photo (Indian fuel receipt, insurance policy, PUC certificate,
                service invoice, RC, FASTag recharge, or other). Return JSON:
                {"type":"fuel_bill" | "insurance" | "puc" | "service_invoice" | "registration" | "fastag" | "other",
                 "date":"yyyy-mm-dd or null","expiry_date":"yyyy-mm-dd or null (policy end, PUC valid till, etc.)",
                 "amount_inr":number or null,"litres":number or null,"price_per_litre":number or null,
                 "odometer_km":number or null,"provider":"company / pump / workshop or null",
                 "summary":"one short line describing it"}
                Only fill fields you can actually read. Do not include policy, chassis or registration numbers.
            """.trimIndent()),
        )
        return GeminiClient.generateJson(c, "You extract fields from photos of documents accurately and never guess unreadable values.", listOf(Turn("user", parts)))
    }

    // ---- 6. Noise diagnosis (experimental) ----------------------------------
    suspend fun diagnoseNoise(c: Context, audioB64: String, mime: String, situation: String, description: String): JSONObject {
        val parts = listOf(
            Part.Inline(mime, audioB64),
            Part.Text("""
                This is a phone recording of a noise from the car. When it happens: $situation.
                Owner's description: ${description.ifBlank { "none" }}
                CAR DATA: ${AiContext.build(c)}
                Return JSON: {"heard":"what the noise sounds like to you, or that it isn't audible",
                 "likely_causes":[{"cause":"...","likelihood":"high" | "medium" | "low","how_to_check":"..."}],
                 "urgency":"stop" | "soon" | "monitor","advice":"one or two sentences",
                 "confidence_note":"how reliable a phone recording is for this"}
                Be cautious: phone recordings are noisy. Rank causes common on this car type first.
            """.trimIndent()),
        )
        return GeminiClient.generateJson(c, persona(c), listOf(Turn("user", parts)))
    }

    // ---- 7. Eco-driving coach -----------------------------------------------
    suspend fun coachTrip(c: Context, t: Trip, recent: List<Trip>): String {
        fun j(x: Trip) = JSONObject().put("km", "%.1f".format(x.km)).put("minutes", (x.end - x.start) / 60000)
            .put("harsh_accel", x.harshAccel).put("harsh_brake", x.harshBrake).put("idle_min", "%.1f".format(x.idleMin))
            .put("over_rev_sec", x.overRevSec).put("max_kmh", x.maxKmh.toInt())
            .apply { x.obdLitres?.let { put("kmpl", "%.1f".format(x.km / it)) } }
        val prompt = """
            Coach the owner on this trip, comparing it with their recent trips.
            THIS TRIP: ${j(t)}
            RECENT TRIPS: ${JSONArray().also { a -> recent.take(15).forEach { a.put(j(it)) } }}
            Give: a one-line verdict, then at most 3 specific, friendly tips that would raise km/l or reduce wear
            on this IVT petrol car (smooth throttle, anticipation, idling, speed). Quote the numbers. Under 90 words. No markdown headers.
        """.trimIndent()
        return GeminiClient.generate(c, persona(c), listOf(Turn("user", listOf(Part.Text(prompt)))))
    }
}
