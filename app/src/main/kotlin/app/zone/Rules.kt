package app.zone

data class Home(val lat: Double, val lon: Double, val ssid: String?)

/** One change to the rules. */
sealed interface Change {
    data class SetHome(val home: Home) : Change
    data class ShowApp(val pkg: String) : Change
    data class HideApp(val pkg: String) : Change
    data class FadeSwitch(val on: Boolean) : Change
    data class Grey(val on: Boolean) : Change
    /** First-day mode: hide only these packages. Null means the full rules. */
    data class OnlyHide(val packages: Set<String>?) : Change
    data class Ungone(val app: FadeApp) : Change
}

data class Pending(val change: Change, val due: Long)

data class Rules(
    val locked: Boolean = false,          // false only during setup
    val home: Home? = null,
    val visible: Set<String> = emptySet(),
    val fadeOn: Boolean = false,
    val grey: Boolean = false,
    val onlyHide: Set<String>? = null,
    val pending: List<Pending> = emptyList(),
)

object RuleLogic {
    /** How long a change waits. Zero is tightening. */
    fun delay(r: Rules, c: Change): Long = when (c) {
        is Change.Ungone -> 7 * DAY
        else -> if (!r.locked) 0 else when (c) {
            is Change.SetHome -> if (r.home == null) 0 else DAY
            is Change.ShowApp -> DAY
            is Change.HideApp -> 0
            is Change.FadeSwitch -> if (c.on) 0 else DAY
            is Change.Grey -> if (c.on) 0 else DAY
            is Change.OnlyHide -> if (c.packages == null) 0 else DAY
            is Change.Ungone -> 7 * DAY
        }
    }

    private fun target(c: Change): Any = when (c) {
        is Change.SetHome -> "home"
        is Change.ShowApp -> "app:" + c.pkg
        is Change.HideApp -> "app:" + c.pkg
        is Change.FadeSwitch -> "fade"
        is Change.Grey -> "grey"
        is Change.OnlyHide -> "only"
        is Change.Ungone -> "gone:" + c.app
    }

    fun request(r: Rules, f: FadeState, c: Change, now: Long): Pair<Rules, FadeState> {
        if (c is Change.ShowApp && Catalog.neverVisible(c.pkg)) return r to f
        // A second request for the same thing replaces the first and restarts its wait.
        val cleared = r.copy(pending = r.pending.filter { target(it.change) != target(c) })
        val wait = delay(r, c)
        return if (wait == 0L) apply(cleared, f, c, now)
        else cleared.copy(pending = cleared.pending + Pending(c, now + wait)) to f
    }

    fun cancel(r: Rules, p: Pending) = r.copy(pending = r.pending - p)

    fun applyDue(r: Rules, f: FadeState, now: Long): Pair<Rules, FadeState> {
        var rules = r
        var fade = f
        for (p in r.pending.filter { it.due <= now }) {
            rules = rules.copy(pending = rules.pending - p)
            val (a, b) = apply(rules, fade, p.change, now)
            rules = a; fade = b
        }
        return rules to fade
    }

    private fun apply(r: Rules, f: FadeState, c: Change, now: Long): Pair<Rules, FadeState> = when (c) {
        is Change.SetHome -> r.copy(home = c.home) to f
        is Change.ShowApp -> r.copy(visible = r.visible + c.pkg) to f
        is Change.HideApp -> r.copy(visible = r.visible - c.pkg) to f
        is Change.Grey -> r.copy(grey = c.on) to f
        is Change.OnlyHide -> r.copy(onlyHide = c.packages) to f
        is Change.FadeSwitch -> r.copy(fadeOn = c.on) to when {
            !c.on -> f.copy(start = null, lastCheckedWeek = 0, usage = emptyMap())
            r.fadeOn && f.start != null -> f
            else -> f.copy(start = now, lastCheckedWeek = 0, usage = emptyMap())
        }
        is Change.Ungone -> r to f.copy(gone = f.gone - c.app, released = f.released + c.app)
    }
}

/** Counts crashes. Three in ten minutes means Zone has failed and must let everything go. */
object CrashLogic {
    const val LIMIT = 3
    const val WINDOW = 10 * MINUTE
    fun add(times: List<Long>, now: Long) = (times.filter { now - it in 0..WINDOW } + now)
    fun failed(times: List<Long>) = times.size >= LIMIT
}
