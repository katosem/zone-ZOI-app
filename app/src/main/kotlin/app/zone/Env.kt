package app.zone

/** Where Zone gets the time, its position and usage from. The lab build replaces this. */
interface Env {
    fun now(): Long
    /** Calls back on Zone's own thread. */
    fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit)
    /** Milliseconds each fade-out app was on screen between two times. */
    fun usage(from: Long, to: Long): Map<FadeApp, Long>
}
