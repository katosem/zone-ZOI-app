package app.zone

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DeviceAdminService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

class ZoneAdmin : DeviceAdminReceiver() {
    /** Control was taken away over USB. Android brings the apps back; the check puts the wallpaper back and stops. */
    override fun onDisabled(c: Context, i: Intent) { Zone.handler.postDelayed({ Zone.check() }, 2_000) }
}

/** Android keeps this bound for a device owner and brings Zone back if it dies. */
class KeepAlive : DeviceAdminService()

/** Listens for unlocks, Wi-Fi changes and installs. Its notification stays off because Zone never asks for permission to show one. */
class ZoneService : Service() {
    private val events = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_ON) PlayGuard.wake(c.applicationContext) else Zone.check()
        }
    }
    private val wifi = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { Zone.check() }
        override fun onLost(n: Network) { Zone.check() }
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("zone", "ZOI", NotificationManager.IMPORTANCE_MIN))
        show()
        registerReceiver(events, IntentFilter(Intent.ACTION_USER_PRESENT), RECEIVER_EXPORTED)
        registerReceiver(events, IntentFilter(Intent.ACTION_SCREEN_ON), RECEIVER_EXPORTED)
        registerReceiver(events, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") }, RECEIVER_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi)
        // A slow safety net for missed events and due rule changes.
        getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 15 * MINUTE, 15 * MINUTE,
            PendingIntent.getBroadcast(this, 2, Intent(this, SignalReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
        Fences.set(this, Zone.state.rules.home)
        Zone.check()
    }
    private fun show() {
        // The location type lets checks read the position while Zone isn't on screen.
        val located = checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) == 0
        try { startForeground(1, Notification.Builder(this, "zone").setSmallIcon(R.drawable.icon).build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED or if (located) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        } catch (e: SecurityException) { // Only a device owner may run this, so control has been taken away.
            Log.w(Enforcer.TAG, "No longer in control, so stopping", e)
            stopSelf()
        }
    }
    /** Runs again when setup finishes, by which time location is allowed. */
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int { show(); return START_STICKY }
    override fun onDestroy() {
        unregisterReceiver(events)
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(wifi)
        super.onDestroy()
    }
    override fun onBind(i: Intent?) = null

    companion object {
        fun start(c: Context) {
            if (!Zone.enforcer.isOwner) return
            try { c.startForegroundService(Intent(c, ZoneService::class.java)) }
            catch (e: IllegalStateException) { Log.w(Enforcer.TAG, "Service start refused; the next event will retry", e) }
        }
    }
}

/** Starting the process already starts the service. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Zone.check() }
}

/** Geofence crossings, alarms and finished removals. */
class SignalReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == REMOVED) return
        ZoneService.start(c)
        val p = goAsync()
        Zone.check { p.finish() }
    }
    companion object { const val REMOVED = "app.zone.REMOVED" }
}

class RecoverReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val p = goAsync()
        Zone.recover { p.resultData = "Everything restored. ZOI no longer controls this phone."; p.finish() }
    }
}

object Fences {
    @SuppressLint("MissingPermission")
    fun set(c: Context, home: Home?) {
        if (home == null || c.checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) != 0) return
        fun fence(id: String, m: Double, type: Int) = Geofence.Builder().setRequestId(id)
            .setCircularRegion(home.lat, home.lon, m.toFloat()).setTransitionTypes(type)
            .setExpirationDuration(Geofence.NEVER_EXPIRE).build()
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT)
            // Wider than the 100 m that counts as home, so Zone is already looking when I get there.
            .addGeofence(fence("near", ZoneLogic.EXIT_M, Geofence.GEOFENCE_TRANSITION_ENTER))
            .addGeofence(fence("far", ZoneLogic.EXIT_M, Geofence.GEOFENCE_TRANSITION_EXIT)).build()
        val i = PendingIntent.getBroadcast(c, 3, Intent(c, SignalReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        LocationServices.getGeofencingClient(c).addGeofences(request, i)
            .addOnSuccessListener { builtIn(c, null) }
            .addOnFailureListener {
                // Happens when Google's Location Accuracy setting is off. Android's own alerts look only every
                // 30 minutes, so arriving is then mostly caught by unlocking, Wi-Fi or the 15-minute check.
                Log.w(Enforcer.TAG, "Google geofence refused (${it.message}); using Android's proximity alerts")
                builtIn(c, home)
            }
    }

    @SuppressLint("MissingPermission")
    private fun builtIn(c: Context, home: Home?) {
        val lm = c.getSystemService(LocationManager::class.java)
        for ((id, m) in listOf(4 to ZoneLogic.ENTER_M, 5 to ZoneLogic.EXIT_M)) {
            val i = PendingIntent.getBroadcast(c, id, Intent(c, SignalReceiver::class.java), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            lm.removeProximityAlert(i)
            if (home != null) lm.addProximityAlert(home.lat, home.lon, m.toFloat(), -1, i)
        }
    }
}
