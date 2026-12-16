package com.sarish.seltosconnect.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.sarish.seltosconnect.ai.AiFeatures
import com.sarish.seltosconnect.data.FuelEntry
import com.sarish.seltosconnect.data.Parking
import com.sarish.seltosconnect.data.Store
import com.sarish.seltosconnect.location.Gpx
import com.sarish.seltosconnect.location.TripService
import com.sarish.seltosconnect.predict.FuelMath
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("MissingPermission")
private fun distanceTo(ctx: Context, p: Parking): Float? = try {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val here = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
    here?.let { val out = FloatArray(1); Location.distanceBetween(it.latitude, it.longitude, p.lat, p.lon, out); out[0] }
} catch (_: SecurityException) { null }

@Composable
fun CarScreen(modifier: Modifier) {
    val ctx = LocalContext.current
    val changes by Store.changes.collectAsState()
    val trip by TripService.live.collectAsState()
    val parking = remember(changes) { Store.parking(ctx) }
    val trips = remember(changes) { Store.trips(ctx) }
    val carName = remember(changes) { Store.carBtName(ctx) }
    var picking by remember { mutableStateOf(false) }
    val fuel = remember(changes) { Store.fuel(ctx) }
    val fuelStats = remember(changes) { FuelMath.stats(fuel) }
    val potholes = remember(changes) { Store.potholes(ctx) }
    val autoTrips = remember(changes) { Store.autoTrips(ctx) }
    val routed = remember(changes) { trips.take(15).filter { Store.hasRoute(ctx, it.id) }.map { it.id }.toSet() }
    var openRoute by remember { mutableStateOf<Long?>(null) }
    var fuelDialog by remember { mutableStateOf<Pair<FuelEntry, Boolean>?>(null) }
    var coaching by remember { mutableStateOf<Long?>(null) }
    var coachError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val bgLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val dist = remember(parking) { parking?.let { distanceTo(ctx, it) } }
    val tfmt = remember { SimpleDateFormat("EEE d MMM · h:mm a", Locale.getDefault()) }
    val dfmt = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }
    val hfmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Reveal(0) { ScreenTitle("My Seltos", "Location") }

        // ---- Parking ----
        Reveal(1) {
            LuxCard(padding = 0.dp) {
                MiniMap(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)))
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(parking?.let { "Parked ${DateUtils.getRelativeTimeSpanString(it.time)}" } ?: "No spot saved yet", color = Ink, fontSize = 14.sp)
                        Text(
                            parking?.let { p ->
                                (dist?.let { d -> if (d < 1000) "%.0f m away · ".format(d) else "%.1f km away · ".format(d / 1000) } ?: "") +
                                    "±${p.accuracyM.toInt()} m"
                            } ?: "Saved automatically when you leave the car",
                            color = Ink2, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    if (parking != null) Pill("Guide me", icon = Icons.Outlined.NearMe) { walkTo(ctx, parking) }
                    else Pill("Save here", primary = false, icon = Icons.Outlined.PushPin) { saveHere(ctx) }
                }
            }
        }

        // ---- Fuel ----
        Reveal(2) {
            Column {
                SectionHeader("Fuel")
                LuxCard(padding = 0.dp) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Column(Modifier.weight(1f)) { Eyebrow("Average"); Spacer(Modifier.height(6.dp)); Metric(fuelStats.avgKmpl?.let { "%.1f".format(it) } ?: "--", "km/l", 20.sp) }
                        Column(Modifier.weight(1f)) { Eyebrow("Last tank"); Spacer(Modifier.height(6.dp)); Metric(fuelStats.lastKmpl?.let { "%.1f".format(it) } ?: "--", "km/l", 20.sp) }
                        Column(Modifier.weight(1f)) { Eyebrow("Cost"); Spacer(Modifier.height(6.dp)); Metric(fuelStats.costPerKm?.let { "₹%.1f".format(it) } ?: "--", "/km", 20.sp) }
                    }
                    fuel.take(3).forEach { f ->
                        Hairline()
                        Row(
                            Modifier.fillMaxWidth().pressable("Edit fill-up") { fuelDialog = f to false }.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dfmt.format(Date(f.time)), color = Ink2, fontSize = 12.sp, modifier = Modifier.width(56.dp))
                            Text("%.1f L · ₹%,.0f".format(f.litres, f.amountInr) + (f.odometer?.let { " · %,d km".format(it) } ?: ""),
                                color = Ink, fontSize = 13.sp, style = TextStyle(fontFeatureSettings = TABULAR), modifier = Modifier.weight(1f))
                            if (f.fullTank) Eyebrow("Full", color = Ice)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        // ---- Trip ----
        Reveal(3) {
            Column {
                if (trip.running) {
                    LuxCard(accent = Ice.copy(alpha = 0.5f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PulseDot(Bad, true); Spacer(Modifier.width(8.dp)); Eyebrow("Recording journey", color = Ice)
                        }
                        Metric("%.2f".format(trip.km), "km", 34.sp)
                        Text("Started ${DateUtils.getRelativeTimeSpanString(trip.start)} · top %.0f km/h · ${trip.harshAccel + trip.harshBrake} harsh events".format(trip.maxKmh) +
                            if (trip.stops > 0) " · ${trip.stops} ${if (trip.stops == 1) "stop" else "stops"}" else "",
                            color = Ink2, fontSize = 12.sp)
                        Pill("End trip", Modifier.fillMaxWidth().padding(top = 14.dp), icon = Icons.Outlined.Stop) { TripService.stop(ctx) }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                        Pill("Start trip", Modifier.weight(1f), icon = Icons.Outlined.PlayArrow) {
                            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                                TripService.start(ctx)
                            } else Toast.makeText(ctx, "Allow location permission first", Toast.LENGTH_SHORT).show()
                        }
                        Pill("Add fuel", Modifier.weight(1f), primary = false, icon = Icons.Outlined.LocalGasStation) { fuelDialog = newFuelEntry() to true }
                    }
                }
            }
        }

        // ---- Journeys ----
        Reveal(4) {
            Column {
                if (trips.isNotEmpty()) SectionHeader("Journeys · %.0f km logged".format(trips.sumOf { it.km }))
                trips.take(15).forEach { t ->
                    LuxCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Eyebrow(tfmt.format(Date(t.start)))
                                Metric("%.1f".format(t.km), "km · ${(t.end - t.start) / 60000} min", 28.sp)
                            }
                            RoundIconButton(Icons.Outlined.Delete, "Delete trip", tint = Ink3) { Store.deleteTrip(ctx, t.id) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 6.dp)) {
                            t.obdLitres?.let { Text("%.1f km/l".format(t.km / it), color = IceLight, fontSize = 12.sp) }
                            Text("${t.harshAccel + t.harshBrake} harsh", color = Ink2, fontSize = 12.sp)
                            Text("%.0f min idle".format(t.idleMin), color = Ink2, fontSize = 12.sp)
                            if (t.potholes > 0) Text("${t.potholes} jolts", color = Ink2, fontSize = 12.sp)
                            if (t.stops.isNotEmpty()) Text("${t.stops.size} ${if (t.stops.size == 1) "stop" else "stops"}", color = Ink2, fontSize = 12.sp)
                        }
                        if (t.id in routed || t.stops.isNotEmpty()) {
                            TextAction(if (openRoute == t.id) "Hide route" else if (t.id in routed) "Route and stops" else "Stops",
                                Modifier.padding(top = 4.dp)) { openRoute = if (openRoute == t.id) null else t.id }
                        }
                        AnimatedVisibility(openRoute == t.id, enter = expandVertically(Motion.glide()) + fadeIn(), exit = shrinkVertically(Motion.glide()) + fadeOut()) {
                            Column {
                                val points = remember(t.id, changes) { Store.route(ctx, t.id) }
                                if (points.size >= 2) {
                                    RouteSketch(points, t.stops, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)))
                                }
                                t.stops.forEach { st ->
                                    Text("Stopped %.0f min · ${hfmt.format(Date(st.start))}${if (st.engineOff) " · engine off" else ""}".format(st.minutes),
                                        color = Ice, fontSize = 12.sp,
                                        modifier = Modifier.padding(vertical = 4.dp).pressable("Open in maps") {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${st.lat},${st.lon}?q=${st.lat},${st.lon}(Stop)")))
                                        })
                                }
                                if (points.size >= 2) {
                                    Pill("Export GPX", Modifier.padding(vertical = 8.dp), primary = false, icon = Icons.Outlined.IosShare) { shareGpx(ctx, t, points) }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Hairline()
                        if (t.coach != null) {
                            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Outlined.AutoAwesome, null, tint = Ice, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(t.coach, color = IceLight, fontSize = 12.sp, lineHeight = 18.sp)
                            }
                        } else if (coaching == t.id) {
                            ThinkingDots("Coaching…")
                        } else {
                            TextAction("AI coach this journey", Modifier.padding(top = 4.dp), enabled = coaching == null, onClick = {
                                coaching = t.id; coachError = null
                                scope.launch {
                                    try {
                                        val tip = AiFeatures.coachTrip(ctx, t, trips.filter { it.id != t.id })
                                        Store.updateTrip(ctx, t.copy(coach = tip))
                                    } catch (e: Exception) { coachError = e.message }
                                    coaching = null
                                }
                            })
                        }
                    }
                }
                coachError?.let { ErrorLine(it) }
            }
        }

        // ---- Potholes ----
        if (potholes.isNotEmpty()) {
            LuxCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Road jolts · experimental")
                        Text("${potholes.size} potholes logged", color = Ink, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    TextAction("Clear", color = Ink2) { Store.clearPotholes(ctx) }
                }
                potholes.take(3).forEach { ph ->
                    Text("%.1f g · ${DateUtils.getRelativeTimeSpanString(ph.time)}".format(ph.peakG), color = Ice, fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 4.dp).pressable("Open in maps") {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${ph.lat},${ph.lon}?q=${ph.lat},${ph.lon}(Pothole)")))
                        })
                }
                Pill("Export map", Modifier.padding(top = 8.dp), primary = false) { sharePotholes(ctx, potholes) }
            }
        }

        // ---- Automation ----
        SectionHeader("Automation")
        LuxCard {
            Text(
                if (carName != null) "Linked to \"$carName\". When your phone leaves it, the parking spot is saved."
                else "Choose your Seltos audio Bluetooth so the app knows when you park and drive.",
                color = Ink, fontSize = 13.sp, lineHeight = 19.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
                Pill(if (carName == null) "Choose car" else "Change", primary = false, icon = Icons.Outlined.Bluetooth) { picking = true }
                if (Build.VERSION.SDK_INT >= 29 && !hasBgLocation(ctx)) {
                    Pill("Allow always", primary = false) { bgLocation.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Text("Record trips automatically", color = Ink2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Switch(autoTrips, { Store.setAutoTrips(ctx, it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Bg, checkedTrackColor = Ice, uncheckedTrackColor = Divider, uncheckedBorderColor = Outline))
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    fuelDialog?.let { (f, isNew) -> FuelDialog(f, isNew) { fuelDialog = null } }

    if (picking) {
        DevicePicker(
            title = "Your Seltos Bluetooth",
            hint = "The car's audio system as it appears in your phone's paired devices.",
            devices = remember { pairedDevices(ctx) },
            onPick = { Store.setCarBt(ctx, it.address, it.name); picking = false },
            onDismiss = { picking = false },
        )
    }
}

private fun hasBgLocation(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun walkTo(ctx: Context, p: Parking) {
    val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${p.lat},${p.lon}&mode=w"))
    try {
        ctx.startActivity(nav)
    } catch (_: Exception) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(My Seltos)")))
    }
}

@SuppressLint("MissingPermission")
private fun saveHere(ctx: Context) {
    val lm = ctx.getSystemService(LocationManager::class.java)
    try {
        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(LocationManager.GPS_PROVIDER, null, ContextCompat.getMainExecutor(ctx)) { loc ->
                val l = loc ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                if (l != null) {
                    Store.saveParking(ctx, Parking(l.latitude, l.longitude, l.accuracy, System.currentTimeMillis()))
                    Toast.makeText(ctx, "Parking spot saved", Toast.LENGTH_SHORT).show()
                } else Toast.makeText(ctx, "Couldn't get a GPS fix. Try again outdoors.", Toast.LENGTH_SHORT).show()
            }
            Toast.makeText(ctx, "Getting your location…", Toast.LENGTH_SHORT).show()
        } else {
            val l = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (l != null) {
                Store.saveParking(ctx, Parking(l.latitude, l.longitude, l.accuracy, System.currentTimeMillis()))
                Toast.makeText(ctx, "Parking spot saved", Toast.LENGTH_SHORT).show()
            }
        }
    } catch (_: SecurityException) {
        Toast.makeText(ctx, "Allow location permission first", Toast.LENGTH_SHORT).show()
    }
}

/** Share all logged potholes as GeoJSON, e.g. to geojson.io, Google My Maps or the municipal corporation. */
private fun sharePotholes(ctx: Context, list: List<com.sarish.seltosconnect.data.Pothole>) {
    val features = org.json.JSONArray()
    list.forEach { p ->
        features.put(org.json.JSONObject()
            .put("type", "Feature")
            .put("geometry", org.json.JSONObject().put("type", "Point").put("coordinates", org.json.JSONArray().put(p.lon).put(p.lat)))
            .put("properties", org.json.JSONObject().put("peak_g", "%.2f".format(p.peakG)).put("time", p.time)))
    }
    val geo = org.json.JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    val send = Intent(Intent.ACTION_SEND).setType("application/geo+json").putExtra(Intent.EXTRA_TEXT, geo)
        .putExtra(Intent.EXTRA_SUBJECT, "Potholes logged by Seltos Connect")
    ctx.startActivity(Intent.createChooser(send, "Export potholes"))
}

/** Share one journey as a GPX file, which Google Earth, OsmAnd and most map apps open. */
private fun shareGpx(ctx: Context, t: com.sarish.seltosconnect.data.Trip, points: List<com.sarish.seltosconnect.location.RoutePoint>) {
    val name = "Seltos journey " + SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(t.start))
    val dir = java.io.File(ctx.cacheDir, "exports").apply { mkdirs() }
    val file = java.io.File(dir, "seltos-trip-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(t.start))}.gpx")
    file.writeText(Gpx.write(name, points, t.stops))
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/gpx+xml")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, "Export journey"))
}
