package app.zone

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.CancellationSignal
import android.os.Handler

/** The real phone. Permissions are granted by device owner policy. */
@SuppressLint("MissingPermission")
open class PhoneEnv(private val context: Context, private val handler: Handler) : Env {
    override fun now() = System.currentTimeMillis()

    /** The current Wi-Fi name, "" when not on Wi-Fi, or null when Android won't say. */
    @Suppress("DEPRECATION")
    fun wifiName(): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val on = cm.allNetworks.any {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (!on) return ""
        val name = context.getSystemService(WifiManager::class.java).connectionInfo?.ssid?.trim('"')
        return name?.takeIf { it.isNotEmpty() && it != WifiManager.UNKNOWN_SSID }
    }

    fun locate(precise: Boolean, wait: Long = 25_000, done: (Location?) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isLocationEnabled || !lm.hasProvider(LocationManager.FUSED_PROVIDER)) return done(null)
        val request = LocationRequest.Builder(0).setDurationMillis(wait).setMaxUpdates(1)
            .setQuality(if (precise) LocationRequest.QUALITY_HIGH_ACCURACY else LocationRequest.QUALITY_BALANCED_POWER_ACCURACY)
            .build()
        var finished = false
        val cancel = CancellationSignal()
        fun finish(l: Location?) {
            if (finished) return
            finished = true
            // A location faked by another app counts as unknown.
            done(l?.takeUnless { it.isMock })
        }
        handler.postDelayed({ if (!finished) { cancel.cancel(); finish(null) } }, wait)
        lm.getCurrentLocation(LocationManager.FUSED_PROVIDER, request, cancel, { handler.post(it) }) { finish(it) }
    }

    override fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit) {
        val name = wifiName()
        val onHome = when {
            home?.ssid == null -> false
            name == null -> null
            else -> name == home.ssid
        }
        if (home == null) return done(Reading(null, null))
        fun reading(l: Location?): Reading {
            if (l == null) return Reading(onHome, null)
            val d = FloatArray(1)
            Location.distanceBetween(home.lat, home.lon, l.latitude, l.longitude, d)
            return Reading(onHome, d[0].toDouble(), l.accuracy.toDouble())
        }
        // Home Wi-Fi is already proof, so don't hold the zone up waiting for a distance to show.
        if (onHome == true) return locate(false, 4_000) { done(reading(it)) }
        if (precise) return locate(true) { done(reading(it)) }
        // Out: a cheap reading is enough when clearly far away. Otherwise take one precise reading.
        locate(false, 8_000) { l ->
            val r = reading(l)
            if (r.metres != null && r.metres - r.accuracy > 1_000) done(r) else locate(true) { done(reading(it)) }
        }
    }

    override fun usage(from: Long, to: Long): Map<FadeApp, Long> {
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to) ?: return emptyMap()
        val total = mutableMapOf<FadeApp, Long>()
        val open = mutableMapOf<String, Pair<FadeApp, Long>>()
        val e = UsageEvents.Event()
        while (events.getNextEvent(e)) {
            val app = FadeApp.of(e.packageName ?: continue) ?: continue
            val key = e.packageName + "/" + e.className
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> open[key] = app to e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                    // Opened before this window: count from the window's start.
                    val began = open.remove(key)?.second
                        ?: if (e.eventType == UsageEvents.Event.ACTIVITY_PAUSED) from else continue
                    total[app] = (total[app] ?: 0) + (e.timeStamp - began)
                }
            }
        }
        for ((app, began) in open.values) total[app] = (total[app] ?: 0) + (to - began)
        return total
    }
}
