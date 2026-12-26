package app.zone

/** Where Zone gets the time, its position and usage from. The lab build replaces this. */
interface Env {
    fun now(): Long
    /** Calls back on Zone's own thread. */
    fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit)
    /** Time each fade-out app was on screen between two times. [before] is what was open when the last window ended. */
    fun usage(from: Long, to: Long, before: OpenApps): Usage
}
