package app.zone

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Everything Zone remembers. Kept in one private file on the phone. */
data class State(
    val rules: Rules = Rules(),
    val fade: FadeState = FadeState(),
    val zone: ZoneState = ZoneState(false),
    val hidden: Set<String> = emptySet(),   // written before hiding, so nothing can be lost
    val greyWallpaper: Boolean = false,
    val wifi: Boolean? = null,
    val metres: Double? = null,
    val lastCheck: Long = 0,
    val usageCursor: Long = 0,
    val openApps: OpenApps = OpenApps(),    // still on screen when the last check ended
)

object Json {
    fun write(s: State): String = JSONObject().apply {
        val r = s.rules
        put("locked", r.locked); put("fadeOn", r.fadeOn); put("grey", r.grey)
        r.home?.let { put("home", home(it)) }
        put("visible", JSONArray(r.visible.toList()))
        r.onlyHide?.let { put("onlyHide", JSONArray(it.toList())) }
        put("pending", JSONArray(r.pending.map { change(it.change).put("due", it.due) }))
        val f = s.fade
        f.start?.let { put("fadeStart", it) }
        put("fadeWeek", f.lastCheckedWeek)
        put("usage", JSONObject().apply {
            f.usage.forEach { (a, w) -> put(a.name, JSONObject().apply { w.forEach { (k, v) -> put(k.toString(), v) } }) }
        })
        put("gone", JSONObject().apply { f.gone.forEach { (a, t) -> put(a.name, t) } })
        put("released", JSONArray(f.released.map { it.name }))
        put("inside", s.zone.inside); s.zone.leavingSince?.let { put("leavingSince", it) }
        put("hidden", JSONArray(s.hidden.toList())); put("greyWallpaper", s.greyWallpaper)
        s.wifi?.let { put("wifi", it) }; s.metres?.let { put("metres", it) }
        put("lastCheck", s.lastCheck); put("usageCursor", s.usageCursor)
        put("openApps", JSONArray(s.openApps.open.toList()))
        put("pausedApps", JSONObject().apply { s.openApps.paused.forEach { (k, v) -> put(k, v) } })
    }.toString()

    fun read(text: String): State {
        val o = JSONObject(text)
        return State(
            rules = Rules(
                o.getBoolean("locked"), o.optJSONObject("home")?.let(::home), o.getJSONArray("visible").strings(),
                o.getBoolean("fadeOn"), o.getBoolean("grey"), o.optJSONArray("onlyHide")?.strings(),
                o.getJSONArray("pending").objects().map { Pending(change(it), it.getLong("due")) },
            ),
            fade = FadeState(
                if (o.has("fadeStart")) o.getLong("fadeStart") else null, o.getInt("fadeWeek"),
                o.getJSONObject("usage").let { u ->
                    u.keys().asSequence().associate { a ->
                        val w = u.getJSONObject(a)
                        FadeApp.valueOf(a) to w.keys().asSequence().associate { it.toInt() to w.getLong(it) }
                    }
                },
                o.getJSONObject("gone").let { g -> g.keys().asSequence().associate { FadeApp.valueOf(it) to g.getLong(it) } },
                o.getJSONArray("released").strings().map(FadeApp::valueOf).toSet(),
            ),
            zone = ZoneState(o.getBoolean("inside"), if (o.has("leavingSince")) o.getLong("leavingSince") else null),
            hidden = o.getJSONArray("hidden").strings(), greyWallpaper = o.getBoolean("greyWallpaper"),
            wifi = if (o.has("wifi")) o.getBoolean("wifi") else null,
            metres = if (o.has("metres")) o.getDouble("metres") else null,
            lastCheck = o.getLong("lastCheck"), usageCursor = o.getLong("usageCursor"),
            openApps = OpenApps(
                o.optJSONArray("openApps")?.strings().orEmpty(),
                o.optJSONObject("pausedApps")?.let { p -> p.keys().asSequence().associateWith { p.getLong(it) } }.orEmpty(),
            ),
        )
    }

    private fun home(h: Home) = JSONObject().put("lat", h.lat).put("lon", h.lon).putOpt("ssid", h.ssid)
    private fun home(o: JSONObject) = Home(o.getDouble("lat"), o.getDouble("lon"), if (o.has("ssid")) o.getString("ssid") else null)

    private fun change(c: Change): JSONObject = JSONObject().put("type", c.javaClass.simpleName).apply {
        when (c) {
            is Change.SetHome -> put("home", home(c.home))
            is Change.ShowApp -> put("pkg", c.pkg)
            is Change.HideApp -> put("pkg", c.pkg)
            is Change.FadeSwitch -> put("on", c.on)
            is Change.Grey -> put("on", c.on)
            is Change.OnlyHide -> c.packages?.let { put("packages", JSONArray(it.toList())) }
            is Change.Ungone -> put("app", c.app.name)
        }
    }
    private fun change(o: JSONObject): Change = when (val t = o.getString("type")) {
        "SetHome" -> Change.SetHome(home(o.getJSONObject("home")))
        "ShowApp" -> Change.ShowApp(o.getString("pkg"))
        "HideApp" -> Change.HideApp(o.getString("pkg"))
        "FadeSwitch" -> Change.FadeSwitch(o.getBoolean("on"))
        "Grey" -> Change.Grey(o.getBoolean("on"))
        "OnlyHide" -> Change.OnlyHide(o.optJSONArray("packages")?.strings())
        "Ungone" -> Change.Ungone(FadeApp.valueOf(o.getString("app")))
        else -> error("Unknown change $t")
    }

    private fun JSONArray.strings() = (0 until length()).map { getString(it) }.toSet()
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
}

class Store(context: Context) {
    val file = AtomicFile(File(context.filesDir, "state.json"))

    fun load(): State = if (!file.baseFile.exists()) State() else Json.read(file.readFully().decodeToString())

    fun save(s: State) {
        val out = file.startWrite()
        try { out.write(Json.write(s).encodeToByteArray()); file.finishWrite(out) }
        catch (e: Exception) { file.failWrite(out); throw e }
    }
}
