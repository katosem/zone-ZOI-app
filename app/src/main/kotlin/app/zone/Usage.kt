package app.zone

/** Something Android logged about a screen. [key] is the app and screen, or null when it's about the whole phone. */
data class UseEvent(val at: Long, val type: Type, val key: String? = null) {
    enum class Type { OPENED, PAUSED, STOPPED, SCREEN_OFF, SHUT_DOWN, STARTED_UP }
}

/**
 * What was still going on when the last check ended, so the next one can carry on from there.
 * [open] is every screen in use. [paused] is when each screen was left but not yet stopped.
 */
data class OpenApps(val open: Set<String> = emptySet(), val paused: Map<String, Long> = emptyMap())

data class Usage(val total: Map<FadeApp, Long>, val still: OpenApps)

object UsageLogic {
    /** Android stops a screen soon after pausing it. */
    private const val STOP_WAIT = 30_000L

    fun app(key: String) = FadeApp.of(key.substringBefore('/'))

    /**
     * Time each app was on screen from [from] to [to]. [events] must be in order and cover exactly that window.
     * An app with two screens open at once is counted once.
     */
    fun count(events: List<UseEvent>, before: OpenApps, from: Long, to: Long): Usage {
        val open = before.open.toMutableSet()
        val paused = before.paused.toMutableMap()
        val total = mutableMapOf<FadeApp, Long>()
        var last = from
        fun countUpTo(t: Long) {
            val end = t.coerceIn(last, maxOf(last, to))
            if (end > last) for (a in open.mapNotNull(::app).toSet()) total[a] = (total[a] ?: 0) + (end - last)
            last = end
        }
        for (e in events) {
            if (e.type != UseEvent.Type.STARTED_UP) countUpTo(e.at)
            when (e.type) {
                UseEvent.Type.OPENED -> e.key?.let { open += it }
                UseEvent.Type.PAUSED -> e.key?.let { open -= it; paused[it] = e.at }
                // Usually follows a pause. By then a new copy of the same screen may be open, which must keep counting.
                // Without a recent pause, the app crashed.
                UseEvent.Type.STOPPED -> e.key?.let { if (e.at - (paused.remove(it) ?: Long.MIN_VALUE / 2) > STOP_WAIT) open -= it }
                UseEvent.Type.SCREEN_OFF, UseEvent.Type.SHUT_DOWN -> open.clear()
                // The battery died or it crashed, so nothing says when use ended. Don't count the gap.
                UseEvent.Type.STARTED_UP -> { open.clear(); paused.clear(); last = maxOf(last, e.at) }
            }
        }
        countUpTo(to)
        return Usage(total, OpenApps(open, paused.filterValues { to - it <= STOP_WAIT }))
    }
}
