package com.sarish.seltosconnect.location

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.MainActivity
import com.sarish.seltosconnect.data.Parking
import com.sarish.seltosconnect.data.Store
import java.util.concurrent.Executors

/**
 * When your phone drops off the Seltos infotainment Bluetooth, you've just parked:
 * save the spot (and end any running trip).
 */
class CarBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val car = Store.carBtAddress(context) ?: return
        if (device?.address != car) return

        if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED && Store.autoTrips(context)) {
            // Phone joined the car's Bluetooth: start recording (allowed from the background
            // because this is a Bluetooth broadcast and location is allowed "All the time")
            try { TripService.start(context) } catch (_: Exception) { }
        }
        if (intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
            TripService.stop(context)
            val pending = goAsync()
            saveSpot(context) { pending.finish() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun saveSpot(context: Context, done: () -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        fun store(loc: Location?) {
            if (loc != null) {
                Store.saveParking(context, Parking(loc.latitude, loc.longitude, loc.accuracy, System.currentTimeMillis()))
                notify(context, "Parking spot saved", "Tap to see where you left your Seltos")
            } else {
                notify(context, "Couldn't save parking spot", "Allow location 'All the time' for Seltos Connect")
            }
            done()
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(LocationManager.GPS_PROVIDER, null, Executors.newSingleThreadExecutor()) { loc ->
                    store(loc ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER))
                }
            } else {
                store(
                    lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                        ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                )
            }
        } catch (e: SecurityException) {
            store(null)
        }
    }

    private fun notify(context: Context, title: String, text: String) {
        val open = PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java).putExtra("tab", 2), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, App.CH_PARKING)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java).notify(7, n)
        } catch (_: SecurityException) { }
    }
}
