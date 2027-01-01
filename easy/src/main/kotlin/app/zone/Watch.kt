package app.zone

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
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
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

/**
 * Sees which app is on screen and covers it if it's blocked. Looks once a second, only while something could be
 * blocked and the screen is on. It has its own thread, so it keeps watching while Zone waits for a location.
 */
object Watch {
    private val handler by lazy { Handler(HandlerThread("watch").apply { start() }.looper) }
    private val TICK = Any()
    private var on = false
    private var last = 0L
    private var top: String? = null // "package/screen"

    fun set(c: Context, want: Boolean) = handler.post {
        if (want == on) return@post
        on = want; top = null
        last = System.currentTimeMillis() - HOUR // the app may already be open when I get home
        handler.removeCallbacksAndMessages(TICK)
        if (on) tick(c)
    }
    /** The screen came on. */
    fun wake(c: Context) = handler.post { if (on) { handler.removeCallbacksAndMessages(TICK); tick(c) } }

    private fun tick(c: Context) {
        if (!on || !c.getSystemService(PowerManager::class.java).isInteractive) return
        try { look(c) } catch (e: Exception) { Log.w(TAG, "Couldn't see which app is open", e) }
        handler.postAtTime({ tick(c) }, TICK, SystemClock.uptimeMillis() + 1_000)
    }

    private fun look(c: Context) {
        val now = System.currentTimeMillis()
        // A slow phone can log an app opening many seconds late, so look back a minute. Going over the same events twice ends in the same place.
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(last - MINUTE, now + 1_000)
        val e = UsageEvents.Event()
        while (events != null && events.getNextEvent(e)) {
            val key = (e.packageName ?: continue) + "/" + e.className
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) top = key
            else if (e.eventType == UsageEvents.Event.ACTIVITY_PAUSED && top == key) top = null
        }
        last = now
        val pkg = top?.substringBefore('/') ?: return
        if (pkg == c.packageName || !Zone.blocks(pkg)) return
        Log.i(TAG, "Covering $pkg")
        c.startActivity(Intent(c, BlockActivity::class.java).putExtra("pkg", pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Keeps Zone running and listens for unlocks and Wi-Fi changes. */
class ZoneService : Service() {
    private val events = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_ON) Watch.wake(c.applicationContext) else Zone.check() }
    }
    private val wifi = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { Zone.check() }
        override fun onLost(n: Network) { Zone.check() }
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("zone", "ZOI is running", NotificationManager.IMPORTANCE_MIN))
        show()
        val f = IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_ON) }
        ContextCompat.registerReceiver(this, events, f, ContextCompat.RECEIVER_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi)
        // A slow safety net for missed events and due rule changes.
        getSystemService(AlarmManager::class.java).setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 15 * MINUTE, 15 * MINUTE,
            PendingIntent.getBroadcast(this, 2, Intent(this, SignalReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
        Fences.set(this, Zone.state.rules.home)
        Zone.check()
    }

    private fun show() {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "zone").setSmallIcon(R.drawable.icon).setContentTitle("ZOI is running").setContentIntent(open).build()
        val special = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            if (Build.VERSION.SDK_INT < 29) startForeground(1, n)
            else startForeground(1, n, special or if (Can.location(this)) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0)
        } catch (e: SecurityException) { // Location isn't allowed from here right now. Covering apps still works.
            Log.w(TAG, "Running without location", e)
            if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, special) else stopSelf()
        }
    }
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int { show(); return START_STICKY }
    override fun onDestroy() {
        unregisterReceiver(events); getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(wifi); super.onDestroy()
    }
    override fun onBind(i: Intent?) = null

    companion object {
        fun start(c: Context) {
            if (!Zone.state.rules.locked) return
            try { c.startForegroundService(Intent(c, ZoneService::class.java)) }
            catch (e: IllegalStateException) { Log.w(TAG, "Service start refused; the next event will retry", e) }
        }
    }
}

/** Starting the process already starts the service. */
class WakeReceiver : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { ZoneService.start(c); Zone.check() } }

/** Edge-of-home crossings and alarms. */
class SignalReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { ZoneService.start(c); val p = goAsync(); Zone.check { p.finish() } }
}

object Fences {
    private fun signal(c: Context, id: Int) = PendingIntent.getBroadcast(c, id, Intent(c, SignalReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)

    @SuppressLint("MissingPermission")
    fun set(c: Context, home: Home?) {
        if (home == null || !Can.alwaysLocation(c)) return
        fun fence(id: String, type: Int) = Geofence.Builder().setRequestId(id).setCircularRegion(home.lat, home.lon, ZoneLogic.EXIT_M.toFloat())
            .setTransitionTypes(type).setExpirationDuration(Geofence.NEVER_EXPIRE).build()
        val request = GeofencingRequest.Builder().setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT)
            .addGeofence(fence("near", Geofence.GEOFENCE_TRANSITION_ENTER)).addGeofence(fence("far", Geofence.GEOFENCE_TRANSITION_EXIT)).build()
        LocationServices.getGeofencingClient(c).addGeofences(request, signal(c, 3))
            .addOnSuccessListener { builtIn(c, null) }
            .addOnFailureListener { Log.w(TAG, "Google geofence refused (${it.message}); using Android's own"); builtIn(c, home) }
    }

    /** Android's own alerts, for phones without Google's. They look less often. */
    @SuppressLint("MissingPermission")
    private fun builtIn(c: Context, home: Home?) {
        val lm = c.getSystemService(LocationManager::class.java)
        for ((id, m) in listOf(4 to ZoneLogic.ENTER_M, 5 to ZoneLogic.EXIT_M)) try {
            lm.removeProximityAlert(signal(c, id))
            if (home != null) lm.addProximityAlert(home.lat, home.lon, m.toFloat(), -1, signal(c, id))
        } catch (e: SecurityException) { Log.w(TAG, "No alert at $m m", e) }
    }
}
