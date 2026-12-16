package com.sarish.seltosconnect.data

import android.content.Context
import android.content.SharedPreferences
import com.sarish.seltosconnect.location.RouteCodec
import com.sarish.seltosconnect.location.RoutePoint
import com.sarish.seltosconnect.location.Stop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Parking(val lat: Double, val lon: Double, val accuracyM: Float, val time: Long)

data class Trip(
    val id: Long,
    val start: Long,
    val end: Long,
    val km: Double,
    val maxKmh: Double,
    val harshAccel: Int = 0,
    val harshBrake: Int = 0,
    val idleMin: Double = 0.0,
    val overRevSec: Int = 0,
    val obdLitres: Double? = null,
    val potholes: Int = 0,
    val coach: String? = null,
    /** Stops of 5+ minutes (or 1+ minute with the engine off) during the journey. */
    val stops: List<Stop> = emptyList(),
)

data class Reminder(
    val id: Long,
    val title: String,
    val dueDate: Long?,   // epoch millis, or null
    val dueKm: Int?,      // odometer reading, or null
    val notes: String,
)

data class FuelEntry(
    val id: Long,
    val time: Long,
    val litres: Double,
    val amountInr: Double,
    val odometer: Int?,
    val fullTank: Boolean,
    val note: String = "",
)

/** One engine start: resting voltage just before, and the lowest voltage while cranking. */
data class CrankEvent(val time: Long, val restV: Double, val minV: Double)

data class Pothole(val time: Long, val lat: Double, val lon: Double, val peakG: Double, val tripStart: Long)

data class AnomalyAlert(
    val time: Long,
    val key: String,
    val label: String,
    val value: Double,
    val expectedLow: Double,
    val expectedHigh: Double,
)

/**
 * Tiny on-device store (SharedPreferences + JSON). Everything stays on the phone.
 * [changes] bumps on every write so Compose screens can re-read.
 */
object Store {
    private const val FILE = "seltos_store"
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private fun p(c: Context) = prefs(c)
    fun bump() { _changes.value++ }

    // ---- Generic settings ------------------------------------------------
    fun str(c: Context, key: String, def: String = ""): String = p(c).getString(key, def) ?: def
    fun setStr(c: Context, key: String, v: String) { p(c).edit().putString(key, v).apply(); bump() }

    private fun arr(c: Context, key: String) = JSONArray(p(c).getString(key, "[]"))
    private fun putArr(c: Context, key: String, a: JSONArray, keepLast: Int = 0) {
        val out = if (keepLast > 0 && a.length() > keepLast) {
            JSONArray().also { n -> for (i in a.length() - keepLast until a.length()) n.put(a.get(i)) }
        } else a
        p(c).edit().putString(key, out.toString()).apply(); bump()
    }
    private fun <T> read(c: Context, key: String, f: (JSONObject) -> T): List<T> {
        val a = arr(c, key)
        return (0 until a.length()).map { f(a.getJSONObject(it)) }
    }
    private fun append(c: Context, key: String, o: JSONObject, keepLast: Int = 0) {
        val a = arr(c, key); a.put(o); putArr(c, key, a, keepLast)
    }

    // ---- Car profile -----------------------------------------------------
    fun carEngine(c: Context) = str(c, "car_engine", "1.5 Smartstream petrol, 1497 cc, non-turbo")
    fun carGearbox(c: Context) = str(c, "car_gearbox", "IVT (CVT-type automatic)")
    fun carDescription(c: Context) = "Kia Seltos HTK(O), India, ${carEngine(c)}, ${carGearbox(c)}"

    // ---- Paired devices --------------------------------------------------
    fun obdAddress(c: Context): String? = p(c).getString("obd_addr", null)
    fun setObdAddress(c: Context, addr: String) { p(c).edit().putString("obd_addr", addr).apply(); bump() }

    fun carBtAddress(c: Context): String? = p(c).getString("car_bt_addr", null)
    fun carBtName(c: Context): String? = p(c).getString("car_bt_name", null)
    fun setCarBt(c: Context, addr: String, name: String) {
        p(c).edit().putString("car_bt_addr", addr).putString("car_bt_name", name).apply(); bump()
    }
    fun autoTrips(c: Context) = p(c).getBoolean("auto_trips", true)
    fun setAutoTrips(c: Context, on: Boolean) { p(c).edit().putBoolean("auto_trips", on).apply(); bump() }

    // ---- Parking ---------------------------------------------------------
    fun parking(c: Context): Parking? {
        val s = p(c).getString("parking", null) ?: return null
        val o = JSONObject(s)
        return Parking(o.getDouble("lat"), o.getDouble("lon"), o.getDouble("acc").toFloat(), o.getLong("t"))
    }

    fun saveParking(c: Context, pk: Parking) {
        val o = JSONObject().put("lat", pk.lat).put("lon", pk.lon).put("acc", pk.accuracyM.toDouble()).put("t", pk.time)
        p(c).edit().putString("parking", o.toString()).apply(); bump()
    }

    // ---- Trips -----------------------------------------------------------
    private fun tripJson(t: Trip) = JSONObject()
        .put("id", t.id).put("s", t.start).put("e", t.end).put("km", t.km).put("max", t.maxKmh)
        .put("ha", t.harshAccel).put("hb", t.harshBrake).put("idle", t.idleMin).put("rev", t.overRevSec)
        .put("pot", t.potholes)
        .also { o -> t.obdLitres?.let { o.put("lit", it) }; t.coach?.let { o.put("coach", it) } }
        .also { o ->
            if (t.stops.isNotEmpty()) o.put("stops", JSONArray().also { a ->
                t.stops.forEach { s ->
                    a.put(JSONObject().put("s", s.start).put("e", s.end).put("lat", s.lat).put("lon", s.lon).put("off", s.engineOff))
                }
            })
        }

    private fun tripFrom(o: JSONObject) = Trip(
        id = o.getLong("id"), start = o.getLong("s"), end = o.getLong("e"),
        km = o.getDouble("km"), maxKmh = o.getDouble("max"),
        harshAccel = o.optInt("ha"), harshBrake = o.optInt("hb"), idleMin = o.optDouble("idle", 0.0),
        overRevSec = o.optInt("rev"), potholes = o.optInt("pot"),
        obdLitres = if (o.has("lit")) o.getDouble("lit") else null,
        coach = if (o.has("coach")) o.getString("coach") else null,
        stops = o.optJSONArray("stops")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                Stop(s.getLong("s"), s.getLong("e"), s.getDouble("lat"), s.getDouble("lon"), s.optBoolean("off"))
            }
        } ?: emptyList(),
    )

    fun trips(c: Context): List<Trip> = read(c, "trips", ::tripFrom).sortedByDescending { it.start }
    fun addTrip(c: Context, t: Trip, route: List<RoutePoint> = emptyList()) {
        if (route.size >= 2) saveRoute(c, t.id, route)
        append(c, "trips", tripJson(t), keepLast = 500)
        pruneRoutes(c)
    }
    fun updateTrip(c: Context, t: Trip) = writeTrips(c, trips(c).map { if (it.id == t.id) t else it })
    fun deleteTrip(c: Context, id: Long) {
        routeFile(c, id).delete()
        writeTrips(c, trips(c).filter { it.id != id })
    }

    // ---- Routes: one small text file per trip, files/routes/<trip id>.csv --------------
    private fun routeFile(c: Context, id: Long) = File(File(c.filesDir, "routes"), "$id.csv")
    fun hasRoute(c: Context, id: Long) = routeFile(c, id).exists()
    fun route(c: Context, id: Long): List<RoutePoint> =
        routeFile(c, id).takeIf { it.exists() }?.let { RouteCodec.decode(it.readText()) } ?: emptyList()
    fun saveRoute(c: Context, id: Long, points: List<RoutePoint>) {
        val f = routeFile(c, id)
        f.parentFile?.mkdirs()
        f.writeText(RouteCodec.encode(points))
    }
    /** Drop routes whose trip was trimmed off the 500-trip history. */
    private fun pruneRoutes(c: Context) {
        val keep = trips(c).map { "${it.id}.csv" }.toSet()
        File(c.filesDir, "routes").listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }
    private fun writeTrips(c: Context, list: List<Trip>) {
        val a = JSONArray(); list.sortedBy { it.start }.forEach { a.put(tripJson(it)) }; putArr(c, "trips", a)
    }

    // ---- Odometer --------------------------------------------------------
    /** Odometer reading you typed in, plus km from trips logged after that. */
    fun estimatedOdometer(c: Context): Int? {
        val base = p(c).getInt("odo_base", -1)
        if (base < 0) return null
        val since = p(c).getLong("odo_time", 0L)
        val added = trips(c).filter { it.start >= since }.sumOf { it.km }
        return base + added.toInt()
    }

    fun setOdometer(c: Context, km: Int) {
        p(c).edit().putInt("odo_base", km).putLong("odo_time", System.currentTimeMillis()).apply(); bump()
    }

    // ---- Reminders -------------------------------------------------------
    fun reminders(c: Context): List<Reminder> = read(c, "reminders") { o ->
        Reminder(
            id = o.getLong("id"),
            title = o.getString("title"),
            dueDate = if (o.has("date")) o.getLong("date") else null,
            dueKm = if (o.has("km")) o.getInt("km") else null,
            notes = o.optString("notes", ""),
        )
    }

    fun saveReminder(c: Context, r: Reminder) = writeReminders(c, reminders(c).filter { it.id != r.id } + r)
    fun deleteReminder(c: Context, id: Long) = writeReminders(c, reminders(c).filter { it.id != id })

    private fun writeReminders(c: Context, list: List<Reminder>) {
        val a = JSONArray()
        list.forEach { r ->
            val o = JSONObject().put("id", r.id).put("title", r.title).put("notes", r.notes)
            r.dueDate?.let { o.put("date", it) }
            r.dueKm?.let { o.put("km", it) }
            a.put(o)
        }
        putArr(c, "reminders", a)
    }

    // ---- Fuel log --------------------------------------------------------
    fun fuel(c: Context): List<FuelEntry> = read(c, "fuel") { o ->
        FuelEntry(
            o.getLong("id"), o.getLong("t"), o.getDouble("l"), o.getDouble("amt"),
            if (o.has("odo")) o.getInt("odo") else null, o.optBoolean("full", true), o.optString("note", ""),
        )
    }.sortedByDescending { it.time }

    fun saveFuel(c: Context, f: FuelEntry) {
        val a = JSONArray()
        (fuel(c).filter { it.id != f.id } + f).sortedBy { it.time }.forEach { e ->
            val o = JSONObject().put("id", e.id).put("t", e.time).put("l", e.litres).put("amt", e.amountInr)
                .put("full", e.fullTank).put("note", e.note)
            e.odometer?.let { o.put("odo", it) }
            a.put(o)
        }
        putArr(c, "fuel", a)
    }

    fun deleteFuel(c: Context, id: Long) {
        val keep = fuel(c).filter { it.id != id }
        p(c).edit().putString("fuel", "[]").apply()
        keep.forEach { saveFuel(c, it) }
        bump()
    }

    // ---- Battery crank events -------------------------------------------
    fun cranks(c: Context): List<CrankEvent> = read(c, "cranks") { o ->
        CrankEvent(o.getLong("t"), o.getDouble("rest"), o.getDouble("min"))
    }

    fun addCrank(c: Context, e: CrankEvent) =
        append(c, "cranks", JSONObject().put("t", e.time).put("rest", e.restV).put("min", e.minV), keepLast = 200)

    // ---- Potholes --------------------------------------------------------
    fun potholes(c: Context): List<Pothole> = read(c, "potholes") { o ->
        Pothole(o.getLong("t"), o.getDouble("lat"), o.getDouble("lon"), o.getDouble("g"), o.optLong("trip"))
    }.sortedByDescending { it.time }

    fun addPothole(c: Context, ph: Pothole) = append(
        c, "potholes",
        JSONObject().put("t", ph.time).put("lat", ph.lat).put("lon", ph.lon).put("g", ph.peakG).put("trip", ph.tripStart),
        keepLast = 2000,
    )

    fun clearPotholes(c: Context) = putArr(c, "potholes", JSONArray())

    // ---- Anomaly alerts --------------------------------------------------
    fun alerts(c: Context): List<AnomalyAlert> = read(c, "alerts") { o ->
        AnomalyAlert(o.getLong("t"), o.getString("k"), o.getString("lbl"), o.getDouble("v"), o.getDouble("lo"), o.getDouble("hi"))
    }.sortedByDescending { it.time }

    fun addAlert(c: Context, a: AnomalyAlert) = append(
        c, "alerts",
        JSONObject().put("t", a.time).put("k", a.key).put("lbl", a.label).put("v", a.value)
            .put("lo", a.expectedLow).put("hi", a.expectedHigh),
        keepLast = 100,
    )

    fun clearAlerts(c: Context) = putArr(c, "alerts", JSONArray())
}
