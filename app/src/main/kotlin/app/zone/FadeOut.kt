package app.zone

/** The only four apps Zone may ever remove. Everything that uninstalls goes through this list. */
enum class FadeApp(val label: String, val packages: List<String>, val sites: List<String>) {
    TIKTOK("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"), listOf("tiktok.com")),
    INSTAGRAM("Instagram", listOf("com.instagram.android"), listOf("instagram.com")),
    X("X", listOf("com.twitter.android"), listOf("x.com", "twitter.com", "t.co")),
    YOUTUBE("YouTube", listOf("com.google.android.youtube"), listOf("youtube.com", "youtu.be", "youtube-nocookie.com"));

    companion object {
        fun of(pkg: String) = entries.firstOrNull { pkg in it.packages }
    }
}

/**
 * [usage] is milliseconds per app per day. Day 0 is the first 24 hours after [start].
 * [gone] is the date each app was removed. [released] apps came off the Gone list after 7 days
 * and are not faded again.
 */
data class FadeState(
    val start: Long? = null,
    val lastCheckedWeek: Int = 0,
    val usage: Map<FadeApp, Map<Int, Long>> = emptyMap(),
    val gone: Map<FadeApp, Long> = emptyMap(),
    val released: Set<FadeApp> = emptySet(),
)

object FadeLogic {
    const val LIMIT = 15 * MINUTE
    const val FIRST_CHECK_WEEK = 3
    const val FINAL_WEEK = 8

    fun day(start: Long, now: Long): Int = Math.floorDiv(now - start, DAY).toInt()
    fun week(start: Long, now: Long): Int = Math.floorDiv(now - start, WEEK).toInt() + 1

    fun addUsage(s: FadeState, app: FadeApp, ms: Long, at: Long): FadeState {
        val start = s.start ?: return s
        if (ms <= 0 || at < start) return s
        val d = day(start, at)
        val days = s.usage[app].orEmpty()
        return s.copy(usage = s.usage + (app to (days + (d to (days[d] ?: 0L) + ms))))
    }

    private fun used(s: FadeState, app: FadeApp, week: Int): Long =
        ((week - 1) * 7 until week * 7).sumOf { s.usage[app]?.get(it) ?: 0L }

    /** Runs the weekly check if one is due. A phone that was off for weeks gets one check, not several. */
    fun check(s: FadeState, now: Long): FadeState {
        val start = s.start ?: return s
        val w = week(start, now)
        if (w < FIRST_CHECK_WEEK || w <= s.lastCheckedWeek) return s
        val left = FadeApp.entries.filter { it !in s.gone && it !in s.released }
        val remove = if (w >= FINAL_WEEK) left else {
            left.filter { used(s, it, w - 1) < LIMIT && used(s, it, w - 2) < LIMIT }
                .minByOrNull { used(s, it, w - 1) + used(s, it, w - 2) }
                .let(::listOfNotNull)
        }
        return s.copy(lastCheckedWeek = w, gone = s.gone + remove.associateWith { now })
    }
}
