package app.zone

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.util.Log

/**
 * Keeps the Play Store closed at home on phones where Android refuses to suspend it, which is any phone where it's
 * also the install checker. Looks once a second, only at home and only while the screen is on.
 * It has its own thread, so it keeps watching while Zone is busy hiding apps.
 */
object PlayGuard {
    private val handler by lazy { Handler(HandlerThread("play").apply { start() }.looper) }
    private var on = false
    private var last = 0L
    private val open = mutableSetOf<String>()
    private val TICK = Any()

    fun set(c: Context, want: Boolean) = handler.post {
        if (want == on) return@post
        on = want
        open.clear()
        last = System.currentTimeMillis() - HOUR // it may already be open when I get home
        handler.removeCallbacksAndMessages(TICK)
        if (on) tick(c)
    }

    /** The screen came on. */
    fun wake(c: Context) = handler.post { if (on) { handler.removeCallbacksAndMessages(TICK); tick(c) } }

    private fun tick(c: Context) {
        if (!on || !c.getSystemService(PowerManager::class.java).isInteractive) return
        val now = System.currentTimeMillis()
        // Android logs a moment late, so look back a little. Going over the same events twice is harmless.
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(last - 3_000, now + 1_000)
        val e = UsageEvents.Event()
        while (events != null && events.getNextEvent(e)) {
            if (e.packageName != Catalog.PLAY) continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> open += e.className.orEmpty()
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> open -= e.className.orEmpty()
            }
        }
        last = now
        if (open.isNotEmpty()) {
            Log.i(Enforcer.TAG, "Closing the Play Store")
            c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        handler.postDelayed({ tick(c) }, TICK, 1_000)
    }
}
