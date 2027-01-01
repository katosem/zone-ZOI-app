package app.zone

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

// The pieces every page is made of. Zone Easy uses this file too, on Android 8 and up, so newer features are checked for.

/** One thing in a list. [state] is the switch position, or whether a step is done. */
data class Item(val id: String, val kind: Kind, val name: String, val sub: String = "", val state: Int = OFF, val action: String = "", val tap: (() -> Unit)? = null) {
    enum class Kind { TITLE, LEAD, HEAD, NOTE, SWITCH, ACTION, STEP, BUTTON }
    companion object { const val OFF = 0; const val ON = 1; const val WAITING = 2 }
}

fun View.isA(name: String, more: (AccessibilityNodeInfo) -> Unit = {}) {
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(v: View, i: AccessibilityNodeInfo) { super.onInitializeAccessibilityNodeInfo(v, i); i.className = "android.widget.$name"; more(i) }
    }
}
fun pill(v: TextView, t: Tone) { v.background = GradientDrawable().apply { cornerRadius = 28 * v.resources.displayMetrics.density; setColor(t.ink) }; v.setTextColor(t.onInk) }
fun Context.pillButton(s: String) = label(17f, true).apply {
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
            val v = c.label(size, bold, line, spacing).apply { if (centre) gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(top), 0, dp(bottom)); if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = head; layoutParams = LinearLayout.LayoutParams(-1, -2) }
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
        if (Build.VERSION.SDK_INT >= 28) v.isScreenReaderFocusable = true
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
            if (Build.VERSION.SDK_INT >= 30) v.stateDescription = when { toggle != null -> when (x.state) { Item.WAITING -> "Waiting"; Item.ON -> "On"; else -> "Off" }; tick != null -> if (x.state == Item.ON) "Done" else "Not done"; else -> null }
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
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = (44 * dp).toInt(); clipChildren = false; if (Build.VERSION.SDK_INT >= 28) isScreenReaderFocusable = true
            addView(n, LinearLayout.LayoutParams(0, -2, 1f)); addView(values[i], LinearLayout.LayoutParams(-2, -2).apply { marginStart = (12 * dp).toInt() })
        }) }
    }
    val button = c.pillButton("Change a rule").apply { setOnClickListener { rules() } }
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
