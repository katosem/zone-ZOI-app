package app.zone

import app.zone.UseEvent.Type.*
import org.junit.Assert.*
import org.junit.Test

class UsageTest {
    private val x = "com.twitter.android/Main"
    private val tt = "com.zhiliaoapp.musically/Main"

    /** Splits the events into 15-minute checks, saving and reloading in between as the phone does. */
    private fun run(events: List<UseEvent>, end: Long, every: Long = 15 * MINUTE): Map<FadeApp, Long> {
        val total = mutableMapOf<FadeApp, Long>()
        var s = State()
        var from = 0L
        while (from < end) {
            val to = minOf(from + every, end)
            val u = UsageLogic.count(events.filter { it.at in from until to }, s.openApps, from, to)
            u.total.forEach { (a, ms) -> total[a] = (total[a] ?: 0) + ms }
            s = Json.read(Json.write(s.copy(openApps = u.still)))
            from = to
        }
        assertEquals("something was left open", emptySet<String>(), s.openApps.open)
        return total
    }
    private fun session(at: Long, min: Int, key: String = x) = listOf(
        UseEvent(at, OPENED, key), UseEvent(at + min * MINUTE, PAUSED, key), UseEvent(at + min * MINUTE + 400, STOPPED, key))

    /** Started at every minute of the 15-minute cycle, so every position against the checks is covered. */
    private fun sessionIsExact(min: Int) {
        for (start in 0..15) assertEquals("start at minute $start", mapOf(FadeApp.X to min * MINUTE), run(session(start * MINUTE, min), 4 * HOUR))
        assertEquals(mapOf(FadeApp.X to min * MINUTE), run(session(7 * MINUTE + 1234, min), 4 * HOUR))
    }
    @Test fun twentyMinutes() = sessionIsExact(20)
    @Test fun sixtyMinutes() = sessionIsExact(60)
    @Test fun twoHours() = sessionIsExact(120)

    @Test fun sameAnswerHoweverOftenItChecks() {
        for (every in listOf(MINUTE, 7 * MINUTE, 15 * MINUTE, HOUR, 5 * HOUR))
            assertEquals(mapOf(FadeApp.X to 120 * MINUTE), run(session(4 * MINUTE, 120), 5 * HOUR, every))
    }
    @Test fun nothingOpenCountsNothing() = assertTrue(run(emptyList(), 2 * HOUR).isEmpty())
    @Test fun twoAppsAreKeptApart() = assertEquals(mapOf(FadeApp.X to 60 * MINUTE, FadeApp.TIKTOK to 20 * MINUTE),
        run(session(5 * MINUTE, 60) + session(70 * MINUTE, 20, tt), 2 * HOUR))
    @Test fun movingBetweenScreensIsCountedOnce() {
        val b = "com.twitter.android/Post"
        val e = listOf(UseEvent(0, OPENED, x), UseEvent(10 * MINUTE, OPENED, b), UseEvent(11 * MINUTE, PAUSED, x),
            UseEvent(11 * MINUTE + 500, STOPPED, x), UseEvent(40 * MINUTE, PAUSED, b), UseEvent(40 * MINUTE + 500, STOPPED, b))
        assertEquals(mapOf(FadeApp.X to 40 * MINUTE), run(e, HOUR))
    }
    @Test fun aNewCopyOfTheSameScreenKeepsCounting() {
        // Opening a profile from a profile: the old copy stops after the new one opens, here across a check.
        val t = 15 * MINUTE
        val e = listOf(UseEvent(0, OPENED, x), UseEvent(t - 300, PAUSED, x), UseEvent(t - 200, OPENED, x), UseEvent(t + 300, STOPPED, x),
            UseEvent(50 * MINUTE, PAUSED, x), UseEvent(50 * MINUTE + 300, STOPPED, x))
        assertEquals(mapOf(FadeApp.X to 50 * MINUTE - 100), run(e, HOUR))
    }
    @Test fun crashEndsIt() = assertEquals(mapOf(FadeApp.X to 50 * MINUTE),
        run(listOf(UseEvent(0, OPENED, x), UseEvent(50 * MINUTE, STOPPED, x)), 3 * HOUR))
    @Test fun screenOffEndsIt() = assertEquals(mapOf(FadeApp.X to 50 * MINUTE),
        run(listOf(UseEvent(0, OPENED, x), UseEvent(50 * MINUTE, SCREEN_OFF), UseEvent(50 * MINUTE + 90, PAUSED, x)), 3 * HOUR))
    @Test fun shuttingDownEndsIt() = assertEquals(mapOf(FadeApp.X to 50 * MINUTE),
        run(listOf(UseEvent(0, OPENED, x), UseEvent(50 * MINUTE, SHUT_DOWN), UseEvent(2 * HOUR, STARTED_UP)), 3 * HOUR))
    @Test fun aDeadBatteryDoesNotCountForEver() {
        val u = run(listOf(UseEvent(0, OPENED, x), UseEvent(20 * MINUTE, STARTED_UP)), 3 * HOUR)
        assertEquals(mapOf(FadeApp.X to 15 * MINUTE), u) // up to the last check before it died
    }
}
