package app.zone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler

fun makeEnv(context: Context, handler: Handler): Env = LabEnv(context, handler)

/** Fake senses for the emulator. With "sensors=real" it uses the emulator's own location and Wi-Fi. */
class LabEnv(context: Context, handler: Handler) : PhoneEnv(context, handler) {
    private val p = context.getSharedPreferences("lab", 0)
    override fun now() = System.currentTimeMillis() + p.getLong("skip", 0)
    override fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit) {
        if (p.getBoolean("realSensors", false)) return super.read(home, precise, done)
        done(Reading(when (p.getString("wifi", "unknown")) { "home" -> true; "off" -> false; else -> null }, p.getString("metres", "unknown")!!.toDoubleOrNull()))
    }
    override fun usage(from: Long, to: Long, before: OpenApps): Usage {
        if (p.getBoolean("realUsage", false)) return super.usage(from - p.getLong("skip", 0), to - p.getLong("skip", 0), before)
        return Usage(emptyMap(), before)
    }
}

/** Lets the test script drive the lab build. This file is not in the real build. */
class LabReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val old = c.getSharedPreferences("lab", 0); val e = old.edit()
        for (k in listOf("wifi", "metres")) i.getStringExtra(k)?.let { e.putString(k, it) }
        i.getStringExtra("skipMin")?.let { e.putLong("skip", old.getLong("skip", 0) + it.toLong() * MINUTE) }
        i.getStringExtra("sensors")?.let { e.putBoolean("realSensors", it == "real") }
        i.getStringExtra("usage")?.let { e.putBoolean("realUsage", it == "real") }
        e.commit()
        i.getStringExtra("home")?.let { Zone.request(Change.SetHome(Home(51.5, -0.12, "AndroidWifi"))) }
        i.getStringExtra("setup")?.let { keep -> Zone.finishSetup(keep.split(",").toSet(), false) }
        i.getStringExtra("show")?.let { Zone.request(Change.ShowApp(it)) }
        i.getStringExtra("hide")?.let { Zone.request(Change.HideApp(it)) }
        i.getStringExtra("fadeSwitch")?.let { Zone.request(Change.FadeSwitch(it == "on")) }
        val p = goAsync()
        fun finish() { p.resultData = "STATE" + Json.write(Zone.state) + "|"; p.finish() }
        if (i.hasExtra("quiet")) Zone.handler.post { finish() } else Zone.check { finish() }
    }
}
