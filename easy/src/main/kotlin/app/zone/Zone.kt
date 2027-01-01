package app.zone

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.File

const val TAG = "ZoneEasy"

class ZoneApp : Application() {
    override fun onCreate() { super.onCreate(); Zone.start(this) }
}

/** Runs the checks, one at a time, on its own thread. */
object Zone {
    lateinit var env: Env private set
    lateinit var handler: Handler private set
    private lateinit var app: Context
    private lateinit var store: Store
    private val ui = Handler(Looper.getMainLooper())
    val picked get() = File(app.filesDir, "wallpaper")

    @Volatile var state = State(); private set
    private val listeners = mutableSetOf<() -> Unit>()

    fun start(context: Context) {
        app = context.applicationContext
        handler = Handler(HandlerThread("zone").apply { start() }.looper)
        env = makeEnv(app, handler)
        store = Store(app)
        state = try { store.load() } catch (e: Exception) {
            Log.e(TAG, "State is unreadable, so starting again", e); store.file.delete(); State() // nothing is hidden, so nothing can be stuck
        }
        ZoneService.start(app)
    }

    private fun save(s: State) { if (s != state) store.save(s); state = s }
    fun listen(f: () -> Unit) { synchronized(listeners) { listeners += f } }
    fun unlisten(f: () -> Unit) { synchronized(listeners) { listeners -= f } }
    private fun tell() { val l = synchronized(listeners) { listeners.toList() }; ui.post { l.forEach { it() } } }

    fun request(c: Change) = handler.post {
        val (r, f) = Easy.request(state.rules, state.fade, c, env.now())
        save(state.copy(rules = r, fade = f))
        if (c is Change.SetHome) Fences.set(app, state.rules.home)
        tell(); check()
    }
    fun cancel(p: Pending) = handler.post { save(state.copy(rules = RuleLogic.cancel(state.rules, p))); check() }

    fun finishSetup(cover: Set<String>, fade: Boolean) = handler.post {
        if (state.rules.home == null) return@post
        save(state.copy(rules = state.rules.copy(visible = emptySet(), onlyHide = cover), usageCursor = env.now()))
        if (fade) RuleLogic.request(state.rules, state.fade, Change.FadeSwitch(true), env.now()).let { (r, f) -> save(state.copy(rules = r, fade = f)) }
        save(state.copy(rules = state.rules.copy(locked = true)))
        ZoneService.start(app); Fences.set(app, state.rules.home); check()
    }

    fun blocks(pkg: String) = Easy.shouldBlock(pkg, Apps.isEssential(app, pkg), state.rules, state.fade, state.zone.inside)

    private var reading = false
    private var again = false
    private val waiting = mutableListOf<() -> Unit>()

    fun check(done: () -> Unit = {}) {
        handler.post {
            if (!state.rules.locked) { tell(); done(); return@post }
            waiting += done
            if (reading) { again = true; return@post }
            reading = true
            env.read(state.rules.home, precise = state.zone.inside) { r ->
                reading = false
                act(r)
                if (again) { again = false; check() } else { val w = waiting.toList(); waiting.clear(); w.forEach { it() } }
            }
        }
    }

    private fun act(r: Reading) {
        val now = env.now()
        var s = countUse(state, now)
        val oldHome = s.rules.home
        val (rules, fade) = RuleLogic.applyDue(s.rules, s.fade, now)
        s = s.copy(rules = rules, fade = if (rules.fadeOn) FadeLogic.check(fade, now) else fade,
            zone = ZoneLogic.step(s.zone, r, now), wifi = r.onHomeWifi, metres = r.metres, lastCheck = now)
        save(s)
        if (rules.home != oldHome) Fences.set(app, rules.home)
        Watch.set(app, s.zone.inside || s.fade.gone.isNotEmpty())
        if (s.greyWallpaper != s.zone.inside && picked.exists() && wallpaper(s.zone.inside)) save(state.copy(greyWallpaper = s.zone.inside))
        val leaving = ZoneLogic.lookAgain(state.zone, r)
        if (!leaving && !ZoneLogic.mayBeArriving(state.zone, r)) retries = 0
        else if (retries < 5) {
            if (state.zone.leavingSince == null) retries++ // no clear position, so don't keep trying for ever
            lookAgainIn(if (leaving) ZoneLogic.EXIT_WAIT + 1000 else MINUTE)
        }
        tell()
    }

    /** Minutes in the four fade-out apps, split at day edges. */
    private fun countUse(s: State, now: Long): State {
        val start = s.fade.start
        val seen = maxOf(s.usageCursor, now - MINUTE / 2) // a slow phone logs events late
        if (!s.rules.fadeOn || start == null) return s.copy(openApps = OpenApps(), usageCursor = seen)
        var from = maxOf(s.usageCursor, start); var fade = s.fade; var open = s.openApps
        while (from < seen) {
            val to = minOf(seen, start + (FadeLogic.day(start, from) + 1) * DAY)
            val u = env.usage(from, to, open)
            for ((a, ms) in u.total) fade = FadeLogic.addUsage(fade, a, ms, from)
            open = u.still; from = to
        }
        return s.copy(fade = fade, openApps = open, usageCursor = seen)
    }

    private var retries = 0
    private val LOOK = Any()
    private fun lookAgainIn(ms: Long) {
        handler.removeCallbacksAndMessages(LOOK)
        handler.postAtTime({ check() }, LOOK, SystemClock.uptimeMillis() + ms)
        app.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms,
            PendingIntent.getBroadcast(app, 1, Intent(app, SignalReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
    }

    /** Home screen only. Returns whether it worked. */
    private fun wallpaper(grey: Boolean): Boolean = try {
        val w = app.getSystemService(WallpaperManager::class.java)
        if (grey) {
            val m = app.resources.displayMetrics
            val image = Bitmap.createBitmap(m.widthPixels, m.heightPixels, Bitmap.Config.ARGB_8888)
            Dish.wallpaper(Canvas(image), image.width.toFloat(), image.height.toFloat())
            w.setBitmap(image, null, true, WallpaperManager.FLAG_SYSTEM)
        } else picked.inputStream().use { w.setStream(it, null, true, WallpaperManager.FLAG_SYSTEM) }
        true
    } catch (e: Exception) { Log.w(TAG, "Wallpaper change failed", e); false }
}
