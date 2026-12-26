package app.zone

import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.util.Date

/** Shared plain layout helpers. */
abstract class Screen : Activity() {
    protected lateinit var box: LinearLayout
    protected val look get() = Dish.look(Zone.state.zone.inside)
    private val ui = Handler(Looper.getMainLooper())
    private val redraw = { draw() }
    private val tick = object : Runnable { override fun run() { onTick(); ui.postDelayed(this, 60_000) } }

    abstract fun draw()
    open fun onTick() = draw()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(box); isFillViewport = true }
        scroll.setOnApplyWindowInsetsListener { _, i ->
            val s = i.getInsets(android.view.WindowInsets.Type.systemBars())
            box.setPadding(dp(24), s.top + dp(24), dp(24), s.bottom + dp(24)); i
        }
        setContentView(scroll)
    }
    override fun onResume() { super.onResume(); Zone.listen(redraw); ui.post(tick) }
    override fun onPause() { Zone.unlisten(redraw); ui.removeCallbacks(tick); super.onPause() }

    protected fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    protected fun clear() { box.removeAllViews(); (box.parent as View).setBackgroundColor(look.page) }
    protected fun text(s: String, size: Float = 16f, soft: Boolean = false, top: Int = 0, onClick: (() -> Unit)? = null) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(if (soft) look.soft else look.text); typeface = resources.getFont(R.font.hanken_grotesk)
            setPadding(0, dp(top), 0, 0)
            if (onClick != null) { minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { onClick() } }
            box.addView(this)
        }
    protected fun heading(s: String) = text(s, 20f, top = 28).also { it.isAccessibilityHeading = true }
    protected fun button(s: String, onClick: () -> Unit) = text(s, onClick = onClick).apply {
        paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(v, i); i.className = "android.widget.Button"
            }
        }
    }
    protected fun switch(label: String, on: Boolean, change: (Boolean) -> Unit) = Switch(this).apply {
        text = label; textSize = 16f; setTextColor(look.text); typeface = resources.getFont(R.font.hanken_grotesk)
        minHeight = dp(48); isChecked = on
        thumbTintList = ColorStateList.valueOf(look.text); trackTintList = ColorStateList.valueOf(look.soft)
        setOnCheckedChangeListener { _: CompoundButton, v: Boolean -> change(v) }
        box.addView(this, LinearLayout.LayoutParams(-1, -2))
    }
    protected fun date(t: Long): String = DateFormat.getMediumDateFormat(this).format(Date(t))
    protected fun time(t: Long): String = DateFormat.getTimeFormat(this).format(Date(t))

    /** Finds home from where the phone is now, asks, then calls back. */
    protected fun findHome(then: (Home) -> Unit) {
        val phone = Zone.env as? PhoneEnv ?: return
        Zone.handler.post {
            val wifi = phone.wifiName()?.takeIf { it.isNotEmpty() }
            phone.locate(true) { l ->
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    val d = AlertDialog.Builder(this)
                    if (l == null || l.accuracy > 50) d.setMessage("Zone can't find your location clearly enough. Move near a window and try again.").setPositiveButton("OK", null)
                    else d.setMessage(if (wifi == null) "Set home here, with no Wi-Fi network? You're not connected to one." else "Set home here, with the Wi-Fi network “$wifi”?")
                        .setPositiveButton("Set home") { _, _ -> then(Home(l.latitude, l.longitude, wifi)) }.setNegativeButton("Cancel", null)
                    d.show()
                }
            }
        }
    }
}

class MainActivity : Screen() {
    override fun onResume() {
        super.onResume()
        if (!Zone.state.rules.locked && !Zone.failed) startActivity(Intent(this, SetupActivity::class.java))
        else Zone.check()
    }
    override fun draw() {
        clear()
        val s = Zone.state
        if (Zone.failed) {
            text("Zone has stopped.", 34f)
            text("Something went wrong, so every hidden app and your wallpaper are back. Zone will try again within an hour.", top = 8)
            button("Try again now") { Zone.tryAgain() }
            return
        }
        text(if (s.zone.inside) "You're home." else "You're out.", 34f)
        box.addView(DishView(this).apply { contentDescription = "Petri dish with home in the centre and a marker for you" },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24); bottomMargin = dp(24) })
        text("Home Wi-Fi: " + when (s.wifi) { true -> "connected"; false -> "not connected"; null -> "unknown" })
        text("Distance: " + (s.metres?.let { if (it < 1000) "${it.toInt()} m" else "%.1f km".format(it / 1000) } ?: "unknown"), top = 4)
        text("Last check: " + if (s.lastCheck == 0L) "not yet" else time(s.lastCheck), top = 4)
        button("Rules") { startActivity(Intent(this, RulesActivity::class.java)) }
    }
}

class RulesActivity : Screen() {
    private var apps: List<AppInfo> = emptyList()
    override fun onResume() {
        super.onResume()
        Zone.handler.post { apps = Zone.enforcer.apps(Zone.state.hidden); runOnUiThread { draw() } }
    }
    private fun name(p: String) = apps.firstOrNull { it.pkg == p }?.label ?: p
    private fun describe(c: Change) = when (c) {
        is Change.SetHome -> "Move home"
        is Change.ShowApp -> "Show ${name(c.pkg)} at home"
        is Change.HideApp -> "Hide ${name(c.pkg)} at home"
        is Change.FadeSwitch -> "Turn the fade out off"
        is Change.Grey -> "Turn greyscale off"
        is Change.OnlyHide -> "Hide fewer apps"
        is Change.Ungone -> "Take ${c.app.label} off the Gone list"
    }
    private fun left(ms: Long): String {
        val m = (ms.coerceAtLeast(0) + MINUTE - 1) / MINUTE
        return if (m >= 48 * 60) "${m / 1440} days ${m % 1440 / 60} h left" else "${m / 60} h ${m % 60} min left"
    }
    override fun draw() {
        val at = (box.parent as ScrollView).scrollY
        clear()
        val r = Zone.state.rules; val f = Zone.state.fade; val now = Zone.env.now()
        text("Rules", 34f)
        text("Loosening a rule takes 24 hours. Tightening is instant.", soft = true, top = 4)
        if (r.pending.isNotEmpty()) heading("Waiting")
        for (p in r.pending) {
            text(describe(p.change) + "\n" + left(p.due - now), top = 8)
            button("Cancel") { Zone.cancel(p) }
        }
        heading("Home")
        text("Wi-Fi: " + (r.home?.ssid ?: "none"))
        button("Set home here") { findHome { Zone.request(Change.SetHome(it)) } }
        heading("Switches")
        r.onlyHide?.let { text("Only TikTok is hidden for now."); button("Use the full rules") { Zone.request(Change.OnlyHide(null)) } }
        switch("Fade out", r.fadeOn) { Zone.request(Change.FadeSwitch(it)); draw() }
        switch("Greyscale", r.grey) { Zone.request(Change.Grey(it)); draw() }
        heading("Gone")
        if (f.gone.isEmpty()) text("Nothing yet.", soft = true)
        for ((a, t) in f.gone.toList().sortedBy { it.second }) {
            text("${a.label}, ${date(t)}", top = 8)
            if (r.pending.none { it.change == Change.Ungone(a) }) button("Take off the list (7 days)") { Zone.request(Change.Ungone(a)) }
        }
        val listed = apps.filter { !it.essential }
        heading("Visible at home")
        for (a in listed.filter { it.pkg in r.visible && !Catalog.neverVisible(it.pkg) }) switch(a.label, true) { Zone.request(Change.HideApp(a.pkg)); draw() }
        heading("Hidden at home")
        for (a in listed.filter { it.pkg !in r.visible || Catalog.neverVisible(it.pkg) }) {
            if (Catalog.neverVisible(a.pkg)) text(a.label, soft = true).apply { minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL }
            else switch(if (a.pkg == Catalog.PLAY) "${a.label} (can't be opened)" else a.label, false) { Zone.request(Change.ShowApp(a.pkg)); draw() }
        }
        (box.parent as ScrollView).post { (box.parent as ScrollView).scrollTo(0, at) }
    }
}

class SetupActivity : Screen() {
    private var apps: List<AppInfo> = emptyList()
    private val chosen = mutableSetOf<String>()
    private var firstDay = FIRST_DAY_ONLY_TIKTOK

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Zone.handler.post {
            val found = Zone.enforcer.apps()
            runOnUiThread {
                apps = found
                chosen += found.filter { Catalog.place(it) == Place.VISIBLE }.map { it.pkg }
                draw()
            }
        }
    }
    override fun onTick() {} // Nothing here changes by itself.

    private fun usageOn() = getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri: Uri = data?.data ?: return
        contentResolver.openInputStream(uri)?.use { i -> Zone.enforcer.picked.outputStream().use { i.copyTo(it) } }
        draw()
    }

    override fun draw() {
        if (Zone.state.rules.locked) { finish(); return }
        val at = (box.parent as ScrollView).scrollY
        clear()
        text("Set up Zone", 34f)
        if (!Zone.enforcer.isOwner) { text("Zone doesn't control this phone yet. Run the setup command from your computer first.", top = 8); return }
        val home = Zone.state.rules.home
        heading("1. Home")
        text(if (home == null) "Stand at home, connected to your Wi-Fi." else "Home is set. Wi-Fi: ${home.ssid ?: "none"}")
        button(if (home == null) "Set home" else "Set home again") {
            Zone.enforcer.allowLocation(); findHome { Zone.request(Change.SetHome(it)) }
        }
        heading("2. Your wallpaper")
        text(if (Zone.enforcer.picked.exists()) "Picked. Zone puts this back when you leave." else "Pick the picture you use now. Zone puts it back when you leave.")
        button("Pick wallpaper") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1)
        }
        heading("3. Usage access")
        text(if (usageOn()) "On." else "Lets Zone count minutes in TikTok, Instagram, X and YouTube.")
        if (!usageOn()) button("Open settings") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        heading("4. Apps to keep at home")
        text("Anything left off is hidden at home.", soft = true)
        fun group(title: String, list: List<AppInfo>) {
            if (list.isEmpty()) return
            text(title, top = 16)
            for (a in list) switch(a.label, a.pkg in chosen) { if (it) chosen += a.pkg else chosen -= a.pkg }
        }
        val by = apps.groupBy { Catalog.place(it) }
        group("Kept", by[Place.VISIBLE].orEmpty())
        group("News and reading: pick yours", by[Place.NEWS_PICK].orEmpty())
        val (useful, unsure) = by[Place.CHECK].orEmpty().partition(Catalog::looksUseful)
        group("These look like banking, health or travel", useful)
        group("Not sure about these", unsure)
        text("Always hidden: " + by[Place.HIDDEN].orEmpty().joinToString { it.label }.ifEmpty { "none" }, soft = true, top = 16)
        if (Place.SUSPENDED in by) text("Play Store: can't be opened at home, but keeps running for your banking apps.", soft = true, top = 8)
        heading("5. Start")
        switch("First day: hide only TikTok", firstDay) { firstDay = it }
        text("After this, loosening a rule takes 24 hours.", soft = true)
        val ready = home != null && Zone.enforcer.picked.exists() && usageOn()
        if (!ready) text("Finish steps 1 to 3 first.") else button("Start Zone") {
            chosen.forEach { Zone.request(Change.ShowApp(it)) }
            Zone.request(Change.OnlyHide(if (firstDay) FadeApp.TIKTOK.packages.toSet() else null))
            if (!firstDay) Zone.request(Change.FadeSwitch(true))
            Zone.finishSetup()
        }
        (box.parent as ScrollView).post { (box.parent as ScrollView).scrollTo(0, at) }
    }
}
