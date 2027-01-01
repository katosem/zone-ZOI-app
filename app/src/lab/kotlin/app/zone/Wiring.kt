package app.zone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper

fun makeEnv(context: Context, handler: Handler): Env = LabEnv(context, handler)
const val FIRST_DAY_ONLY_TIKTOK = false

/** Fake senses. With "sensors=real" it uses the emulator's own location and Wi-Fi. */
class LabEnv(context: Context, handler: Handler) : PhoneEnv(context, handler) {
    private val p = context.getSharedPreferences("lab", 0)
    override fun now() = System.currentTimeMillis() + p.getLong("skip", 0)
    override fun read(home: Home?, precise: Boolean, done: (Reading) -> Unit) {
        if (p.getBoolean("realSensors", false)) return super.read(home, precise, done)
        done(Reading(
            when (p.getString("wifi", "unknown")) { "home" -> true; "off" -> false; else -> null },
            p.getString("metres", "unknown")!!.toDoubleOrNull(),
        ))
    }
    override fun usage(from: Long, to: Long, before: OpenApps): Usage {
        if (p.getBoolean("realUsage", false)) return super.usage(from - p.getLong("skip", 0), to - p.getLong("skip", 0), before)
        // Fake use is handed over once, then cleared.
        val m = FadeApp.entries.associateWith { p.getLong("use_" + it.name, 0) }.filterValues { it > 0 }
        p.edit().apply { m.keys.forEach { remove("use_" + it.name) } }.commit()
        return Usage(m, before)
    }
}

/** Lets the test script drive the lab build. This file is not in the real build. */
class LabReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val e = c.getSharedPreferences("lab", 0).edit()
        val old = c.getSharedPreferences("lab", 0)
        i.getStringExtra("wifi")?.let { e.putString("wifi", it) }
        i.getStringExtra("metres")?.let { e.putString("metres", it) }
        i.getStringExtra("skipMin")?.let { e.putLong("skip", old.getLong("skip", 0) + it.toLong() * MINUTE) }
        i.getStringExtra("sensors")?.let { e.putBoolean("realSensors", it == "real") }
        i.getStringExtra("usage")?.let { e.putBoolean("realUsage", it == "real") }
        i.getStringExtra("use")?.split(",")?.forEach { val (a, m) = it.split("="); e.putLong("use_$a", m.toLong() * MINUTE) }
        e.commit()
        if (i.hasExtra("crash")) { Handler(Looper.getMainLooper()).post { error("Lab crash") }; return }
        if (i.hasExtra("damage")) { Store(c).file.baseFile.writeText("{broken"); android.os.Process.killProcess(android.os.Process.myPid()); return }
        i.getStringExtra("setup")?.let { visible ->
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(10, 200, 60)) }
                .compress(Bitmap.CompressFormat.PNG, 100, Zone.enforcer.picked.outputStream())
            Zone.request(Change.SetHome(Home(51.5, -0.12, "AndroidWifi")))
            visible.split(",").forEach { Zone.request(Change.ShowApp(it)) }
            if (i.hasExtra("fade")) Zone.request(Change.FadeSwitch(true))
            Zone.finishSetup()
        }
        i.getStringExtra("home")?.let { Zone.request(Change.SetHome(Home(51.5, -0.12, "AndroidWifi"))) }
        i.getStringExtra("show")?.let { Zone.request(Change.ShowApp(it)) }
        i.getStringExtra("hide")?.let { Zone.request(Change.HideApp(it)) }
        i.getStringExtra("fadeSwitch")?.let { Zone.request(Change.FadeSwitch(it == "on")) }
        i.getStringExtra("only")?.let { Zone.request(Change.OnlyHide(if (it == "off") null else it.split(",").toSet())) }
        i.getStringExtra("ungone")?.let { Zone.request(Change.Ungone(FadeApp.valueOf(it))) }
        if (i.hasExtra("cancel")) Zone.state.rules.pending.forEach { Zone.cancel(it) }
        val p = goAsync()
        fun finish() { p.resultData = "STATE" + Json.write(Zone.state) + "|failed=" + Zone.failed; p.finish() }
        if (i.hasExtra("quiet")) Zone.handler.post { finish() } else Zone.check { finish() }
    }
}
