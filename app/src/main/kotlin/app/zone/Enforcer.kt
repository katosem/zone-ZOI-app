package app.zone

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.PendingIntent
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import java.io.File

/** The only class that changes the phone. */
class Enforcer(private val context: Context) {
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val pm = context.packageManager
    private val admin = ComponentName(context, ZoneAdmin::class.java)
    val picked = File(context.filesDir, "wallpaper")

    val isOwner get() = dpm.isDeviceOwnerApp(context.packageName)

    private val all = PackageManager.MATCH_UNINSTALLED_PACKAGES or PackageManager.MATCH_DISABLED_COMPONENTS

    private fun packagesFor(i: Intent, flags: Int = all) =
        pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(flags.toLong())).map { it.activityInfo.packageName }.toSet()

    private fun browsers(): Set<String> = packagesFor(
        Intent(Intent.ACTION_VIEW, Uri.parse("http://example.invalid")).addCategory(Intent.CATEGORY_BROWSABLE),
        all or PackageManager.MATCH_ALL,
    )

    private fun essentials(): Set<String> {
        val roles = context.getSystemService(RoleManager::class.java)
        val home = packagesFor(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        val keyboards = context.getSystemService(InputMethodManager::class.java).inputMethodList.map { it.packageName }
        val held = listOf(RoleManager.ROLE_DIALER, RoleManager.ROLE_SMS, RoleManager.ROLE_EMERGENCY)
            .filter(roles::isRoleAvailable).mapNotNull {
                when (it) {
                    RoleManager.ROLE_DIALER -> context.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage
                    RoleManager.ROLE_SMS -> android.provider.Telephony.Sms.getDefaultSmsPackage(context)
                    else -> null
                }
            }
        val access = context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).map { it.resolveInfo.serviceInfo.packageName }
        return home + keyboards + held + access + listOfNotNull(WebView.getCurrentWebViewPackage()?.packageName) + setOf(
            context.packageName, "com.android.settings", "com.android.systemui", "com.android.phone",
            "com.android.emergency", "com.sec.android.app.safetyassurance", "com.google.android.apps.safetyhub",
            "com.android.stk", "com.google.android.gms", "com.google.android.documentsui", "com.android.documentsui", "com.google.android.permissioncontroller",
        )
    }

    /** Every app that can be launched, hidden or not. */
    fun apps(known: Set<String> = emptySet()): List<AppInfo> {
        val essential = essentials()
        val launchable = packagesFor(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER))
        return (launchable + known).mapNotNull { pkg ->
            val i = info(pkg) ?: return@mapNotNull null
            AppInfo(
                pkg, pm.getApplicationLabel(i).toString(), system = i.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                news = i.category == ApplicationInfo.CATEGORY_NEWS,
                essential = pkg in essential || Catalog.isEmergency(pkg) || i.uid % 100_000 < Process.FIRST_APPLICATION_UID,
            )
        }.sortedBy { it.label.lowercase() }
    }

    /** Null if the app is not installed for this user. Hidden apps count as installed. */
    private fun info(pkg: String): ApplicationInfo? = try {
        pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
            .takeIf { it.flags and ApplicationInfo.FLAG_INSTALLED != 0 || dpm.isApplicationHidden(admin, pkg) }
    } catch (_: PackageManager.NameNotFoundException) { null }

    /**
     * Works out what must be hidden, then [remember]s it before touching anything.
     * Returns true if Android refused to suspend the Play Store, so [PlayGuard] has to keep it closed.
     */
    fun apply(s: State, remember: (Set<String>) -> Unit): Boolean {
        val apps = apps(s.hidden)
        val web = if (s.fade.gone.isEmpty()) emptySet() else browsers()
        val inside = s.zone.inside && s.rules.locked
        val hide = apps.filter { Catalog.shouldHide(it, s.rules, s.fade, inside, it.pkg in web) }.map { it.pkg }.toSet()
        remember(s.hidden + hide)
        for (a in apps) {
            val want = a.pkg in hide
            // Ask Android, not our own list: it can hide an app again when it is reinstalled.
            if (dpm.isApplicationHidden(admin, a.pkg) != want && !dpm.setApplicationHidden(admin, a.pkg, want))
                Log.w(TAG, "Could not set hidden=$want for ${a.pkg}")
        }
        remember(hide)
        val stopPlay = Catalog.shouldSuspendPlay(s.rules, inside)
        val guard = !suspendPlay(stopPlay) && stopPlay
        restrict(UserManager.DISALLOW_INSTALL_APPS, inside && s.rules.onlyHide == null)
        block(s.fade.gone.keys)
        s.fade.gone.keys.forEach(::remove)
        return guard
    }

    /** The only place that uninstalls anything. It takes a [FadeApp], so nothing else can be passed in. */
    private fun remove(app: FadeApp) {
        for (pkg in app.packages) {
            val i = info(pkg) ?: continue
            if (i.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue // Built in: stays hidden for good.
            val done = PendingIntent.getBroadcast(
                context, 0, Intent(context, SignalReceiver::class.java).setAction(SignalReceiver.REMOVED), PendingIntent.FLAG_MUTABLE,
            )
            pm.packageInstaller.uninstall(pkg, done.intentSender)
        }
    }

    /** Returns whether it worked. Android refuses when the Play Store is also the phone's install checker. */
    private fun suspendPlay(on: Boolean): Boolean {
        val now = try { dpm.isPackageSuspended(admin, Catalog.PLAY) } catch (_: PackageManager.NameNotFoundException) { return true }
        return now == on || dpm.setPackagesSuspended(admin, arrayOf(Catalog.PLAY), on).isEmpty()
    }

    private fun block(gone: Set<FadeApp>) {
        val sites = gone.flatMap { it.sites }.sorted()
        val old = dpm.getApplicationRestrictions(admin, Catalog.CHROME).getStringArray("URLBlocklist")?.toList().orEmpty()
        if (sites == old) return
        dpm.setApplicationRestrictions(admin, Catalog.CHROME, Bundle().apply {
            if (sites.isNotEmpty()) putStringArray("URLBlocklist", sites.toTypedArray())
        })
    }

    private fun restrict(key: String, on: Boolean) {
        if (dpm.getUserRestrictions(admin).getBoolean(key) == on) return
        if (on) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
    }

    /** Locks the clock and location so neither can be used to cheat. Factory reset and USB debugging stay open. */
    fun lockDown() {
        allowLocation()
        restrict(UserManager.DISALLOW_CONFIG_LOCATION, true)
        restrict(UserManager.DISALLOW_CONFIG_DATE_TIME, true)
        restrict(UserManager.DISALLOW_ADD_USER, true)
        dpm.setAutoTimeEnabled(admin, true)
        dpm.setUserControlDisabledPackages(admin, listOf(context.packageName))
    }

    fun allowLocation() {
        for (p in listOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION,
            android.Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        )) dpm.setPermissionGrantState(admin, context.packageName, p, DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED)
        keepLocationOn()
    }

    fun keepLocationOn() {
        if (!context.getSystemService(android.location.LocationManager::class.java).isLocationEnabled)
            dpm.setLocationEnabled(admin, true)
    }

    fun grey(on: Boolean) {
        val r = context.contentResolver
        val now = Settings.Secure.getInt(r, DALTONIZER, 0) == 1 && Settings.Secure.getInt(r, "accessibility_display_daltonizer", -1) == 0
        if (now == on) return
        try {
            if (on) Settings.Secure.putInt(r, "accessibility_display_daltonizer", 0)
            Settings.Secure.putInt(r, DALTONIZER, if (on) 1 else 0)
        } catch (e: SecurityException) { Log.w(TAG, "Greyscale needs the USB permission step", e) }
    }

    /** Home screen only. The lock screen is never touched. Returns whether it worked. */
    fun wallpaper(grey: Boolean): Boolean = try {
        val w = context.getSystemService(WallpaperManager::class.java)
        if (grey) {
            val b = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            val image = Bitmap.createBitmap(b.width(), b.height(), Bitmap.Config.ARGB_8888)
            Dish.wallpaper(Canvas(image), b.width().toFloat(), b.height().toFloat())
            w.setBitmap(image, null, true, WallpaperManager.FLAG_SYSTEM)
        } else picked.inputStream().use { w.setStream(it, null, true, WallpaperManager.FLAG_SYSTEM) }
        true
    } catch (e: Exception) { Log.w(TAG, "Wallpaper change failed", e); false }

    /** Gives everything back. Each step runs even if the one before it fails. */
    fun restoreAll(s: State?) {
        fun attempt(f: () -> Unit) = try { f() } catch (e: Exception) { Log.e(TAG, "Restore step failed", e) }
        if (isOwner) {
            attempt {
                val every = pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong())).map { it.packageName }
                for (p in every + s?.hidden.orEmpty())
                    attempt { if (dpm.isApplicationHidden(admin, p)) dpm.setApplicationHidden(admin, p, false) }
            }
            attempt { suspendPlay(false) }
            attempt { restrict(UserManager.DISALLOW_INSTALL_APPS, false) }
            attempt { dpm.setApplicationRestrictions(admin, Catalog.CHROME, Bundle()) }
        }
        if (s == null || s.greyWallpaper) attempt { if (picked.exists()) wallpaper(false) }
        if (s?.rules?.grey == true) attempt { grey(false) }
    }

    @Suppress("DEPRECATION")
    fun giveUpOwner() {
        for (k in listOf(UserManager.DISALLOW_CONFIG_LOCATION, UserManager.DISALLOW_CONFIG_DATE_TIME, UserManager.DISALLOW_ADD_USER))
            dpm.clearUserRestriction(admin, k)
        dpm.clearDeviceOwnerApp(context.packageName)
        if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin) // otherwise Zone cannot be uninstalled
    }

    companion object {
        const val TAG = "Zone"
        private const val DALTONIZER = "accessibility_display_daltonizer_enabled"
    }
}
