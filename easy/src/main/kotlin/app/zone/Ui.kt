package app.zone

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Date
import kotlin.math.max
import kotlin.math.min

/** What differs between Android versions, in one place. */
abstract class Screen : Activity() {
    protected val prefs by lazy { getSharedPreferences("look", 0) }
    protected val dark get() = if (prefs.contains("dark")) prefs.getBoolean("dark", false)
        else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    protected fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    protected fun edges(v: View, put: (Insets) -> Unit) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(v) { _, i -> put(i.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())); WindowInsetsCompat.CONSUMED }
    }
    protected fun barIcons(dark: Boolean) = WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }

    // ---- Back. Android 13 and later want to be told beforehand; older ones ask when it happens.
    private var onBack: (() -> Unit)? = null
    private var taken: Any? = null
    protected fun takeBack(f: (() -> Unit)?) {
        val had = onBack != null; onBack = f
        if (Build.VERSION.SDK_INT >= 33 && had != (f != null)) tell(f != null)
    }
    @RequiresApi(33) private fun tell(yes: Boolean) {
        if (yes) OnBackInvokedCallback { onBack?.invoke() }.let { taken = it; onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
        else (taken as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it); taken = null }
    }
    @Deprecated("Deprecated in Android") @Suppress("DEPRECATION") override fun onBackPressed() { onBack?.invoke() ?: super.onBackPressed() }

    // ---- Permissions. Each opens the closest settings page this phone has.
    private fun open(vararg tries: Intent) { for (i in tries) try { startActivity(i); return } catch (_: ActivityNotFoundException) {} catch (_: SecurityException) {} }
    private val me get() = Uri.parse("package:$packageName")
    protected fun openAppInfo() = open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me))
    protected fun askUsage() = open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    protected fun askCover() = open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    protected fun openLocation() = open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    protected fun openBattery() = open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    protected fun askLocation() {
        val fine = android.Manifest.permission.ACCESS_FINE_LOCATION
        // Android asks for "all the time" separately, after the first yes.
        val want = if (!Can.location(this)) arrayOf(fine, android.Manifest.permission.ACCESS_COARSE_LOCATION) else if (Build.VERSION.SDK_INT >= 29) arrayOf(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) else return
        val seen = getSharedPreferences("asked", 0)
        // After two refusals Android stops asking, so the button must lead somewhere.
        if (seen.getBoolean(want[0], false) && !shouldShowRequestPermissionRationale(want[0])) openAppInfo() else requestPermissions(want, 1)
        seen.edit().putBoolean(want[0], true).apply()
    }
}

/** The whole app. The dish stays on screen and moves between the pages. */
class MainActivity : Screen() {
    private lateinit var root: FrameLayout
    private lateinit var dish: DishView
    private lateinit var main: MainPage
    private lateinit var mainScroll: ScrollView
    private lateinit var back: TextView
    private lateinit var mode: ModeIcon
    private lateinit var backFocus: Focus
    private lateinit var lists: Map<String, ListPage>
    private val ui = Handler(Looper.getMainLooper())

    private var page = MAIN
    private var step = 2            // 0 nothing yet, 1 the words, 2 everything
    private var speed = 1f
    private var home = false        // what the dish shows; briefly behind the truth while a change is played back
    private var catchingUp = false
    private var topEdge = 0; private var bottomEdge = 0
    private var tone = Tone.of(dark = false, home = false)
    private var toneRun: ValueAnimator? = null
    private var toneKey: Pair<Boolean, Boolean>? = null


    // ---- Setting up
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        home = Zone.state.zone.inside
        dish = DishView(this)
        main = MainPage(this) { go(RULES) }.apply { placed = { place(false) } }
        mainScroll = ScrollView(this).apply { addView(main); isVerticalScrollBarEnabled = false; setOnScrollChangeListener { _, _, _, _, _ -> follow() } }
        lists = listOf(RULES, WELCOME, SETUP, KEEP).associateWith { ListPage(this).apply { setOnScrollChangeListener { _, _, _, _, _ -> follow() } } }
        back = label(16f, true).apply { text = "Back"; gravity = Gravity.CENTER; minHeight = dp(48); minWidth = dp(48); setPadding(dp(12), 0, dp(12), 0); isA("Button"); setOnClickListener { goBack() } }
        backFocus = Focus(back)
        mode = ModeIcon(this).apply { isA("Button"); setOnClickListener { prefs.edit().putBoolean("dark", !this@MainActivity.dark).apply(); render() } }
        root = FrameLayout(this).apply {
            addView(dish, FrameLayout.LayoutParams(-1, -1)); addView(mainScroll, FrameLayout.LayoutParams(-1, -1))
            lists.values.forEach { addView(it, FrameLayout.LayoutParams(-1, -1)) }
            addView(back, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.TOP)); addView(mode, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END or Gravity.TOP))
            edges(this) { s -> setPadding(s.left, 0, s.right, 0); topEdge = s.top; bottomEdge = s.bottom; fit() }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (main.viewport != height) post { fit() } }
        }
        setContentView(root)
        page = b?.getString("page") ?: when { Zone.state.rules.locked -> MAIN; Can.location(this) -> SETUP; else -> WELCOME }
        b?.getStringArrayList("chosen")?.let { chosen += it }; picked = b?.getBoolean("picked") ?: false; fade = b?.getBoolean("fade") ?: false; tried = b?.getString("tried"); stuck = b?.getString("stuck"); beenToInfo = b?.getBoolean("info") ?: false
        restored = b != null
    }
    private var restored = false
    override fun onSaveInstanceState(b: Bundle) {
        super.onSaveInstanceState(b)
        b.putString("page", page); b.putStringArrayList("chosen", ArrayList(chosen)); b.putBoolean("picked", picked); b.putBoolean("fade", fade); b.putString("tried", tried); b.putString("stuck", stuck); b.putBoolean("info", beenToInfo)
    }

    /** Fits everything between the status bar and the bottom edge. */
    private fun fit() {
        if (root.height == 0) return
        main.above = topEdge; main.below = bottomEdge; main.viewport = root.height; main.requestLayout()
        for (v in listOf(back, mode)) v.layoutParams = (v.layoutParams as FrameLayout.LayoutParams).apply { topMargin = topEdge + dp(4); marginStart = dp(12); marginEnd = dp(10) }
        val side = max(dp(24), (root.width - root.paddingLeft - root.paddingRight - dp(480)) / 2)
        for ((k, v) in lists) {
            val under = if (k == RULES || k == KEEP) dp(200) else dp(258)
            // On a short screen the dish scrolls away with the list, so the list keeps its room.
            val fixed = if (short) dp(60) else under
            (v.layoutParams as FrameLayout.LayoutParams).topMargin = topEdge + fixed
            v.column.setPadding(side, under - fixed + dp(4), side, bottomEdge + dp(36))
        }
        root.requestLayout(); place(false)
    }
    private val short get() = root.height - topEdge - bottomEdge < dp(560)
    private fun follow() { dish.translationY = -(if (page == MAIN) mainScroll.scrollY else if (short) lists[page]!!.scrollY else 0).toFloat() }

    private var fly: ValueAnimator? = null
    /** Puts the dish where this page wants it. */
    private fun place(glide: Boolean) {
        val d = resources.displayMetrics.density
        val x = main.dishX; dish.full = main.dishUnit
        val (y, u) = when (page) { MAIN -> main.dishY to main.dishUnit; WELCOME, SETUP -> topEdge + 160 * d to 82 * d; else -> topEdge + 126 * d to 57 * d }
        val l = if (page == MAIN) 1f else 0f
        if (!glide && fly?.isRunning == true) return
        fly?.cancel(); val x0 = dish.cx; val y0 = dish.cy; val u0 = dish.unit; val l0 = dish.labels
        val f = { t: Float -> val e = Motion.EASE.getInterpolation(t); dish.cx = x0 + (x - x0) * e; dish.cy = y0 + (y - y0) * e; dish.unit = u0 + (u - u0) * e; dish.labels = l0 + (l - l0) * e; dish.invalidate() }
        if (glide) fly = Motion.run(1300, f = f) else f(1f)
    }

    // ---- Coming and going
    override fun onStart() {
        super.onStart()
        cameBack()
        if (!restored) open() else { home = Zone.state.zone.inside; step = 2 }
        dish.awake = true
        Zone.listen(redraw); ui.post(tick)
        if (restored) { render(); dish.settle(); restored = false }
        if (Zone.state.rules.locked) { ZoneService.start(this); Zone.check() }
        loadApps()
    }
    override fun onStop() {
        Zone.unlisten(redraw); ui.removeCallbacksAndMessages(null); catchingUp = false; dish.awake = false
        super.onStop()
    }
    override fun onConfigurationChanged(c: Configuration) { super.onConfigurationChanged(c); render() }
    private val redraw: () -> Unit = { render() }
    private val tick = object : Runnable { override fun run() { render(); ui.postDelayed(this, 60_000) } }

    /**
     * Says where I am, then grows the dish. In full the first time after arriving or leaving, and then the dish starts in
     * its old colours and changes; otherwise a quick version.
     */
    private fun open() {
        val now = Zone.state.zone.inside
        val before = if (prefs.contains("shown")) prefs.getBoolean("shown", false) else null
        val first = !opened; opened = true
        if (page != MAIN) { home = now; step = 2; if (first) dish.restart(home, dark, true); render(); return }
        main.reset()
        if (Motion.calm) { home = now; step = 2; dish.restart(home, dark, true); main.middle(false); render(); return }
        if (before == now) {
            speed = 2.6f; step = 2; home = now; dish.restart(home, dark, true); main.middle(false); render()
            ui.postDelayed({ speed = 1f }, 700)
            return
        }
        home = before ?: now; catchingUp = true; speed = 1f; step = 0; dish.restart(home, dark, false); main.middle(true); render()
        ui.postDelayed({ step = 1; render() }, 250)
        ui.postDelayed({ step = 2; main.middle(false); render() }, 1500)
        ui.postDelayed({ catchingUp = false; render() }, 2700)
    }
    private var opened = false
    private fun remember() { if (!prefs.contains("shown") || prefs.getBoolean("shown", false) != home) prefs.edit().putBoolean("shown", home).apply() }

    private fun go(to: String) {
        if (to == page) return
        ui.removeCallbacks(tick); page = to; step = 2; speed = 1f; catchingUp = false; main.middle(false)
        render(); place(true); follow(); ui.postDelayed(tick, 60_000)
    }
    private fun goBack() = go(if (page == KEEP) { picked = true; SETUP } else MAIN)

    // ---- Drawing
    private fun render() {
        val s = Zone.state
        // Setup can finish while the screen is open.
        val right = when { !s.rules.locked -> if (page == KEEP || page == WELCOME) page else SETUP; page == SETUP || page == KEEP || page == WELCOME -> MAIN; else -> page }
        if (right != page) { go(right); return }
        if (!catchingUp) home = s.zone.inside
        val from = if (s.zone.inside) -1 else 1
        colours()
        val on = page == MAIN; val full = on && step == 2; val key = s.zone.inside
        main.title.put(if (key) "You're home." else "You're out.", key, on && step > 0, if (full) (220 / speed).toLong() else 0, from, speed)
        val wrong = wrong()
        main.line.put(wrong?.first ?: if (key) "Your apps open again when you leave." else "Everything works normally.", key to wrong?.first, full, (340 / speed).toLong(), from, speed)
        val told = listOf(
            when (s.wifi) { true -> "Connected"; false -> "Not connected"; null -> "Unknown" },
            s.metres?.let { if (it < 1000) "${it.toInt()} m" else "%.1f km".format(it / 1000) } ?: "Unknown", ago(s.lastCheck))
        main.values.forEachIndexed { i, v -> v.put(told[i], key, full, ((450 + i * 80) / speed).toLong(), from, speed) }
        main.rest(full, from, speed)
        main.button.text = if (wrong == null) "Change a rule" else "Fix this"
        main.button.setOnClickListener { if (wrong == null) go(RULES) else wrong.second() }
        mainScroll.visibility = View.VISIBLE; mainScroll.importantForAccessibility = if (on) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        dish.importantForAccessibility = if (full) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO
        dish.contentDescription = if (key) "Petri dish. You are inside the clear ring round home." else "Petri dish. You are outside the clear ring round home."
        when (page) { RULES -> rules(); WELCOME -> welcome(); SETUP -> setup(); KEEP -> keep() }
        lists.forEach { (k, v) -> v.show(k == page, from) }
        backFocus.to(page == RULES || page == KEEP, 0, from, if (page == RULES || page == KEEP) 1f else 4f)
        dish.aim(home, dark, when { step < 2 -> 0f; page == WELCOME -> .32f; page == SETUP || page == KEEP -> .32f + .136f * done(); else -> 1f })
        val deep = page == RULES || page == KEEP
        takeBack(if (deep) ::goBack else null)
        if (full && !catchingUp) remember()
    }

    private fun colours() {
        val k = dark to home
        if (k == toneKey) return
        val first = toneKey == null; toneKey = k; mode.dark = dark; toneRun?.cancel()
        val a = tone; val b = Tone.of(dark, home)
        barIcons(dark)
        val f = { t: Float -> paint(a.towards(b, Motion.SLOW.getInterpolation(t), Motion.CSS.getInterpolation(min(t * 1200 / 700, 1f))), t == 1f) }
        if (first) f(1f) else toneRun = Motion.run(1200, f = f)
    }
    private fun paint(t: Tone, all: Boolean) {
        tone = t; root.setBackgroundColor(t.page); dish.tone = t; mode.tone = t; back.setTextColor(t.ink)
        if (all || page == MAIN) main.paint(t)
        // The other lists are out of sight, so they only need the final colours.
        lists.forEach { (k, v) -> if (all || k == page) v.paint(t) }
    }

    private fun ago(t: Long): String {
        if (t == 0L) return "Not yet"
        val m = (Zone.env.now() - t) / MINUTE; val d = Date(t)
        return when { m < 1 -> "Just now"; m < 60 -> "$m min ago"; DateUtils.isToday(t) -> DateFormat.getTimeFormat(this).format(d); else -> DateFormat.getMediumDateFormat(this).format(d) }
    }
    private fun left(ms: Long): String {
        val m = (ms.coerceAtLeast(0) + MINUTE - 1) / MINUTE
        return if (m >= 48 * 60) "${m / 1440} days ${m % 1440 / 60} h" else "${m / 60} h ${m % 60} min"
    }

    /** What stops ZOI from working, and how to put it right. */
    private fun wrong(): Pair<String, () -> Unit>? = when {
        !Can.locationIsOn(this) -> "Location is off, so ZOI can't tell where you are." to ::openLocation
        !Can.alwaysLocation(this) -> "ZOI needs location set to “Allow all the time”." to ::askLocation
        !Can.usage(this) -> "ZOI can't see which app is open, so nothing is covered." to ::askUsage
        !Can.cover(this) -> "ZOI can't cover apps, so they all open." to ::askCover
        else -> null
    }

    // ---- Rules
    private var apps: List<AppInfo> = emptyList()
    private var order: List<String> = emptyList()
    private var suggested: Set<String> = emptySet()
    private fun loadApps() = Zone.handler.post {
        val found = Apps.list(this); val now = found.map { it.info }; val fun_ = found.filter { Easy.looksDistracting(it.info, it.fun_) }.map { it.info.pkg }.toSet()
        runOnUiThread {
            apps = now; suggested = fun_
            // Covered apps first, and an app stays where it is while it is being changed.
            if (order.toSet() != now.map { it.pkg }.toSet()) order = now.sortedBy { !Easy.covers(it.pkg, Zone.state.rules) }.map { it.pkg }
            if (!isDestroyed) render()
        }
    }
    /** What the rules will be once a tap has gone through, so the switch moves at once. */
    private var preview: Pair<Rules, FadeState>? = null
    private fun change(c: Change) = tapped({ Easy.request(it.first, it.second, c, Zone.env.now()) }) { Zone.request(c) }
    private fun cancel(p: Pending) = tapped({ RuleLogic.cancel(it.first, p) to it.second }) { Zone.cancel(p) }
    private fun tapped(guess: (Pair<Rules, FadeState>) -> Pair<Rules, FadeState>, send: () -> Unit) {
        val mine = guess(preview ?: (Zone.state.rules to Zone.state.fade)); preview = mine
        dish.pulse(); send(); render()
        Zone.handler.post { runOnUiThread { if (preview === mine) { preview = null; render() } } }
    }

    private fun rules() {
        val (r, f) = preview ?: (Zone.state.rules to Zone.state.fade); val now = Zone.env.now()
        fun waiting(test: (Change) -> Boolean) = r.pending.firstOrNull { test(it.change) }
        val out = mutableListOf(Item("title", Item.Kind.TITLE, "Rules"), Item("lead", Item.Kind.LEAD, "Stricter is instant. Looser takes 24 hours."))
        fun switch(id: String, name: String, on: Boolean, sub: String, p: Pending?, flip: Change) {
            out += if (p != null) Item(id, Item.Kind.SWITCH, name, left(p.due - now) + " left. Tap to cancel", Item.WAITING) { cancel(p) }
            else Item(id, Item.Kind.SWITCH, name, sub, if (on) Item.ON else Item.OFF) { change(flip) }
        }
        fun action(id: String, name: String, sub: String, does: String, p: Pending?, tap: () -> Unit) {
            out += if (p != null) Item(id, Item.Kind.ACTION, name, left(p.due - now) + " left", action = "Cancel") { cancel(p) } else Item(id, Item.Kind.ACTION, name, sub, action = does, tap = tap)
        }
        val week = f.start?.let { FadeLogic.week(it, now) } ?: 1
        switch("fade", "Fade out", r.fadeOn, when { !r.fadeOn -> "Off"; week > FadeLogic.FINAL_WEEK -> "Finished"; else -> "Week $week of ${FadeLogic.FINAL_WEEK}" }, waiting { it is Change.FadeSwitch }, Change.FadeSwitch(!r.fadeOn))
        val move = waiting { it is Change.SetHome }
        action("home", if (move != null) "Moving home" else "Home", if (finding) FINDING else r.home?.ssid?.let { "Wi-Fi: $it" } ?: "No Wi-Fi network", "Set home here", move) { findHome { change(Change.SetHome(it)) } }
        out += Item("apps", Item.Kind.HEAD, "Apps to cover")
        val by = apps.associateBy { it.pkg }
        for (a in order.mapNotNull { by[it] }) {
            val on = Easy.covers(a.pkg, r)
            val sub = if (on) "Covered at home" else "Opens at home"
            switch("app:" + a.pkg, a.label, on, sub, waiting { it == Change.ShowApp(a.pkg) }, if (on) Change.ShowApp(a.pkg) else Change.HideApp(a.pkg))
        }
        out += Item("new", Item.Kind.NOTE, "Apps you install later open at home until you add them here.")
        out += Item("gone", Item.Kind.HEAD, "Gone")
        if (f.gone.isEmpty()) out += Item("none", Item.Kind.NOTE, "Nothing yet.")
        for ((a, t) in f.gone.toList().sortedBy { it.second })
            action("gone:$a", a.label, "Gone since " + DateFormat.getMediumDateFormat(this).format(Date(t)), "Bring back (7 days)", waiting { it == Change.Ungone(a) }) { change(Change.Ungone(a)) }
        lists[RULES]!!.put(out)
    }

    // ---- Setup
    /** Apps to cover at home. Nothing is chosen for anyone. */
    private val chosen = mutableSetOf<String>()
    private var picked = false
    private var fade = false
    private var finding = false
    /** The switch someone has just gone to turn on, "usage" or "cover". */
    private var tried: String? = null
    /** The switch they came back without. Android probably refused it, so the fix takes over the page. */
    private var stuck: String? = null
    private var beenToInfo = false
    private fun allowed(which: String?) = if (which == "usage") Can.usage(this) else Can.cover(this)
    private fun trySwitch(which: String) { tried = which; beenToInfo = false; if (which == "usage") askUsage() else askCover() }
    private fun cameBack() {
        tried?.let { if (!allowed(it) && Can.beHeldBack(this)) stuck = it }; tried = null
        if (stuck != null && allowed(stuck)) { stuck = null; beenToInfo = false }
    }
    private var offered = false
    private fun covering() = apps.count { it.pkg in chosen }
    private fun done() = listOf(Can.alwaysLocation(this), Zone.state.rules.home != null, Can.usage(this), Can.cover(this), picked && covering() > 0).count { it }

    private fun welcome() = lists[WELCOME]!!.put(listOf(
        Item("title", Item.Kind.TITLE, "Put down the phone."),
        Item("lead", Item.Kind.LEAD, "Get back to doing the things you love. ZOI covers the apps you choose while you're home. When you leave, they open again."),
        Item("key", Item.Kind.NOTE, "There's no off switch. Allowing an app again takes 24 hours. You can always uninstall ZOI."),
        // Google asks for this to be said before the permission appears.
        Item("data", Item.Kind.NOTE, "ZOI uses your location, even when it's closed or not in use, to know when you're home. It also looks at which app is open, so it can cover the ones you choose. " +
            "All of this stays on your phone. ZOI has no internet access."),
        Item("go", Item.Kind.BUTTON, "Set up ZOI") { go(SETUP) }))

    /** Android won't say that it refused, and only offers the way round after someone has tapped the grey switch. */
    private fun blocked(which: String) {
        val again = { trySwitch(which) }; val info = { beenToInfo = true; openAppInfo() }
        lists[SETUP]!!.put(listOf(
            Item("b:title", Item.Kind.TITLE, "Was the switch greyed out?"),
            Item("b:lead", Item.Kind.LEAD, "Android does this to apps that don't come from a store. You only need to fix it once."),
            Item("b:1", Item.Kind.NOTE, "1. Tap the grey switch once. Android says “App was denied access”. Close that."),
            Item("b:2", Item.Kind.NOTE, "2. Open App info, tap the three dots at the top, then “Allow restricted settings”."),
            Item("b:3", Item.Kind.NOTE, "3. Come back here and try the switch again. It won't be grey."),
            Item("b:go", Item.Kind.BUTTON, if (beenToInfo) "Try the switch again" else "Open App info", tap = if (beenToInfo) again else info),
            if (beenToInfo) Item("b:other", Item.Kind.ACTION, "Not done yet?", "Go back to App info", action = "Open", tap = info)
            else Item("b:other", Item.Kind.ACTION, "No three dots?", "They only appear after step 1", action = "Switch", tap = again),
            Item("b:no", Item.Kind.ACTION, "It wasn't greyed out", "Go back to the steps", action = "Back") { stuck = null; beenToInfo = false; render() }))
    }

    private fun setup() {
        stuck?.let { if (!allowed(it)) { blocked(it); return } }
        val out = mutableListOf(Item("title", Item.Kind.TITLE, "Set up ZOI"))
        fun step(id: String, name: String, sub: String, yes: Boolean, tap: () -> Unit) { out += Item(id, Item.Kind.STEP, name, sub, if (yes) Item.ON else Item.OFF, tap = tap) }
        val always = Can.alwaysLocation(this); val h = Zone.state.rules.home
        step("where", "Location", when { always -> "On, all the time"; Can.location(this) -> "Now choose “Allow all the time”"; else -> "Choose “While using the app”" }, always) { if (!always) askLocation() }
        step("home", "Home", when { finding -> FINDING; h != null -> h.ssid?.let { "Set to this place and “$it”" } ?: "Set to this place, with no Wi-Fi"; !Can.locationIsOn(this) -> "Turn on your phone's location first"; else -> "Stand at home, on your Wi-Fi" }, h != null) {
            when { !Can.location(this) -> askLocation(); !Can.locationIsOn(this) -> openLocation(); else -> findHome { Zone.request(Change.SetHome(it)) } }
        }
        val grey = if (Can.beHeldBack(this)) "If the switch is grey, tap it once, then come back here" else null
        step("usage", "See which app is open", if (Can.usage(this)) "On" else grey ?: "Find ZOI and switch it on", Can.usage(this)) { trySwitch("usage") }
        step("cover", "Let ZOI cover apps", if (Can.cover(this)) "On" else grey ?: "Find ZOI and allow it", Can.cover(this)) { trySwitch("cover") }
        step("keep", "Choose your apps", covering().let { n -> if (n == 0) "Choose at least one" else if (n == 1) "1 app is covered at home" else "$n apps are covered at home" }, picked && covering() > 0) { go(KEEP) }
        if (done() == 5) {
            val saved = Zone.picked.exists()
            out += Item("extra", Item.Kind.HEAD, "If you like")
            out += Item("fade", Item.Kind.SWITCH, "Fade out", "Covers TikTok, Instagram, X and YouTube everywhere within eight weeks", if (fade) Item.ON else Item.OFF) { fade = !fade; render() }
            out += Item("wall", Item.Kind.ACTION, "Grey wallpaper at home", if (saved) "On. Yours comes back when you leave" else "Pick the picture you use now, so it can come back", action = if (saved) "Change" else "Pick") {
                @Suppress("DEPRECATION") try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1) } catch (_: ActivityNotFoundException) {}
            }
            out += Item("power", Item.Kind.ACTION, "Battery", "If ZOI stops working, take it off battery saving", action = "Open") { openBattery() }
            out += Item("after", Item.Kind.NOTE, "After this, loosening a rule takes 24 hours.")
            out += Item("start", Item.Kind.BUTTON, "Start ZOI") { begin() }
        }
        lists[SETUP]!!.put(out)
        if (done() == 5 && !offered) { offered = true; ui.postDelayed({ lists[SETUP]!!.let { it.smoothScrollTo(0, it.column.height) } }, if (Motion.calm) 50 else 900) }
    }
    private fun begin() {
        if (Build.VERSION.SDK_INT >= 33 && !Can.notify(this)) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        Zone.finishSetup(chosen.toSet(), fade)
    }
    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(code, p, r); render() }

    private fun keep() {
        val out = mutableListOf(Item("title", Item.Kind.TITLE, "Choose your apps"), Item("lead", Item.Kind.LEAD, "Switch on the ones that distract you at home. Nothing is covered unless you choose it."))
        fun group(title: String, list: List<AppInfo>) {
            if (list.isEmpty()) return
            out += Item("head:$title", Item.Kind.HEAD, title)
            for (a in list) out += Item("app:" + a.pkg, Item.Kind.SWITCH, a.label, if (a.pkg in chosen) "Covered at home" else "Opens at home", if (a.pkg in chosen) Item.ON else Item.OFF) { if (!chosen.remove(a.pkg)) chosen += a.pkg; dish.pulse(); render() }
        }
        val (distracting, other) = apps.partition { it.pkg in suggested }
        group("Common distractions", distracting); group("Everything else", other)
        out += Item("new", Item.Kind.NOTE, "Apps you install later open at home until you add them here.")
        out += Item("done", Item.Kind.BUTTON, "Done") { goBack() }
        lists[KEEP]!!.put(out)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        try { contentResolver.openInputStream(uri)?.use { i -> Zone.picked.outputStream().use { i.copyTo(it) } } } catch (_: java.io.IOException) { Zone.picked.delete() }
        render()
    }

    /** Finds home from where the phone is now, asks, then calls back. */
    private fun findHome(then: (Home) -> Unit) {
        val phone = Zone.env as? PhoneEnv ?: return
        if (finding) return
        finding = true; render()
        Zone.handler.post {
            val wifi = phone.wifiName()?.takeIf { it.isNotEmpty() }
            phone.locate(true) { l ->
                runOnUiThread {
                    finding = false
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    render()
                    val d = AlertDialog.Builder(this, if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                    if (l == null || l.accuracy > 50) d.setMessage("ZOI can't find your location clearly enough. Move near a window and try again.").setPositiveButton("OK", null)
                    else d.setMessage(if (wifi == null) "Set home here, with no Wi-Fi network? You're not connected to one." else "Set home here, with the Wi-Fi network “$wifi”?")
                        .setPositiveButton("Set home") { _, _ -> then(Home(l.latitude, l.longitude, wifi)) }.setNegativeButton("Cancel", null)
                    d.show()
                }
            }
        }
    }

    companion object {
        const val MAIN = "main"; const val RULES = "rules"; const val WELCOME = "welcome"; const val SETUP = "setup"; const val KEEP = "keep"
        private const val FINDING = "Finding where you are…"
    }
}

/** What someone sees instead of a covered app. */
class BlockActivity : Screen() {
    private lateinit var root: FrameLayout
    private lateinit var dish: DishView
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        dish = DishView(this).apply { labels = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        root = FrameLayout(this); setContentView(root); takeBack(::leave); draw()
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); val same = i.getStringExtra("pkg") == intent.getStringExtra("pkg"); setIntent(i); if (!same) draw() }
    override fun onStart() { super.onStart(); dish.awake = true }
    /** Goes to the home screen, never back into the app. */
    private fun leave() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
    }
    private fun draw() {
        val pkg = intent.getStringExtra("pkg") ?: return finish()
        val gone = FadeApp.of(pkg)?.let { it in Zone.state.fade.gone } == true
        val t = Tone.of(dark, home = true); val name = Apps.name(this, pkg)
        root.removeAllViews(); root.setBackgroundColor(t.page); barIcons(dark)
        root.addView(dish, FrameLayout.LayoutParams(-1, -1))
        fun words(s: String, size: Float, bold: Boolean, line: Float, colour: Int) = label(size, bold, line, if (bold) -.03f else 0f).apply { text = s; gravity = Gravity.CENTER_HORIZONTAL; setTextColor(colour) }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM
            addView(words(if (gone) "Gone." else "Not at home.", 46f, true, 1.04f, t.ink), LinearLayout.LayoutParams(-1, -2))
            addView(words(if (gone) "$name has faded out." else "$name opens again when you leave.", 17f, false, 1.4f, t.soft), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            if (gone) addView(words("Uninstall it", 16f, true, 1.3f, t.ink).apply { minHeight = dp(48); gravity = Gravity.CENTER; isA("Button"); setOnClickListener { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            addView(pillButton("Close").apply { pill(this, t); setOnClickListener { leave() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(36) })
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(column) }
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        edges(root) { s ->
            val side = max(dp(24), (root.width - dp(480)) / 2)
            column.setPadding(side, s.top + dp(290), side, s.bottom + dp(20))
            dish.cx = resources.displayMetrics.widthPixels / 2f; dish.cy = s.top + dp(170).toFloat(); dish.unit = dp(100).toFloat(); dish.full = dish.unit; dish.invalidate()
        }
        ViewCompat.requestApplyInsets(root)
        dish.aim(true, dark, 1f); dish.settle()
    }
    override fun onStop() { dish.awake = false; super.onStop(); if (!isChangingConfigurations) finish() }
}
