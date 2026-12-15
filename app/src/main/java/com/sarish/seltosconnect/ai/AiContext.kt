package com.sarish.seltosconnect.ai

import android.content.Context
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.obd.ObdStatus
import com.sarish.seltosconnect.predict.AnomalyDetector
import com.sarish.seltosconnect.predict.BatteryMath
import com.sarish.seltosconnect.predict.FuelMath
import com.sarish.seltosconnect.predict.IvtHealth
import com.sarish.seltosconnect.reminders.Due
import com.sarish.seltosconnect.reminders.ReminderWorker
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Everything the app knows about the car, as compact JSON for the AI.
 * This is how the mechanic chat can answer "ask your data" questions without a database query layer.
 */
object AiContext {
    private val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun build(c: Context): String {
        val o = JSONObject()
        o.put("today", day.format(Date()))
        o.put("car", Store.carDescription(c))
        Store.estimatedOdometer(c)?.let { o.put("odometer_km_estimated", it) }

        val obd = App.obd
        if (obd.status.value == ObdStatus.CONNECTED) {
            val l = obd.live.value
            o.put("live_obd", JSONObject().apply {
                put("engine_on", l.engineOn)
                l.rpm?.let { put("rpm", it) }; l.speedKmh?.let { put("speed_kmh", it) }
                l.coolantC?.let { put("coolant_c", it) }; l.batteryV?.let { put("battery_v", it) }
                l.loadPct?.let { put("engine_load_pct", it) }; l.throttlePct?.let { put("throttle_pct", it) }
                l.intakeC?.let { put("intake_air_c", it) }; l.fuelPct?.let { put("fuel_level_pct", it) }
                l.kmpl?.let { put("instant_kmpl", "%.1f".format(it)) }
                l.stftPct?.let { put("short_term_fuel_trim_pct", "%.1f".format(it)) }
                l.ltftPct?.let { put("long_term_fuel_trim_pct", "%.1f".format(it)) }
                l.rpmPerKmh?.let { put("ivt_rpm_per_kmh", "%.1f".format(it)) }
                l.ivtTempC?.let { put("ivt_fluid_temp_c", it) }
            })
        } else o.put("live_obd", "dongle not connected")

        obd.lastReport?.let { r ->
            o.put("last_fault_scan", JSONObject()
                .put("check_engine_light_on", r.milOn)
                .put("stored_codes", JSONArray(r.stored))
                .put("pending_codes", JSONArray(r.pending)))
        }

        val odo = Store.estimatedOdometer(c)
        o.put("reminders", JSONArray().apply {
            Store.reminders(c).forEach { r ->
                put(JSONObject().put("title", r.title).put("status", Due.state(r, odo).name.lowercase())
                    .put("due", ReminderWorker.describe(r, odo)).put("notes", r.notes))
            }
        })

        val fuel = Store.fuel(c)
        val fs = FuelMath.stats(fuel)
        o.put("fuel", JSONObject().apply {
            fs.avgKmpl?.let { put("average_kmpl", "%.1f".format(it)) }
            fs.lastKmpl?.let { put("last_tank_kmpl", "%.1f".format(it)) }
            fs.costPerKm?.let { put("cost_per_km_inr", "%.2f".format(it)) }
            put("fills", JSONArray().apply {
                fuel.take(30).forEach { f ->
                    put(JSONObject().put("date", day.format(Date(f.time))).put("litres", f.litres)
                        .put("amount_inr", f.amountInr).put("odometer", f.odometer ?: JSONObject.NULL).put("full_tank", f.fullTank))
                }
            })
        })

        o.put("trips", JSONArray().apply {
            Store.trips(c).take(40).forEach { t ->
                put(JSONObject().put("start", time.format(Date(t.start)))
                    .put("minutes", (t.end - t.start) / 60000).put("km", "%.1f".format(t.km))
                    .put("max_kmh", t.maxKmh.toInt()).put("harsh_accel", t.harshAccel).put("harsh_brake", t.harshBrake)
                    .put("idle_min", "%.1f".format(t.idleMin)).put("over_rev_sec", t.overRevSec)
                    .put("potholes", t.potholes)
                    .apply { t.obdLitres?.let { put("obd_kmpl", "%.1f".format(t.km / it)) } })
            }
        })

        val bh = BatteryMath.health(Store.cranks(c))
        o.put("battery", JSONObject().put("status", bh.label).put("engine_starts_measured", bh.samples).apply {
            bh.lastMinV?.let { put("cranking_min_v", "%.2f".format(it)) }
            bh.lastRestV?.let { put("resting_v", "%.2f".format(it)) }
            bh.daysToFailure?.let { put("forecast_days_until_unreliable", it) }
        })

        val ivt = IvtHealth.status.value
        o.put("ivt", JSONObject().put("rpm_flare_events", ivt.flares).put("km_observed", ivt.km.toInt())
            .put("speed_bands_learned", "${ivt.ratioLearned}/4").apply { ivt.lastTempC?.let { put("fluid_temp_c", it) } })

        o.put("anomaly_alerts", JSONArray().apply {
            Store.alerts(c).take(10).forEach { a ->
                put(JSONObject().put("when", time.format(Date(a.time))).put("signal", a.label)
                    .put("value", "%.1f".format(a.value)).put("normal_range", "%.1f to %.1f".format(a.expectedLow, a.expectedHigh)))
            }
        })
        o.put("learned_normals", JSONArray().apply {
            AnomalyDetector.describe().forEach { (k, m, s) -> put(JSONObject().put("signal", k).put("mean", "%.2f".format(m)).put("std", "%.2f".format(s))) }
        })
        Store.parking(c)?.let { o.put("parked_at", time.format(Date(it.time))) }
        return o.toString()
    }
}
