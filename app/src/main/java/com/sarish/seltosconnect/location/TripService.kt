package com.sarish.seltosconnect.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.MainActivity
import com.sarish.seltosconnect.data.Parking
import com.sarish.seltosconnect.data.Pothole
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.data.Trip
import com.sarish.seltosconnect.obd.ObdStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

data class TripLive(
    val running: Boolean = false,
    val start: Long = 0,
    val km: Double = 0.0,
    val maxKmh: Double = 0.0,
    val harshAccel: Int = 0,
    val harshBrake: Int = 0,
    val idleSec: Int = 0,
    val overRevSec: Int = 0,
    val potholes: Int = 0,
    val stops: Int = 0,
)

/**
 * Records a drive with the phone's GPS (and the OBD dongle when connected):
 * distance, route, stops, harsh driving events, idling, over-revving, fuel used and potholes.
 * GPS goes through [TrackFilter] first, and [TripSegmenter] decides stops and whether the drive
 * is worth saving. At the end it saves the trip, its route and the parking spot.
 */
class TripService : Service(), LocationListener, SensorEventListener {

    private var last: Location? = null
    private var gpsSpeedKmh: Double? = null
    private var gpsSpeedAt = 0L
    private var lm: LocationManager? = null
    private var sm: SensorManager? = null
    private var scope: CoroutineScope? = null
    private var fuelAtStart: Double? = null
    private var lastPothole = 0L
    private var filter = TrackFilter()
    private var segmenter = TripSegmenter()
    private var route = RouteRecorder()
    private var distanceM = 0.0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishTrip()
            return START_NOT_STICKY
        }
        if (_live.value.running) return START_STICKY

        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, buildNotification("Recording trip…"),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            )
        } catch (e: Exception) {
            // Location permission missing, or started from the background without an exemption
            stopSelf()
            return START_NOT_STICKY
        }
        _live.value = TripLive(running = true, start = System.currentTimeMillis())
        last = null; fuelAtStart = null; distanceM = 0.0
        filter = TrackFilter(); segmenter = TripSegmenter(); route = RouteRecorder()
        startGps()
        startSensors()
        startTicker()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        lm = getSystemService(LocationManager::class.java)
        try {
            lm?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 3f, this, Looper.getMainLooper())
        } catch (e: SecurityException) {
            stopSelf()
        }
    }

    private fun startSensors() {
        sm = getSystemService(SensorManager::class.java)
        sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    /** Once a second: driving events from OBD speed (or GPS), idling, over-revving, OBD auto-connect. */
    private fun startTicker() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope?.launch {
            var prevSpeed: Double? = null
            var lastAccelEvt = 0L; var lastBrakeEvt = 0L
            var lastObdTry = 0L
            while (isActive) {
                delay(1000)
                val now = System.currentTimeMillis()
                val obd = App.obd
                val live = obd.live.value
                val obdFresh = obd.status.value == ObdStatus.CONNECTED && now - live.updatedAt < 2500

                // Keep trying to reach the dongle while driving
                if (obd.status.value != ObdStatus.CONNECTED && obd.status.value != ObdStatus.CONNECTING && now - lastObdTry > 30_000) {
                    lastObdTry = now
                    Store.obdAddress(this@TripService)?.let { obd.connect(it) }
                }
                if (obdFresh && fuelAtStart == null) fuelAtStart = obd.fuelUsedL

                val speed: Double? = when {
                    obdFresh && live.speedKmh != null -> live.speedKmh.toDouble()
                    now - gpsSpeedAt < 3000 -> gpsSpeedKmh
                    else -> null
                }
                var t = _live.value
                if (speed != null && prevSpeed != null) {
                    val accel = (speed - prevSpeed) / 3.6   // m/s² over ~1 s
                    if (accel >= HARSH_ACCEL && now - lastAccelEvt > 3000) { t = t.copy(harshAccel = t.harshAccel + 1); lastAccelEvt = now }
                    if (accel <= -HARSH_BRAKE && now - lastBrakeEvt > 3000) { t = t.copy(harshBrake = t.harshBrake + 1); lastBrakeEvt = now }
                }
                if (speed != null && speed < 2 && (!obdFresh || (live.rpm ?: 0) > 300)) t = t.copy(idleSec = t.idleSec + 1)
                if (obdFresh && (live.rpm ?: 0) > OVER_REV_RPM) t = t.copy(overRevSec = t.overRevSec + 1)
                prevSpeed = speed
                val engineOn = if (obdFresh) live.rpm?.let { it > 0 } else null
                val autoEnd = segmenter.update(now, speed, engineOn, last?.latitude, last?.longitude)
                _live.value = t.copy(stops = segmenter.stopsSoFar.size)
                if (autoEnd) {   // stood still for an hour: the drive is over even if Bluetooth isn't
                    finishTrip()
                    return@launch
                }
            }
        }
    }

    override fun onLocationChanged(loc: Location) {
        if (loc.hasSpeed()) { gpsSpeedKmh = loc.speed * 3.6; gpsSpeedAt = System.currentTimeMillis() }
        val fix = Fix(
            time = loc.time, lat = loc.latitude, lon = loc.longitude,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
            speedKmh = if (loc.hasSpeed()) loc.speed * 3.6 else null,
        )
        val r = filter.offer(fix)
        if (r !is TrackFilter.Result.Accepted) return   // bad fix: inaccurate, duplicate or a jump
        distanceM += r.addedM
        route.add(RoutePoint(fix.time, fix.lat, fix.lon, fix.speedKmh))
        var t = _live.value.copy(km = distanceM / 1000.0)
        fix.speedKmh?.let { t = t.copy(maxKmh = maxOf(t.maxKmh, it)) }
        _live.value = t
        last = loc
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification("%.1f km so far".format(t.km)))
    }

    /** Pothole detection: a sharp jolt well beyond gravity while moving. Works best with the phone in a mount. */
    override fun onSensorChanged(e: SensorEvent) {
        val mag = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
        val jolt = abs(mag - SensorManager.GRAVITY_EARTH)
        val now = System.currentTimeMillis()
        val speed = gpsSpeedKmh ?: 0.0
        val loc = last ?: return
        if (jolt >= POTHOLE_JOLT && speed >= 15 && now - lastPothole > 2000) {
            lastPothole = now
            Store.addPothole(this, Pothole(now, loc.latitude, loc.longitude, (jolt / SensorManager.GRAVITY_EARTH).toDouble(), _live.value.start))
            _live.value = _live.value.copy(potholes = _live.value.potholes + 1)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun finishTrip() {
        val t = _live.value
        stopListening()
        val now = System.currentTimeMillis()
        val outcome = segmenter.finish(now, distanceM)
        if (t.running && outcome.keep && t.km > 0.05) {
            val litres = fuelAtStart?.let { App.obd.fuelUsedL - it }?.takeIf { it > 0.01 }
            Store.addTrip(
                this,
                Trip(
                    id = now, start = t.start, end = outcome.end,
                    km = t.km, maxKmh = t.maxKmh, harshAccel = t.harshAccel, harshBrake = t.harshBrake,
                    idleMin = t.idleSec / 60.0, overRevSec = t.overRevSec, obdLitres = litres, potholes = t.potholes,
                    stops = outcome.stops,
                ),
                route.points(outcome.end),
            )
        }
        last?.let { Store.saveParking(this, Parking(it.latitude, it.longitude, it.accuracy, System.currentTimeMillis())) }
        _live.value = TripLive()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopListening() {
        try { lm?.removeUpdates(this) } catch (_: Exception) { }
        try { sm?.unregisterListener(this) } catch (_: Exception) { }
        scope?.cancel(); scope = null
    }

    override fun onDestroy() {
        stopListening()
        if (_live.value.running) _live.value = TripLive()
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra("tab", 2), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TripService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, App.CH_TRIP)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Seltos trip")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "End trip", stop)
            .build()
    }

    companion object {
        private const val NOTIF_ID = 42
        const val ACTION_STOP = "stop"
        const val HARSH_ACCEL = 3.0      // m/s², about 0.3 g
        const val HARSH_BRAKE = 3.5      // m/s²
        const val OVER_REV_RPM = 4000
        const val POTHOLE_JOLT = 6.0     // m/s² beyond gravity

        private val _live = MutableStateFlow(TripLive())
        val live: StateFlow<TripLive> = _live

        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, TripService::class.java))
        fun stop(c: Context) {
            if (_live.value.running) c.startService(Intent(c, TripService::class.java).setAction(ACTION_STOP))
        }
    }
}
