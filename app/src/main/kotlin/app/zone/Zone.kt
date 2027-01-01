package app.zone

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import java.io.File

class ZoneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Zone.start(this)
    }
}

/** Runs the checks, one at a time, on its own thread. */
object Zone {
    lateinit var env: Env private set
    lateinit var enforcer: Enforcer private set
    lateinit var handler: Handler private set
    private lateinit var app: Context
    private lateinit var store: Store
    private lateinit var crashes: File

    @Volatile var state = State(); private set
    /** True once Zone has failed and given everything back. It tries again after an hour. */
    @Volatile var failed = false; private set
    private val listeners = mutableSetOf<() -> Unit>()

    fun start(context: Context) {
        app = context.applicationContext
        crashes = File(app.filesDir, "crashes")
        enforcer = Enforcer(app)
        store = Store(app)
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            Log.e(Enforcer.TAG, "Zone crashed", e)
            try { onCrash() } catch (x: Throwable) { Log.e(Enforcer.TAG, "Crash handler failed", x) }
            // Not passed on: Android's crash dialog would hold Zone frozen until someone closed it.
            Process.killProcess(Process.myPid())
        }
        handler = Handler(HandlerThread("zone").apply { start() }.looper)
        env = makeEnv(app, handler)
        failed = CrashLogic.failed(crashTimes()) && System.currentTimeMillis() - crashTimes().last() < HOUR
        if (!failed && CrashLogic.failed(crashTimes())) crashes.delete()
        try { state = store.load() } catch (e: Exception) {
            // The memory file is damaged. Nothing in it can be trusted, so give everything back.
            Log.e(Enforcer.TAG, "State is unreadable", e)
            failed = true
            crashes.writeText(List(CrashLogic.LIMIT) { System.currentTimeMillis() }.joinToString("\n"))
            store.file.baseFile.renameTo(File(app.filesDir, "state.damaged"))
            enforcer.restoreAll(null)
        }
        ZoneService.start(app)
    }

    private fun crashTimes() = try { crashes.readLines().mapNotNull { it.toLongOrNull() } } catch (_: Exception) { emptyList() }

    private fun onCrash() {
        val times = CrashLogic.add(crashTimes(), System.currentTimeMillis())
        crashes.writeText(times.joinToString("\n"))
        if (CrashLogic.failed(times)) {
            enforcer.restoreAll(state)
            store.save(state.copy(hidden = emptySet(), greyWallpaper = false))
        }
    }

    private fun save(s: State) {
        if (s != state) store.save(s)
        state = s
    }

    fun listen(f: () -> Unit) { synchronized(listeners) { listeners += f } }
    fun unlisten(f: () -> Unit) { synchronized(listeners) { listeners -= f } }

    fun tryAgain() = handler.post { crashes.delete(); failed = false; check() }

    /** Changes the rules, then checks straight away. */
    fun request(c: Change) = handler.post {
        val (r, f) = RuleLogic.request(state.rules, state.fade, c, env.now())
        save(state.copy(rules = r, fade = f))
        if (c is Change.SetHome) Fences.set(app, state.rules.home)
        check()
    }
    fun cancel(p: Pending) = handler.post { save(state.copy(rules = RuleLogic.cancel(state.rules, p))); check() }

    fun finishSetup() = handler.post {
        if (!enforcer.isOwner || state.rules.home == null || !enforcer.picked.exists()) return@post
        enforcer.lockDown()
        save(state.copy(rules = state.rules.copy(locked = true), usageCursor = env.now()))
        ZoneService.start(app)
        Fences.set(app, state.rules.home)
        check()
    }

    private var reading = false
    private var again = false

    fun check(done: () -> Unit = {}) {
        handler.post {
            if (failed && System.currentTimeMillis() - (crashTimes().lastOrNull() ?: 0L) >= HOUR) { crashes.delete(); failed = false }
            if (!state.rules.locked || failed) { tell(); done(); return@post }
            if (!enforcer.isOwner) { // Removed over USB. Put the wallpaper back and stop.
                PlayGuard.set(app, false)
                enforcer.restoreAll(state)
                save(State())
                tell(); done(); return@post
            }
            if (reading) { again = true; waiting += done; return@post }
            reading = true
            waiting += done
            enforcer.keepLocationOn()
            env.read(state.rules.home, precise = state.zone.inside) { r ->
                reading = false
                act(r)
                if (again) { again = false; check() }
                else { val w = waiting.toList(); waiting.clear(); w.forEach { it() } }
            }
        }
    }
    private val waiting = mutableListOf<() -> Unit>()

    private fun act(r: Reading) {
        val now = env.now()
        var s = state
        // Usage first, so the weekly check sees all of it. Split at day edges.
        val fadeStart = s.fade.start
        // Android logs events a moment late, so leave the last few seconds for the next check.
        val seen = maxOf(s.usageCursor, now - USAGE_LAG)
        if (s.rules.fadeOn && fadeStart != null) {
            var from = maxOf(s.usageCursor, fadeStart)
            var fade = s.fade
            var open = s.openApps
            while (from < seen) {
                val to = minOf(seen, fadeStart + (FadeLogic.day(fadeStart, from) + 1) * DAY)
                val u = env.usage(from, to, open)
                for ((a, ms) in u.total) fade = FadeLogic.addUsage(fade, a, ms, from)
                open = u.still
                from = to
            }
            s = s.copy(fade = fade, openApps = open)
        } else s = s.copy(openApps = OpenApps())
        s = s.copy(usageCursor = seen)
        val oldHome = s.rules.home
        val (rules, fade) = RuleLogic.applyDue(s.rules, s.fade, now)
        s = s.copy(
            rules = rules, fade = if (rules.fadeOn) FadeLogic.check(fade, now) else fade,
            zone = ZoneLogic.step(s.zone, r, now), wifi = r.onHomeWifi, metres = r.metres, lastCheck = now,
        )
        save(s)
        if (rules.home != oldHome) Fences.set(app, rules.home)
        PlayGuard.set(app, enforcer.apply(state) { save(state.copy(hidden = it)) })
        enforcer.grey(state.rules.grey)
        if (state.greyWallpaper != state.zone.inside && enforcer.wallpaper(state.zone.inside))
            save(state.copy(greyWallpaper = state.zone.inside))
        val leaving = ZoneLogic.lookAgain(state.zone, r)
        if (!leaving && !ZoneLogic.mayBeArriving(state.zone, r)) retries = 0
        else if (retries < 5) {
            if (state.zone.leavingSince == null) retries++ // no clear position, so don't keep trying for ever
            again(if (leaving) ZoneLogic.EXIT_WAIT + 1000 else MINUTE)
        }
        tell()
    }

    private const val USAGE_LAG = 5_000L
    private var retries = 0

    private fun again(ms: Long) {
        handler.removeCallbacksAndMessages(LEAVING)
        handler.postDelayed({ check() }, LEAVING, ms)
        val i = PendingIntent.getBroadcast(app, 1, Intent(app, SignalReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        app.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + ms, i)
    }
    private val LEAVING = Any()

    private fun tell() {
        val l = synchronized(listeners) { listeners.toList() }
        app.mainExecutor.execute { l.forEach { it() } }
    }

    /** Gives everything back and hands over control of the phone. Only reachable over USB. */
    fun recover(done: () -> Unit) = handler.post {
        PlayGuard.set(app, false)
        enforcer.restoreAll(state)
        store.save(State()); state = State()
        if (enforcer.isOwner) enforcer.giveUpOwner()
        done()
    }
}
