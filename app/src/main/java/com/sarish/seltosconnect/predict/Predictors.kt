package com.sarish.seltosconnect.predict

import android.content.Context
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.Notify
import com.sarish.seltosconnect.data.AnomalyAlert
import com.sarish.seltosconnect.data.CrankEvent
import com.sarish.seltosconnect.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import kotlin.math.abs

/**
 * On-device anomaly detection. For each signal, in a fixed operating condition
 * (e.g. coolant while cruising warm), it learns your car's normal range and raises
 * an alert when readings stay well outside it. Nothing leaves the phone.
 */
object AnomalyDetector {
    private const val MIN_SAMPLES = 300L
    private const val Z_LIMIT = 4.0
    private const val CONSECUTIVE = 8
    private const val COOLDOWN_MS = 12 * 3600_000L

    private val baselines = mutableMapOf<String, Baseline>()
    private val streak = mutableMapOf<String, Int>()
    private val lastAlert = mutableMapOf<String, Long>()
    private var loaded = false
    private var updates = 0

    private val _progress = MutableStateFlow<Map<String, Long>>(emptyMap())
    /** samples learned per signal, for the UI */
    val progress: StateFlow<Map<String, Long>> = _progress

    /**
     * @param minStd floor on the spread, so a very steady signal doesn't alert on tiny wobbles
     */
    fun observe(c: Context, key: String, label: String, value: Double, minStd: Double) {
        load(c)
        val b = baselines.getOrPut(key) { Baseline() }
        val sd = maxOf(b.std, minStd)
        val z = if (b.n >= MIN_SAMPLES) abs(value - b.mean) / sd else 0.0

        if (z >= Z_LIMIT) {
            val s = (streak[key] ?: 0) + 1
            streak[key] = s
            val now = System.currentTimeMillis()
            if (s == CONSECUTIVE && now - (lastAlert[key] ?: 0) > COOLDOWN_MS) {
                lastAlert[key] = now
                val lo = b.mean - 3 * sd; val hi = b.mean + 3 * sd
                Store.addAlert(c, AnomalyAlert(now, key, label, value, lo, hi))
                Notify.send(
                    c, App.CH_ALERTS, 1000 + Math.floorMod(key.hashCode(), 500),
                    "Unusual $label",
                    "%.1f, your normal is %.1f–%.1f. Tap to ask the AI mechanic.".format(value, lo, hi),
                    tab = 1,
                )
            }
            return   // don't learn from abnormal readings
        }
        streak[key] = 0
        b.add(value)
        if (++updates % 50 == 0) save(c)
    }

    fun reset(c: Context) {
        baselines.clear(); streak.clear(); save(c)
    }

    fun describe(): List<Triple<String, Double, Double>> =
        baselines.filter { it.value.n >= MIN_SAMPLES }.map { Triple(it.key, it.value.mean, it.value.std) }

    private fun load(c: Context) {
        if (loaded) return
        loaded = true
        val o = JSONObject(Store.str(c, "baselines", "{}"))
        o.keys().forEach { k ->
            val b = o.getJSONObject(k)
            baselines[k] = Baseline(b.getLong("n"), b.getDouble("m"), b.getDouble("v"))
        }
        _progress.value = baselines.mapValues { it.value.n }
    }

    fun save(c: Context) {
        val o = JSONObject()
        baselines.forEach { (k, b) -> o.put(k, JSONObject().put("n", b.n).put("m", b.mean).put("v", b.variance)) }
        Store.prefs(c).edit().putString("baselines", o.toString()).apply()
        _progress.value = baselines.mapValues { it.value.n }
    }
}

data class IvtStatus(
    val flares: Int,
    val km: Double,
    val flaresPer100Km: Double?,
    val ratioLearned: Int,      // speed bands with a learned normal ratio (of 4)
    val lastTempC: Double?,
)

/**
 * IVT health. A CVT-type gearbox changes its ratio continuously, so "slip" shows up as
 * engine-speed flares: RPM jumps while road speed and throttle stay steady.
 * The RPM-per-km/h ratio in each speed band is also learned as a baseline.
 */
object IvtHealth {
    private var prevT = 0L; private var prevRpm = 0; private var prevSpeed = 0; private var prevThr = 0
    private var lastFlare = 0L
    private var flares = -1; private var km = 0.0
    private var lastTemp: Double? = null

    private val _status = MutableStateFlow(IvtStatus(0, 0.0, null, 0, null))
    val status: StateFlow<IvtStatus> = _status

    fun observe(c: Context, t: Long, rpm: Int?, speed: Int?, throttle: Int?) {
        if (flares < 0) {
            flares = Store.str(c, "ivt_flares", "0").toIntOrNull() ?: 0
            km = Store.str(c, "ivt_km", "0").toDoubleOrNull() ?: 0.0
        }
        if (rpm == null || speed == null) return
        val dt = (t - prevT) / 1000.0
        if (prevT > 0 && dt in 0.05..2.0) km += speed * dt / 3600.0

        if (speed >= 10 && rpm > 600) {
            val band = when { speed < 30 -> 0; speed < 60 -> 1; speed < 90 -> 2; else -> 3 }
            AnomalyDetector.observe(c, "ivt_ratio_$band", "IVT ratio (RPM per km/h, band ${band + 1})", rpm.toDouble() / speed, minStd = 2.0)
        }
        if (prevT > 0 && dt <= 1.5 && throttle != null && speed >= 15 &&
            rpm - prevRpm >= 350 && abs(speed - prevSpeed) <= 1 && abs(throttle - prevThr) <= 3 &&
            t - lastFlare > 5000
        ) {
            flares++; lastFlare = t
        }
        prevT = t; prevRpm = rpm; prevSpeed = speed; prevThr = throttle ?: prevThr
        publish(c)
    }

    fun observeTemp(c: Context, tempC: Double) {
        lastTemp = tempC
        AnomalyDetector.observe(c, "ivt_temp", "IVT fluid temperature (°C)", tempC, minStd = 3.0)
        val limit = Store.str(c, "ivt_temp_limit").toDoubleOrNull()
        if (limit != null && tempC >= limit) {
            Notify.send(c, App.CH_ALERTS, 77, "IVT is hot: %.0f °C".format(tempC),
                "Ease off, avoid stop-go crawling and let it cool. Your limit is %.0f °C.".format(limit), tab = 1)
        }
    }

    private var publishes = 0
    private fun publish(c: Context) {
        val learned = (0..3).count { b -> AnomalyDetector.progress.value["ivt_ratio_$b"]?.let { it >= 300 } == true }
        _status.value = IvtStatus(flares, km, if (km >= 50) flares * 100.0 / km else null, learned, lastTemp)
        if (++publishes % 100 == 0) {
            Store.prefs(c).edit().putString("ivt_flares", flares.toString()).putString("ivt_km", km.toString()).apply()
        }
    }
}

/**
 * Captures the battery voltage dip each time the engine is cranked.
 * Needs the dongle connected before you start the engine (ignition ON first).
 */
object CrankCapture {
    private val samples = ArrayDeque<Pair<Long, Double>>()
    private var lastRpm = 0

    fun voltage(t: Long, v: Double) {
        samples.addLast(t to v)
        while (samples.isNotEmpty() && t - samples.first().first > 20_000) samples.removeFirst()
    }

    fun rpm(c: Context, t: Long, rpm: Int?) {
        val r = rpm ?: 0
        if (lastRpm < 300 && r >= 500) {
            val crankWindow = samples.filter { t - it.first <= 5000 }.map { it.second }
            val before = samples.filter { t - it.first in 5001..20_000 }.map { it.second }
            val minV = crankWindow.minOrNull()
            val restV = before.maxOrNull() ?: crankWindow.maxOrNull()
            if (minV != null && restV != null && restV - minV >= 0.5) {
                Store.addCrank(c, CrankEvent(t, restV, minV))
                val h = BatteryMath.health(Store.cranks(c))
                if (h.label == "Replace soon" || (h.daysToFailure != null && h.daysToFailure < 30)) {
                    Notify.send(
                        c, App.CH_ALERTS, 88, "Battery getting weak",
                        "Cranking dipped to %.1f V. %s".format(minV,
                            h.daysToFailure?.let { "Forecast: about $it days before starting gets unreliable." } ?: "Get it load-tested."),
                        tab = 1,
                    )
                }
            }
            samples.clear()
        }
        lastRpm = r
    }
}
