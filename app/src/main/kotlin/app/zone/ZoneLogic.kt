package app.zone

const val MINUTE = 60_000L
const val HOUR = 60 * MINUTE
const val DAY = 24 * HOUR
const val WEEK = 7 * DAY

/** What the phone can see right now. Null means unknown. */
data class Reading(val onHomeWifi: Boolean?, val metres: Double?, val accuracy: Double = 0.0)

data class ZoneState(val inside: Boolean, val leavingSince: Long? = null)

/** Decides whether the zone is on. No Android code in here, so it can be tested directly. */
object ZoneLogic {
    const val ENTER_M = 100.0
    const val EXIT_M = 200.0
    const val EXIT_WAIT = 2 * MINUTE
    const val NEARBY_M = 300.0

    /** Home Wi-Fi is gone and I'm not clearly at home, so I may be leaving. */
    fun lookAgain(s: ZoneState, r: Reading) =
        s.inside && r.onHomeWifi == false && (r.metres == null || r.metres > ENTER_M)

    /** Out, but close to home or unsure where, so I may be arriving. One reading just over 100 m mustn't end the search. */
    fun mayBeArriving(s: ZoneState, r: Reading) =
        !s.inside && r.onHomeWifi != true && (r.metres == null || r.metres - r.accuracy <= NEARBY_M)

    fun step(s: ZoneState, r: Reading, now: Long): ZoneState {
        val near = r.metres != null && r.metres <= ENTER_M
        if (r.onHomeWifi == true || near) return ZoneState(true)
        if (!s.inside) return ZoneState(false)
        // Leaving needs proof of both. Anything unknown keeps the zone on and restarts the wait.
        val far = r.metres != null && r.metres - r.accuracy > EXIT_M
        if (r.onHomeWifi != false || !far) return ZoneState(true)
        val since = s.leavingSince?.takeIf { it <= now } ?: now
        return if (now - since >= EXIT_WAIT) ZoneState(false) else ZoneState(true, since)
    }
}
