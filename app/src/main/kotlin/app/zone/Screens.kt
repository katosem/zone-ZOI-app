package app.zone

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.Date
import kotlin.math.max
import kotlin.math.min

/** One thing in a list. [state] is the switch position, or whether a step is done. */
data class Item(val id: String, val kind: Kind, val name: String, val sub: String = "", val state: Int = OFF, val action: String = "", val tap: (() -> Unit)? = null) {
    enum class Kind { TITLE, LEAD, HEAD, NOTE, SWITCH, ACTION, STEP, BUTTON }
    companion object { const val OFF = 0; const val ON = 1; const val WAITING = 2 }
}

private fun View.isA(name: String, more: (AccessibilityNodeInfo) -> Unit = {}) {
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(v: View, i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(v, i); i.className = "android.widget.$name"; more(i) }
    }
}
private fun pill(v: TextView, t: Tone) { v.background = GradientDrawable().apply { cornerRadius = 28 * v.resources.displayMetrics.density; setColor(t.ink) }; v.setTextColor(t.onInk) }
private fun Context.pillButton(s: String) = label(17f, true).apply {
    text = s; gravity = Gravity.CENTER; minHeight = (56 * resources.displayMetrics.density).toInt(); isA("Button")
}

/** A scrolling list of [Item]s. When only the details change, rows are updated in place so their switches can slide. */
class ListPage(c: Context) : ScrollView(c) {
    private val dp = resources.displayMetrics.density
    private fun dp(n: Int) = (n * dp).toInt()
    val column = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
    private class Row(val id: String, val kind: Item.Kind, val view: View, val focus: Focus, val paint: (Tone) -> Unit, val put: (Item) -> Unit)
    private var rows = listOf<Row>()
    private var tone = Tone.of(dark = false, home = false)
    init { addView(column, LayoutParams(-1, -2)); isVerticalScrollBarEnabled = false; isFillViewport = true; visibility = INVISIBLE }

    fun paint(t: Tone) { tone = t; rows.forEach { it.paint(t) } }
    fun put(items: List<Item>) {
        if (items.map { it.id to it.kind } != rows.map { it.id to it.kind }) {
            val old = rows.associateBy { it.id to it.kind }
            column.removeAllViews()
            rows = items.map { old[it.id to it.kind] ?: make(it) }
            rows.forEach { column.addView(it.view) }
            if (showing) rows.forEach { it.focus.to(true) } // new rows in a list that is already open
        }
        rows.zip(items) { r, i -> r.put(i) }
    }
    private var showing = false
    fun show(yes: Boolean, from: Int) {
        if (yes == showing) return
        showing = yes
        if (yes) { visibility = VISIBLE; scrollTo(0, 0) }
        importantForAccessibility = if (yes) IMPORTANT_FOR_ACCESSIBILITY_AUTO else IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        rows.forEachIndexed { n, r -> r.focus.to(yes, if (yes) 160 + min(n, 12) * 60L else 0, from, if (yes) 1f else 4f) }
        removeCallbacks(hide); if (!yes) postDelayed(hide, if (Motion.calm) 0 else 330)
    }
    private val hide = Runnable { visibility = INVISIBLE }
    override fun onTouchEvent(e: android.view.MotionEvent) = showing && super.onTouchEvent(e)
    override fun onInterceptTouchEvent(e: android.view.MotionEvent) = !showing || super.onInterceptTouchEvent(e)

    private fun make(i: Item): Row {
        val c = context
        fun words(size: Float, bold: Boolean, line: Float, top: Int, bottom: Int, centre: Boolean, head: Boolean, spacing: Float, colour: (Tone) -> Int): Row {
            val v = c.label(size, bold, line, spacing).apply { if (centre) gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(top), 0, dp(bottom)); isAccessibilityHeading = head; layoutParams = LinearLayout.LayoutParams(-1, -2) }
            return Row(i.id, i.kind, v, Focus(v), { v.setTextColor(colour(it)) }) { if (v.text.toString() != it.name) v.text = it.name }
        }
        val row = when (i.kind) {
            Item.Kind.TITLE -> words(38f, true, 1.08f, 0, 8, true, true, -.03f) { it.ink }
            Item.Kind.LEAD -> words(16f, false, 1.4f, 0, 18, true, false, 0f) { it.soft }
            Item.Kind.HEAD -> words(20f, true, 1.3f, 20, 4, false, true, -.01f) { it.ink }
            Item.Kind.NOTE -> words(15f, false, 1.45f, 12, 4, false, false, 0f) { it.soft }
            Item.Kind.BUTTON -> {
                val b = c.pillButton(i.name).apply { layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(26) } }
                Row(i.id, i.kind, b, Focus(b), { pill(b, it) }) { x -> b.text = x.name; b.setOnClickListener { x.tap?.invoke() } }
            }
            else -> line(i)
        }
        row.paint(tone)
        return row
    }

    private fun line(i: Item): Row {
        val c = context
        val name = c.label(17f, true); val sub = c.label(14f, false)
        val texts = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; addView(name); addView(sub, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(1) }) }
        val toggle = if (i.kind == Item.Kind.SWITCH) Toggle(c) else null
        val tick = if (i.kind == Item.Kind.STEP) Tick(c) else null
        val action = if (i.kind == Item.Kind.ACTION) c.label(15f, true).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END; minHeight = dp(48) } else null
        val v = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; clipChildren = false; minimumHeight = dp(if (tick != null) 76 else 64); setPadding(0, dp(6), 0, dp(6))
            addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            addView(toggle ?: tick ?: action, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(16) })
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        var now = i; var swap: ValueAnimator? = null
        v.isScreenReaderFocusable = true
        v.isA(if (toggle != null) "Switch" else "Button") { n -> if (toggle != null) { n.isCheckable = true; n.isChecked = now.state == Item.ON } }
        return Row(i.id, i.kind, v, Focus(v), { t ->
            name.setTextColor(t.ink); sub.setTextColor(t.soft); toggle?.tone = t; tick?.tone = t; action?.setTextColor(t.ink)
        }) { x ->
            // Only a real change is worth moving for, not a minute going by.
            val moved = now.state != x.state || now.action != x.action
            now = x
            if (name.text.toString() != x.name) name.text = x.name
            if (sub.text.toString() != x.sub) sub.text = x.sub
            sub.visibility = if (x.sub.isEmpty()) GONE else VISIBLE
            toggle?.put(x.state); tick?.put(x.state == Item.ON); action?.text = x.action
            v.stateDescription = when { toggle != null -> when (x.state) { Item.WAITING -> "Waiting"; Item.ON -> "On"; else -> "Off" }; tick != null -> if (x.state == Item.ON) "Done" else "Not done"; else -> null }
            action?.contentDescription = x.action
            if (x.tap != null) v.setOnClickListener { x.tap.invoke() } else { v.setOnClickListener(null); v.isClickable = false }
            if (moved) { swap?.cancel(); swap = Motion.run(700) { t -> val e = Motion.EASE.getInterpolation(t); sub.alpha = e; sub.translationY = 6 * dp * (1 - e); Motion.blur(sub, 8 * (1 - e)) } }
        }
    }
}

/** The main screen's words and button. It also works out how much room is left for the dish. */
class MainPage(c: Context, rules: () -> Unit) : ViewGroup(c) {
    private val dp = resources.displayMetrics.density
    val title = Turning(c, 46f, true, 1.04f, -.03f)
    val line = Turning(c, 17f, false, 1.4f)
    private val head = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; addView(title, LinearLayout.LayoutParams(-1, -2)); addView(line, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (10 * dp).toInt() }) }
    private val names = listOf("Home Wi-Fi", "Distance from home", "Last checked").map { s -> c.label(16f, false).apply { text = s } }
    val values = List(3) { Turning(c, 16f, true, where = Gravity.END or Gravity.CENTER_VERTICAL) }
    private val nameFocus = names.map { Focus(it) }
    private val rows = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; clipChildren = false
        names.forEachIndexed { i, n -> addView(LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = (44 * dp).toInt(); clipChildren = false; isScreenReaderFocusable = true
            addView(n, LinearLayout.LayoutParams(0, -2, 1f)); addView(values[i], LinearLayout.LayoutParams(-2, -2).apply { marginStart = (12 * dp).toInt() })
        }) }
    }
    private val button = c.pillButton("Change a rule").apply { setOnClickListener { rules() } }
    private val rise = Focus(button, false, 16f)
    var above = 0; var below = 0; var viewport = 0
    var dishX = 0f; private set
    var dishY = 0f; private set
    var dishUnit = 1f; private set
    var placed: () -> Unit = {}
    /** 1 while the words are in the middle of the screen, 0 once they are at the top. */
    private var mid = 0f
    private var glide: ValueAnimator? = null

    init { clipChildren = false; clipToPadding = false; listOf(head, rows, button).forEach { addView(it) } }

    private fun d(n: Int) = (n * dp).toInt()
    private fun wide(w: Int) = min(w - d(48), d(480))
    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val x = MeasureSpec.makeMeasureSpec(wide(w), MeasureSpec.EXACTLY); val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        listOf(head, rows, button).forEach { it.measure(x, any) }
        val fixed = above + d(52) + head.measuredHeight + d(16) + d(10) + rows.measuredHeight + d(18) + button.measuredHeight + below + d(20)
        setMeasuredDimension(w, max(viewport, fixed + d(220)))
        dishUnit = min(min(wide(w), measuredHeight - fixed) / 2 / 1.06f, 190 * dp)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val x = (width - wide(width)) / 2; val w = wide(width)
        fun put(v: View, y: Int) = v.layout(x, y, x + w, y + v.measuredHeight)
        val headTop = above + d(52); put(head, headTop)
        val buttonTop = height - below - d(20) - button.measuredHeight; put(button, buttonTop)
        val rowsTop = buttonTop - d(18) - rows.measuredHeight; put(rows, rowsTop)
        dishX = width / 2f; dishY = (headTop + head.measuredHeight + d(16) + rowsTop - d(10)) / 2f
        head.pivotX = w / 2f; head.pivotY = 24 * dp
        setMid(mid); placed()
    }
    private fun setMid(m: Float) {
        mid = m; head.scaleX = 1 + .14f * m; head.scaleY = 1 + .14f * m
        head.translationY = m * (dishY + 34 * dp - head.top - title.height / 2f)
    }
    fun middle(yes: Boolean) {
        glide?.cancel()
        if (yes) setMid(1f) else if (mid > 0) { val a = mid; glide = Motion.run(1400) { setMid(a * (1 - Motion.EASE.getInterpolation(it))) } }
    }
    fun rest(yes: Boolean, from: Int, speed: Float) {
        nameFocus.forEach { it.to(yes, if (yes) (400 / speed).toLong() else 0, from, if (yes) speed else 4f) }
        rise.to(yes, if (yes) (550 / speed).toLong() else 0, 1, if (yes) speed else 4f)
    }
    fun reset() { (values + title + line).forEach { it.reset() }; (nameFocus + rise).forEach { it.reset() } }
    fun paint(t: Tone) { title.colour(t.ink); line.colour(t.soft); names.forEach { it.setTextColor(t.soft) }; values.forEach { it.colour(t.ink) }; pill(button, t) }
}

/** The whole app. The dish stays on screen and moves between the pages. */
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private lateinit var dish: DishView
    private lateinit var main: MainPage
    private lateinit var mainScroll: ScrollView
    private lateinit var back: TextView
    private lateinit var mode: ModeIcon
    private lateinit var backFocus: Focus
    private lateinit var lists: Map<String, ListPage>
    private val ui = Handler(Looper.getMainLooper())
    /** Only what the screen needs. The rules file is never written from here. */
    private val prefs by lazy { getSharedPreferences("look", 0) }

    private var page = MAIN
    private var step = 2            // 0 nothing yet, 1 the words, 2 everything
    private var speed = 1f
    private var home = false        // what the dish shows; briefly behind the truth while a change is played back
    private var catchingUp = false
    private var topEdge = 0; private var bottomEdge = 0
    private var tone = Tone.of(dark = false, home = false)
    private var toneRun: ValueAnimator? = null
    private var toneKey: Pair<Boolean, Boolean>? = null

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private val dark get() = if (prefs.contains("dark")) prefs.getBoolean("dark", false)
        else resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    // ---- Setting up
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        home = Zone.state.zone.inside
        dish = DishView(this)
        main = MainPage(this) { go(RULES) }.apply { placed = { place(false) } }
        mainScroll = ScrollView(this).apply { addView(main); isVerticalScrollBarEnabled = false; setOnScrollChangeListener { _, _, _, _, _ -> follow() } }
        lists = listOf(RULES, SETUP, KEEP, STOPPED).associateWith { ListPage(this).apply { setOnScrollChangeListener { _, _, _, _, _ -> follow() } } }
        back = label(16f, true).apply { text = "Back"; gravity = Gravity.CENTER; minHeight = dp(48); minWidth = dp(48); setPadding(dp(12), 0, dp(12), 0); isA("Button"); setOnClickListener { goBack() } }
        backFocus = Focus(back)
        mode = ModeIcon(this).apply { isA("Button"); setOnClickListener { prefs.edit().putBoolean("dark", !this@MainActivity.dark).apply(); render() } }
        root = FrameLayout(this).apply {
            addView(dish, FrameLayout.LayoutParams(-1, -1)); addView(mainScroll, FrameLayout.LayoutParams(-1, -1))
            lists.values.forEach { addView(it, FrameLayout.LayoutParams(-1, -1)) }
            addView(back, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.TOP)); addView(mode, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END or Gravity.TOP))
            setOnApplyWindowInsetsListener { _, i ->
                val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                setPadding(s.left, 0, s.right, 0); topEdge = s.top; bottomEdge = s.bottom; fit(); WindowInsets.CONSUMED
            }
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (main.viewport != height) post { fit() } }
        }
        setContentView(root)
        page = b?.getString("page") ?: when { Zone.failed -> STOPPED; !Zone.state.rules.locked -> SETUP; else -> intent.getStringExtra("page") ?: MAIN }
        chosen = b?.getStringArrayList("chosen")?.toMutableSet(); picked = b?.getBoolean("picked") ?: false; firstDay = b?.getBoolean("firstDay") ?: FIRST_DAY_ONLY_TIKTOK
        restored = b != null
    }
    private var restored = false
    override fun onSaveInstanceState(b: Bundle) {
        super.onSaveInstanceState(b)
        b.putString("page", page); chosen?.let { b.putStringArrayList("chosen", ArrayList(it)) }; b.putBoolean("picked", picked); b.putBoolean("firstDay", firstDay)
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
        val (y, u) = when (page) { MAIN -> main.dishY to main.dishUnit; SETUP, STOPPED -> topEdge + 160 * d to 82 * d; else -> topEdge + 126 * d to 57 * d }
        val l = if (page == MAIN) 1f else 0f
        if (!glide && fly?.isRunning == true) return
        fly?.cancel(); val x0 = dish.cx; val y0 = dish.cy; val u0 = dish.unit; val l0 = dish.labels
        val f = { t: Float -> val e = Motion.EASE.getInterpolation(t); dish.cx = x0 + (x - x0) * e; dish.cy = y0 + (y - y0) * e; dish.unit = u0 + (u - u0) * e; dish.labels = l0 + (l - l0) * e; dish.invalidate() }
        if (glide) fly = Motion.run(1300, f = f) else f(1f)
    }

    // ---- Coming and going
    override fun onStart() {
        super.onStart()
        if (!restored) open() else { home = Zone.state.zone.inside; step = 2 }
        dish.awake = true
        Zone.listen(redraw); ui.post(tick)
        if (restored) { render(); dish.settle(); restored = false }
        if (Zone.state.rules.locked && !Zone.failed) Zone.check()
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
    private val onBack = OnBackInvokedCallback { goBack() }
    private var backTaken = false

    // ---- Drawing
    private fun render() {
        val s = Zone.state
        // Setup finishing, ZOI stopping and ZOI starting again can all happen while the screen is open.
        val right = when { Zone.failed -> STOPPED; !s.rules.locked -> if (page == KEEP) KEEP else SETUP; page == SETUP || page == KEEP || page == STOPPED -> MAIN; else -> page }
        if (right != page) { go(right); return }
        if (!catchingUp) home = s.zone.inside
        val from = if (s.zone.inside) -1 else 1
        colours()
        val on = page == MAIN; val full = on && step == 2; val key = s.zone.inside
        main.title.put(if (key) "You're home." else "You're out.", key, on && step > 0, if (full) (220 / speed).toLong() else 0, from, speed)
        main.line.put(if (key) "Your apps come back when you leave." else "Everything works normally.", key, full, (340 / speed).toLong(), from, speed)
        val told = listOf(
            when (s.wifi) { true -> "Connected"; false -> "Not connected"; null -> "Unknown" },
            s.metres?.let { if (it < 1000) "${it.toInt()} m" else "%.1f km".format(it / 1000) } ?: "Unknown", ago(s.lastCheck))
        main.values.forEachIndexed { i, v -> v.put(told[i], key, full, ((450 + i * 80) / speed).toLong(), from, speed) }
        main.rest(full, from, speed)
        mainScroll.visibility = View.VISIBLE; mainScroll.importantForAccessibility = if (on) View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        dish.importantForAccessibility = if (full) View.IMPORTANT_FOR_ACCESSIBILITY_YES else View.IMPORTANT_FOR_ACCESSIBILITY_NO
        dish.contentDescription = if (key) "Petri dish. You are inside the clear ring round home." else "Petri dish. You are outside the clear ring round home."
        when (page) { RULES -> rules(); SETUP -> setup(); KEEP -> keep(); STOPPED -> stopped() }
        lists.forEach { (k, v) -> v.show(k == page, from) }
        backFocus.to(page == RULES || page == KEEP, 0, from, if (page == RULES || page == KEEP) 1f else 4f)
        dish.aim(home, dark, when { step < 2 || page == STOPPED -> 0f; page == SETUP || page == KEEP -> .32f + .14f * done(); else -> 1f })
        val deep = page == RULES || page == KEEP
        if (deep != backTaken) { backTaken = deep
            if (deep) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, onBack) else onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBack) }
        if (full && !catchingUp) remember()
    }

    private fun colours() {
        val k = dark to home
        if (k == toneKey) return
        val first = toneKey == null; toneKey = k; mode.dark = dark; toneRun?.cancel()
        val a = tone; val b = Tone.of(dark, home)
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else bars, bars)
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

    // ---- Rules
    private var apps: List<AppInfo> = emptyList()
    private var order: List<String> = emptyList()
    private fun loadApps() = Zone.handler.post {
        // Android only answers the app in control. That isn't ZOI before setup, or part way through removing it.
        val found = try { if (Zone.enforcer.isOwner) Zone.enforcer.apps(Zone.state.hidden) else return@post } catch (_: SecurityException) { return@post }
        runOnUiThread {
            apps = found
            if (chosen == null) chosen = found.filter { Catalog.place(it) == Place.VISIBLE }.map { it.pkg }.toMutableSet()
            // Kept apps first, and an app stays where it is while I change it.
            if (order.toSet() != found.map { it.pkg }.toSet()) order = found.sortedBy { it.pkg !in Zone.state.rules.visible }.map { it.pkg }
            if (!isDestroyed) render()
        }
    }
    /** What the rules will be once a tap has gone through, so the switch moves at once. */
    private var preview: Pair<Rules, FadeState>? = null
    private fun change(c: Change) = tapped({ RuleLogic.request(it.first, it.second, c, Zone.env.now()) }) { Zone.request(c) }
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
        r.onlyHide?.let { only ->
            val names = only.map { FadeApp.of(it)?.label ?: name(it) }.distinct().joinToString()
            action("only", "First day", "Only $names is hidden for now", "Use the full rules", null) { change(Change.OnlyHide(null)) }
        }
        waiting { it is Change.OnlyHide }?.let { action("less", "Hide fewer apps", "", "", it) {} }
        val week = f.start?.let { FadeLogic.week(it, now) } ?: 1
        switch("fade", "Fade out", r.fadeOn, when { !r.fadeOn -> "Off"; week > FadeLogic.FINAL_WEEK -> "Finished"; else -> "Week $week of ${FadeLogic.FINAL_WEEK}" }, waiting { it is Change.FadeSwitch }, Change.FadeSwitch(!r.fadeOn))
        switch("grey", "Greyscale", r.grey, if (r.grey) "The whole phone is grey at home" else "Off", waiting { it is Change.Grey }, Change.Grey(!r.grey))
        val move = waiting { it is Change.SetHome }
        action("home", if (move != null) "Moving home" else "Home", if (finding) FINDING else r.home?.ssid?.let { "Wi-Fi: $it" } ?: "No Wi-Fi network", "Set home here", move) { findHome { change(Change.SetHome(it)) } }
        out += Item("apps", Item.Kind.HEAD, "Apps at home")
        val by = apps.associateBy { it.pkg }
        for (a in order.mapNotNull { by[it] }.filter { !it.essential && !Catalog.neverVisible(it.pkg) }) {
            val on = a.pkg in r.visible
            val sub = when { on -> "Stays at home"; r.onlyHide != null && a.pkg !in r.onlyHide -> "Hidden once the full rules are on"; a.pkg == Catalog.PLAY -> "Can't be opened at home"; else -> "Hidden at home" }
            switch("app:" + a.pkg, a.label, on, sub, waiting { it == Change.ShowApp(a.pkg) }, if (on) Change.HideApp(a.pkg) else Change.ShowApp(a.pkg))
        }
        val others = apps.filter { Catalog.neverVisible(it.pkg) && FadeApp.of(it.pkg) == null }.map { it.label }
        val always = listOf("TikTok", "Instagram", "X", "YouTube") + others
        out += Item("always", Item.Kind.NOTE, always.dropLast(1).joinToString() + " and " + always.last() + (if (r.onlyHide == null) " are always hidden at home." else " will always be hidden at home."))
        out += Item("gone", Item.Kind.HEAD, "Gone")
        if (f.gone.isEmpty()) out += Item("none", Item.Kind.NOTE, "Nothing yet.")
        for ((a, t) in f.gone.toList().sortedBy { it.second })
            action("gone:$a", a.label, "Gone since " + DateFormat.getMediumDateFormat(this).format(Date(t)), "Bring back (7 days)", waiting { it == Change.Ungone(a) }) { change(Change.Ungone(a)) }
        lists[RULES]!!.put(out)
    }
    private fun name(p: String) = apps.firstOrNull { it.pkg == p }?.label ?: p

    // ---- Setup
    private var chosen: MutableSet<String>? = null
    private var picked = false
    private var firstDay = FIRST_DAY_ONLY_TIKTOK
    private var finding = false
    private fun usageOn() = getSystemService(AppOpsManager::class.java)
        .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    private fun done() = listOf(Zone.state.rules.home != null, Zone.enforcer.picked.exists(), usageOn(), picked).count { it }

    private fun setup() {
        val out = mutableListOf(Item("title", Item.Kind.TITLE, "Set up ZOI"))
        if (!Zone.enforcer.isOwner) {
            out += Item("not", Item.Kind.LEAD, "ZOI doesn't control this phone yet. Run the setup command from your computer first.")
            lists[SETUP]!!.put(out); return
        }
        fun step(id: String, name: String, todo: String, did: String, yes: Boolean, tap: () -> Unit) { out += Item(id, Item.Kind.STEP, name, if (yes) did else todo, if (yes) Item.ON else Item.OFF, tap = tap) }
        val h = Zone.state.rules.home
        step("home", "Home", if (finding) FINDING else "Stand at home, on your Wi-Fi", if (finding) FINDING else h?.ssid?.let { "Set to this place and “$it”" } ?: "Set to this place, with no Wi-Fi", h != null) {
            Zone.enforcer.allowLocation(); findHome { Zone.request(Change.SetHome(it)) }
        }
        step("wall", "Your wallpaper", "Pick the one you use now", "Saved for when you leave", Zone.enforcer.picked.exists()) {
            @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), 1)
        }
        step("usage", "Usage access", "Lets ZOI count your minutes", "On", usageOn()) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        step("keep", "Apps to keep", "Anything you leave off is hidden", "${chosen?.size ?: 0} apps stay at home", picked) { go(KEEP) }
        if (done() == 4) {
            out += Item("first", Item.Kind.SWITCH, "First day", "Hide only TikTok to begin with", if (firstDay) Item.ON else Item.OFF) { firstDay = !firstDay; render() }
            out += Item("after", Item.Kind.NOTE, "After this, loosening a rule takes 24 hours.")
            out += Item("start", Item.Kind.BUTTON, "Start ZOI") { begin() }
        }
        lists[SETUP]!!.put(out)
        // The start button can land below the edge of the screen, so bring it into view once.
        if (done() == 4 && !offered) { offered = true; ui.postDelayed({ lists[SETUP]!!.let { it.smoothScrollTo(0, it.column.height) } }, if (Motion.calm) 50 else 900) }
    }
    private var offered = false
    private fun begin() {
        chosen.orEmpty().forEach { Zone.request(Change.ShowApp(it)) }
        Zone.request(Change.OnlyHide(if (firstDay) FadeApp.TIKTOK.packages.toSet() else null))
        if (!firstDay) Zone.request(Change.FadeSwitch(true))
        Zone.finishSetup()
    }

    private fun keep() {
        val kept = chosen ?: return
        val out = mutableListOf(Item("title", Item.Kind.TITLE, "Apps to keep"), Item("lead", Item.Kind.LEAD, "Anything you leave off is hidden at home."))
        fun group(title: String, list: List<AppInfo>) {
            if (list.isEmpty()) return
            out += Item("head:$title", Item.Kind.HEAD, title)
            for (a in list) out += Item("app:" + a.pkg, Item.Kind.SWITCH, a.label, if (a.pkg in kept) "Stays at home" else "Hidden at home", if (a.pkg in kept) Item.ON else Item.OFF) { if (!kept.remove(a.pkg)) kept += a.pkg; dish.pulse(); render() }
        }
        val by = apps.groupBy { Catalog.place(it) }
        group("Kept", by[Place.VISIBLE].orEmpty())
        group("News and reading: pick yours", by[Place.NEWS_PICK].orEmpty())
        val (useful, unsure) = by[Place.CHECK].orEmpty().partition(Catalog::looksUseful)
        group("These look like banking, health or travel", useful)
        group("Not sure about these", unsure)
        out += Item("always", Item.Kind.NOTE, "Always hidden: " + by[Place.HIDDEN].orEmpty().joinToString { it.label }.ifEmpty { "none" })
        if (Place.SUSPENDED in by) out += Item("play", Item.Kind.NOTE, "Play Store: can't be opened at home, but keeps running for your banking apps.")
        out += Item("done", Item.Kind.BUTTON, "Done") { goBack() }
        lists[KEEP]!!.put(out)
    }

    private fun stopped() = lists[STOPPED]!!.put(listOf(
        Item("title", Item.Kind.TITLE, "ZOI has stopped."),
        Item("lead", Item.Kind.LEAD, "Something went wrong, so every hidden app and your wallpaper are back. ZOI will try again within an hour."),
        Item("again", Item.Kind.BUTTON, "Try again now") { Zone.tryAgain() }))

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        contentResolver.openInputStream(uri)?.use { i -> Zone.enforcer.picked.outputStream().use { i.copyTo(it) } }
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
        const val MAIN = "main"; const val RULES = "rules"; const val SETUP = "setup"; const val KEEP = "keep"; const val STOPPED = "stopped"
        private const val FINDING = "Finding where you are…"
    }
}

/** The old separate screens. Their names stay so nothing that points at them breaks. */
class RulesActivity : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); startActivity(Intent(this, MainActivity::class.java).putExtra("page", MainActivity.RULES)); finish() }
}
class SetupActivity : Activity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); startActivity(Intent(this, MainActivity::class.java)); finish() }
}
