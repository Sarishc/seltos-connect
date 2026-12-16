package com.sarish.seltosconnect.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.predict.AnomalyDetector
import com.sarish.seltosconnect.predict.CrankCapture
import com.sarish.seltosconnect.predict.FuelMath
import com.sarish.seltosconnect.predict.IvtHealth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

data class LiveData(
    val rpm: Int? = null,
    val speedKmh: Int? = null,
    val coolantC: Int? = null,
    val batteryV: Double? = null,
    val loadPct: Int? = null,
    val throttlePct: Int? = null,
    val intakeC: Int? = null,
    val fuelPct: Int? = null,
    val litresPerHour: Double? = null,
    val kmpl: Double? = null,
    val fuelEstimated: Boolean = false,   // true when calculated from MAP (no MAF sensor)
    val rpmPerKmh: Double? = null,        // IVT ratio proxy
    val stftPct: Double? = null,
    val ltftPct: Double? = null,
    val ivtTempC: Double? = null,
    val engineOn: Boolean = false,
    val updatedAt: Long = 0L,
)

data class DtcReport(
    val milOn: Boolean,
    val storedCount: Int,
    val stored: List<String>,
    val pending: List<String>,
)

enum class ObdStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

/**
 * Talks to an ELM327-compatible Bluetooth Classic (SPP) OBD-II dongle.
 * Pair the dongle in Android Bluetooth settings first (PIN is usually 1234 or 0000).
 */
class ObdManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val io = Mutex()

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private var pollJob: Job? = null
    private var isCan = true
    private var supported: Set<Int> = emptySet()

    private val _status = MutableStateFlow(ObdStatus.DISCONNECTED)
    val status: StateFlow<ObdStatus> = _status
    private val _message = MutableStateFlow("Not connected")
    val message: StateFlow<String> = _message
    private val _live = MutableStateFlow(LiveData())
    val live: StateFlow<LiveData> = _live

    /** Running totals since the app started; trips take the difference. */
    @Volatile var fuelUsedL = 0.0
        private set
    @Volatile var obdKm = 0.0
        private set

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        if (_status.value == ObdStatus.CONNECTING || _status.value == ObdStatus.CONNECTED) return
        _status.value = ObdStatus.CONNECTING
        _message.value = "Connecting to dongle…"
        scope.launch {
            try {
                if (address == FakeElm327.ADDRESS && isDebuggable()) {
                    // a recorded drive to replay, if a test put one in the app's files folder
                    val replay = Store.str(context, "obd_replay").takeIf { it.isNotBlank() }?.let { name ->
                        runCatching { FakeElm327.Replay.parse(java.io.File(context.getExternalFilesDir(null), name).readText()) }.getOrNull()
                    }
                    val sim = FakeElm327(replay = replay, replaySpeed = Store.str(context, "obd_replay_speed", "1").toDoubleOrNull() ?: 1.0)
                    input = sim.input; output = sim.output
                    _message.value = "Initialising simulated adapter…"
                    init()
                    _status.value = ObdStatus.CONNECTED
                    _message.value = if (replay != null) "Connected (simulator, replaying a recorded drive)" else "Connected (simulator)"
                    startPolling()
                    return@launch
                }
                val adapter = context.getSystemService(BluetoothManager::class.java).adapter
                    ?: throw IOException("This phone has no Bluetooth")
                val device = adapter.getRemoteDevice(address)
                try { adapter.cancelDiscovery() } catch (_: SecurityException) { }

                val s = try {
                    device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
                } catch (e: IOException) {
                    // Some cheap clones only accept insecure sockets
                    device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
                }
                socket = s; input = s.inputStream; output = s.outputStream

                _message.value = "Initialising adapter…"
                init()
                _status.value = ObdStatus.CONNECTED
                _message.value = "Connected"
                startPolling()
            } catch (e: Exception) {
                closeQuietly()
                _status.value = ObdStatus.ERROR
                _message.value = e.message ?: "Couldn't connect"
            }
        }
    }

    fun disconnect() {
        pollJob?.cancel()
        closeQuietly()
        _status.value = ObdStatus.DISCONNECTED
        _message.value = "Not connected"
        _live.value = LiveData()
    }

    private suspend fun init() {
        send("ATZ", 5000)          // reset
        delay(500)
        send("ATE0")               // echo off
        send("ATL0")               // linefeeds off
        send("ATS0")               // spaces off
        send("ATH0")               // headers off
        send("ATAT1")              // adaptive timing
        send("ATSP0")              // auto-detect protocol (Seltos uses ISO 15765-4 CAN)

        val r = send("0100", 12000)
        if (r.contains("UNABLE") || r.contains("NODATA") || r.contains("NO DATA") || r.contains("ERROR")) {
            throw IOException("Car not responding. Turn the ignition ON (engine on or ACC) and try again.")
        }
        val proto = send("ATDPN")
        isCan = proto.trim().trimStart('A').firstOrNull()?.let { it in '6'..'9' || it in 'A'..'C' } ?: true

        val s = ObdParser.supportedPids(r, 0x00).toMutableSet()
        if (0x20 in s) s += ObdParser.supportedPids(send("0120"), 0x20)
        if (0x40 in s) s += ObdParser.supportedPids(send("0140"), 0x40)
        supported = s
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            var cycle = 0
            var failures = 0
            var lastT = System.currentTimeMillis()
            while (isActive) {
                try {
                    val now = System.currentTimeMillis()
                    val dt = ((now - lastT) / 1000.0).coerceIn(0.0, 2.0)
                    lastT = now
                    var d = _live.value
                    val rpm = pid("0C") { (it[0] * 256 + it[1]) / 4 }
                    CrankCapture.rpm(context, now, rpm)
                    val engineOn = (rpm ?: 0) >= 300

                    if (!engineOn) {
                        // Engine off / cranking: sample battery fast so the crank dip is caught
                        val v = ObdParser.voltage(send("ATRV"))
                        if (v != null) CrankCapture.voltage(now, v)
                        _live.value = d.copy(rpm = rpm ?: 0, speedKmh = 0, batteryV = v ?: d.batteryV,
                            engineOn = false, litresPerHour = null, kmpl = null, updatedAt = now)
                        delay(120)
                        continue
                    }

                    val speed = pid("0D") { it[0] }
                    val throttle = pid("11") { it[0] * 100 / 255 }
                    d = d.copy(rpm = rpm, speedKmh = speed ?: d.speedKmh, throttlePct = throttle ?: d.throttlePct, engineOn = true)

                    // Fuel flow: MAF if the engine has one, else speed-density from MAP
                    val maf = pid("10") { (it[0] * 256 + it[1]) / 100.0 }
                    val airGps = maf ?: pid("0B") { it[0].toDouble() }?.let { map ->
                        FuelMath.mafFromMap(map, rpm!!.toDouble(), (d.intakeC ?: 30).toDouble())
                    }
                    if (airGps != null) {
                        val lph = FuelMath.litresPerHourFromMaf(airGps)
                        fuelUsedL += lph * dt / 3600.0
                        val sp = d.speedKmh ?: 0
                        d = d.copy(litresPerHour = lph, kmpl = if (sp >= 5 && lph > 0.05) sp / lph else null, fuelEstimated = maf == null)
                    }
                    d.speedKmh?.let { obdKm += it * dt / 3600.0 }
                    d = d.copy(rpmPerKmh = d.speedKmh?.takeIf { it >= 10 }?.let { rpm!!.toDouble() / it })

                    if (cycle % 3 == 0) {
                        d = d.copy(loadPct = pid("04") { it[0] * 100 / 255 } ?: d.loadPct)
                    }
                    if (cycle % 10 == 0) {
                        d = d.copy(
                            coolantC = pid("05") { it[0] - 40 } ?: d.coolantC,
                            intakeC = pid("0F") { it[0] - 40 } ?: d.intakeC,
                            fuelPct = pid("2F") { it[0] * 100 / 255 } ?: d.fuelPct,
                            stftPct = pid("06") { (it[0] - 128) * 100.0 / 128 } ?: d.stftPct,
                            ltftPct = pid("07") { (it[0] - 128) * 100.0 / 128 } ?: d.ltftPct,
                            batteryV = ObdParser.voltage(send("ATRV")) ?: d.batteryV,
                        )
                        readIvtTemp()?.let { t -> d = d.copy(ivtTempC = t); IvtHealth.observeTemp(context, t) }
                        learn(d)
                    }
                    IvtHealth.observe(context, now, rpm, d.speedKmh, d.throttlePct)
                    _live.value = d.copy(updatedAt = now)
                    failures = 0
                    cycle++
                } catch (e: IOException) {
                    if (++failures >= 3) {
                        closeQuietly()
                        _status.value = ObdStatus.ERROR
                        _message.value = "Lost connection to dongle"
                        return@launch
                    }
                }
                delay(150)
            }
        }
    }

    /** Feed the on-device anomaly models, each in a fixed operating condition. */
    private fun learn(d: LiveData) {
        val warm = (d.coolantC ?: 0) >= 80
        val speed = d.speedKmh ?: 0
        d.coolantC?.let { if (warm && speed >= 40) AnomalyDetector.observe(context, "coolant_cruise", "coolant temp while cruising (°C)", it.toDouble(), 1.5) }
        d.rpm?.let { if (warm && speed == 0) AnomalyDetector.observe(context, "idle_rpm", "idle RPM (warm)", it.toDouble(), 25.0) }
        d.batteryV?.let { AnomalyDetector.observe(context, "charging_v", "charging voltage (V)", it, 0.15) }
        if (warm && speed >= 30) {
            d.stftPct?.let { AnomalyDetector.observe(context, "stft", "short-term fuel trim (%)", it, 2.0) }
            d.ltftPct?.let { AnomalyDetector.observe(context, "ltft", "long-term fuel trim (%)", it, 1.5) }
        }
    }

    /**
     * Optional gearbox fluid temperature. Kia doesn't publish this request, so it is
     * configured in AI → Settings from community-documented values and stays off until set.
     */
    private suspend fun readIvtTemp(): Double? {
        val header = Store.str(context, "ivt_pid_header").trim()
        val cmd = Store.str(context, "ivt_pid_cmd").trim()
        if (header.isEmpty() || cmd.isEmpty()) return null
        val idx = Store.str(context, "ivt_pid_byte").toIntOrNull() ?: return null
        val scale = Store.str(context, "ivt_pid_scale", "1").toDoubleOrNull() ?: 1.0
        val offset = Store.str(context, "ivt_pid_offset", "-40").toDoubleOrNull() ?: -40.0
        return try {
            send("ATSH$header")
            ObdParser.customValue(send(cmd, 3000), cmd, idx, scale, offset)
        } finally {
            send("ATSH7DF")
        }
    }

    /** Query a mode-01 PID if the car supports it, and convert the data bytes. */
    private suspend fun <T> pid(pid: String, conv: (IntArray) -> T): T? {
        val n = pid.toInt(16)
        if (supported.isNotEmpty() && n !in supported) return null
        val bytes = ObdParser.dataBytes(send("01$pid"), "01", pid) ?: return null
        return try { conv(bytes) } catch (_: IndexOutOfBoundsException) { null }
    }

    suspend fun readDtcs(): DtcReport = withContext(Dispatchers.IO) {
        check(_status.value == ObdStatus.CONNECTED) { "Connect the OBD dongle first" }
        val status = ObdParser.dataBytes(send("0101"), "01", "01")
        val a = status?.getOrNull(0) ?: 0
        val stored = ObdParser.dtcs(send("03", 6000), isCan, "43")
        val pending = ObdParser.dtcs(send("07", 6000), isCan, "47")
        DtcReport(milOn = a and 0x80 != 0, storedCount = a and 0x7F, stored = stored, pending = pending)
            .also { lastReport = it }
    }

    /** Most recent fault scan, shared with the AI mechanic. */
    @Volatile var lastReport: DtcReport? = null

    /** Mode 04: clears codes and turns off the check-engine light. Also resets readiness monitors. */
    suspend fun clearDtcs(): Boolean = withContext(Dispatchers.IO) {
        check(_status.value == ObdStatus.CONNECTED) { "Connect the OBD dongle first" }
        send("04", 6000).uppercase().contains("44")
    }

    private suspend fun send(cmd: String, timeoutMs: Long = 2500): String = io.withLock {
        withContext(Dispatchers.IO) {
            val out = output ?: throw IOException("Not connected")
            val inp = input ?: throw IOException("Not connected")
            while (inp.available() > 0) inp.read()
            out.write("$cmd\r".toByteArray())
            out.flush()

            val sb = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs
            var gotPrompt = false
            while (System.currentTimeMillis() < deadline) {
                if (inp.available() > 0) {
                    val b = inp.read()
                    if (b < 0) throw IOException("Dongle closed the connection")
                    val ch = b.toChar()
                    if (ch == '>') { gotPrompt = true; break }
                    sb.append(ch)
                } else {
                    Thread.sleep(8)
                }
            }
            if (!gotPrompt && sb.isEmpty()) throw IOException("No reply to $cmd")
            sb.toString().replace("SEARCHING...", "").trim()
        }
    }

    private fun isDebuggable() =
        (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun closeQuietly() {
        try { input?.close() } catch (_: Exception) { }
        try { output?.close() } catch (_: Exception) { }
        try { socket?.close() } catch (_: Exception) { }
        socket = null; input = null; output = null
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
