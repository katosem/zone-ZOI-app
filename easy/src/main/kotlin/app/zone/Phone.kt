package app.zone

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Process
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.core.location.LocationCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat

/** Which permissions are on. */
object Can {
    private fun has(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun location(c: Context) = has(c, android.Manifest.permission.ACCESS_FINE_LOCATION)
    /** Before Android 10 there was no separate "all the time". */
    fun alwaysLocation(c: Context) = location(c) && (Build.VERSION.SDK_INT < 29 || has(c, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION))
    fun locationIsOn(c: Context) = LocationManagerCompat.isLocationEnabled(c.getSystemService(LocationManager::class.java))
    @Suppress("DEPRECATION")
    fun usage(c: Context) = c.getSystemService(AppOpsManager::class.java)
        .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    fun cover(c: Context) = Settings.canDrawOverlays(c)
    fun notify(c: Context) = Build.VERSION.SDK_INT < 33 || has(c, android.Manifest.permission.POST_NOTIFICATIONS)
    /**
     * Android 13 and later can hold switches back from apps that didn't come from a store. It doesn't tell the app, but an
     * app can see how it was installed, which is what Android goes by.
     */
    fun beHeldBack(c: Context) = Build.VERSION.SDK_INT >= 33 &&
        c.packageManager.getInstallSourceInfo(c.packageName).packageSource != PackageInstaller.PACKAGE_SOURCE_STORE
    fun everything(c: Context) = alwaysLocation(c) && usage(c) && cover(c)
}

object Apps {
    /** Never covered, whatever the rules say. Checked fresh, because the default phone or home app can change. */
    fun isEssential(c: Context, pkg: String): Boolean {
        if (pkg == c.packageName || pkg in fixed || Catalog.isEmergency(pkg)) return true
        val home = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        return home.any { it.activityInfo.packageName == pkg } || pkg == Telephony.Sms.getDefaultSmsPackage(c) ||
            pkg == c.getSystemService(TelecomManager::class.java).defaultDialerPackage || c.packageManager.getLaunchIntentForPackage(pkg) == null
    }
    private val fixed = setOf("com.android.settings", "com.android.systemui", "com.android.phone", "com.android.server.telecom", "com.android.incallui",
        "com.samsung.android.incallui", "com.samsung.android.dialer", "com.google.android.dialer", "com.android.dialer", "com.sec.android.app.safetyassurance",
        "com.google.android.apps.safetyhub", "com.android.stk", "com.google.android.permissioncontroller", "com.android.permissioncontroller",
        "com.google.android.packageinstaller", "com.android.packageinstaller")

    class Found(val info: AppInfo, val fun_: Boolean)

    /** Every app a person could choose to block. */
    fun list(c: Context): List<Found> {
        val pm = c.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }.filter { !isEssential(c, it.packageName) }.map { i ->
                Found(AppInfo(i.packageName, pm.getApplicationLabel(i).toString(), i.flags and ApplicationInfo.FLAG_SYSTEM != 0, i.category == ApplicationInfo.CATEGORY_NEWS),
                    i.category in setOf(ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_VIDEO))
            }.sortedBy { it.info.label.lowercase() }
    }
    fun name(c: Context, pkg: String): String = try { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
}

/** The real phone, from Android 8 up. */
@SuppressLint("MissingPermission")
open class PhoneEnv(private val context: Context, private val handler: Handler) : Env {
    override fun now() = System.currentTimeMillis()

    /** The current Wi-Fi name, "" when not on Wi-Fi, or null when Android won't say. */
    @Suppress("DEPRECATION")
    fun wifiName(): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm.allNetworks.none { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }) return ""
        val name = context.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid?.trim('"')
        return name?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
    }

    fun locate(precise: Boolean, wait: Long = 25_000, done: (Location?) -> Unit) {
        val lm = context.getSystemService(LocationManager::class.java)
        if (!Can.location(context) || !LocationManagerCompat.isLocationEnabled(lm)) return done(null)
        val order = when {
            Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER) -> listOf(LocationManager.FUSED_PROVIDER)
            precise -> listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            else -> listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        }.filter { it in lm.allProviders && lm.isProviderEnabled(it) }
        // Older phones: if the first way finds nothing in its share of the time, try the other.
        fun attempt(n: Int) { if (n >= order.size) done(null) else one(lm, order[n], precise, wait / order.size) { if (it == null) attempt(n + 1) else done(it) } }
        attempt(0)
    }

    private fun one(lm: LocationManager, provider: String, precise: Boolean, wait: Long, done: (Location?) -> Unit) {
        var finished = false
        val cancel = CancellationSignal()
        // Before Android 12, wait for a new position. "Current" can be an old one there: if a phone stamps it with a wrong time, it never stops looking new.
        var fresh: LocationListenerCompat? = null
        fun finish(l: Location?) {
            if (finished) return
            finished = true
            fresh?.let { lm.removeUpdates(it) }
            done(l?.takeUnless { LocationCompat.isMock(it) }) // a faked location counts as unknown
        }
        handler.postDelayed({ if (!finished) { cancel.cancel(); finish(null) } }, wait)
        try {
            if (Build.VERSION.SDK_INT >= 31) lm.getCurrentLocation(provider, LocationRequest.Builder(0).setDurationMillis(wait).setMaxUpdates(1)
                .setQuality(if (precise) LocationRequest.QUALITY_HIGH_ACCURACY else LocationRequest.QUALITY_BALANCED_POWER_ACCURACY).build(), cancel, { handler.post(it) }) { finish(it) }
            else { fresh = LocationListenerCompat { finish(it) }; lm.requestLocationUpdates(provider, 0L, 0f, fresh!!, handler.looper) }
        } catch (_: SecurityException) { finish(null) }
    }

    override fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit) {
        if (home == null) return done(Reading(null, null))
        val name = wifiName()
        val onHome = when { home.ssid == null -> false; name == null -> null; else -> name == home.ssid }
        fun reading(l: Location?): Reading {
            if (l == null) return Reading(onHome, null)
            val d = FloatArray(1)
            Location.distanceBetween(home.lat, home.lon, l.latitude, l.longitude, d)
            return Reading(onHome, d[0].toDouble(), l.accuracy.toDouble())
        }
        if (onHome == true) return locate(false, 4_000) { done(reading(it)) }
        if (precise) return locate(true) { done(reading(it)) }
        // Out: a cheap reading is enough when clearly far away. Otherwise take one precise reading.
        locate(false, 8_000) { l ->
            val r = reading(l)
            if (r.metres != null && r.metres - r.accuracy > 1_000) done(r) else locate(true) { done(reading(it)) }
        }
    }

    override fun usage(from: Long, to: Long, before: OpenApps): Usage {
        val found = context.getSystemService(UsageStatsManager::class.java).queryEvents(from, to)
        val events = mutableListOf<UseEvent>()
        val e = UsageEvents.Event()
        while (found != null && found.getNextEvent(e)) {
            val type = when (e.eventType) { // these numbers are the same on every Android version
                UsageEvents.Event.ACTIVITY_RESUMED -> UseEvent.Type.OPENED
                UsageEvents.Event.ACTIVITY_PAUSED -> UseEvent.Type.PAUSED
                UsageEvents.Event.ACTIVITY_STOPPED -> UseEvent.Type.STOPPED
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UseEvent.Type.SCREEN_OFF
                UsageEvents.Event.DEVICE_SHUTDOWN -> UseEvent.Type.SHUT_DOWN
                UsageEvents.Event.DEVICE_STARTUP -> UseEvent.Type.STARTED_UP
                else -> continue
            }
            val screen = type <= UseEvent.Type.STOPPED
            if (screen && FadeApp.of(e.packageName ?: continue) == null) continue
            events += UseEvent(e.timeStamp, type, if (screen) e.packageName + "/" + e.className else null)
        }
        return UsageLogic.count(events, before, from, to)
    }
}
