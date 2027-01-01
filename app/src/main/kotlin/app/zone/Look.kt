package app.zone

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat

/** The colours for one state. */
class Tone(val page: Int, val ink: Int, val soft: Int, val onInk: Int, val accent: Int, val onAccent: Int, val track: Int) {
    /** Part of the way to [b]. The page changes more slowly than what is on it. */
    fun towards(b: Tone, slow: Float, fast: Float) = Tone(mix(page, b.page, slow), mix(ink, b.ink, fast), mix(soft, b.soft, fast),
        mix(onInk, b.onInk, fast), mix(accent, b.accent, fast), mix(onAccent, b.onAccent, fast), mix(track, b.track, fast))

    companion object {
        private fun c(s: String) = Color.parseColor(s)
        val INK = 0xFF1F1D20.toInt()
        val HOME_PAGE = 0xFFE6E5E8.toInt()
        private val RASPBERRY = 0xFFE63D66.toInt()
        fun of(dark: Boolean, home: Boolean) = if (dark) Tone(
            c(if (home) "#161617" else "#171216"), c("#F4F2F5"), c("#AAA5AE"), c("#1A181B"),
            if (home) c("#D9D6DC") else RASPBERRY, if (home) c("#1A181B") else Color.WHITE, c("#3A373D"),
        ) else Tone(
            if (home) HOME_PAGE else c("#F8F4F5"), INK, c("#5F5B61"), Color.WHITE,
            if (home) INK else RASPBERRY, Color.WHITE, c(if (home) "#C4C2C8" else "#DDD3D7"),
        )
        fun mix(a: Int, b: Int, t: Float): Int {
            fun one(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * t + .5f).toInt() shl s
            return one(24) or one(16) or one(8) or one(0)
        }
    }
}

object Motion {
    /** True when Android's animations are turned off. Everything then jumps to where it is going. */
    val calm get() = !ValueAnimator.areAnimatorsEnabled()
    val EASE = PathInterpolator(.22f, 1f, .36f, 1f)
    val SLOW = PathInterpolator(.4f, 0f, .2f, 1f)
    val CSS = PathInterpolator(.25f, .1f, .25f, 1f)

    /** Runs [f] from 0 to 1, evenly. The caller applies the curve. */
    fun run(ms: Long, delay: Long = 0, done: () -> Unit = {}, f: (Float) -> Unit): ValueAnimator? {
        if (calm) { f(1f); done(); return null }
        return ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms; startDelay = delay; interpolator = LinearInterpolator()
            addUpdateListener { f(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                var stopped = false
                override fun onAnimationCancel(a: Animator) { stopped = true }
                override fun onAnimationEnd(a: Animator) { if (!stopped) done() }
            })
            start()
        }
    }
    /** Android 12 and later. Before that, text only fades and moves. */
    fun blur(v: View, dp: Float) {
        // CSS gives the spread itself; Android turns a radius into one.
        val r = (dp * v.resources.displayMetrics.density - .5f) / .57735f
        if (Build.VERSION.SDK_INT >= 31) v.setRenderEffect(if (r > .5f) RenderEffect.createBlurEffect(r, r, Shader.TileMode.DECAL) else null)
    }
}

/** Brings one view into focus, or lets it go: opacity, blur and a small shift. */
class Focus(private val v: View, private val soft: Boolean = true, private val shift: Float = 10f) {
    private val dp = v.resources.displayMetrics.density
    private var a = 0f; private var y = 0f
    private var run: ValueAnimator? = null
    var shown = false; private set
    init { apply(0f, 0f); v.visibility = View.INVISIBLE }

    private fun apply(alpha: Float, move: Float) {
        a = alpha; y = move; v.alpha = alpha; v.translationY = move * dp
        if (soft) Motion.blur(v, 12 * (1 - alpha))
    }
    /** [from] is which side it comes from and goes to: 1 below, -1 above. */
    fun to(yes: Boolean, delay: Long = 0, from: Int = 1, speed: Float = 1f) {
        if (yes == shown) return
        shown = yes; run?.cancel()
        if (yes) { if (a == 0f) y = shift * from; v.visibility = View.VISIBLE }
        val a0 = a; val y0 = y; val a1 = if (yes) 1f else 0f; val y1 = if (yes) 0f else shift * from
        run = Motion.run((1300 / speed).toLong(), delay, { if (!yes) v.visibility = View.INVISIBLE }) { t ->
            apply(a0 + (a1 - a0) * Motion.EASE.getInterpolation(min1(t * 1300 / 1100)), y0 + (y1 - y0) * Motion.EASE.getInterpolation(t))
        }
    }
    /** Hides it at once, ready to come in again. */
    fun reset() { run?.cancel(); shown = false; apply(0f, 0f); v.visibility = View.INVISIBLE }
    private fun min1(t: Float) = if (t > 1) 1f else t
}

fun Context.label(size: Float, bold: Boolean, line: Float = 1.35f, spacing: Float = 0f) = TextView(this).apply {
    textSize = size; typeface = if (bold) Fonts.semibold(context) else Fonts.regular(context)
    includeFontPadding = false; letterSpacing = spacing; TextViewCompat.setLineHeight(this, TypedValue.COMPLEX_UNIT_SP, size * line)
}

/** One line of text that can turn into another: the old words blur away while the new ones come into focus. */
class Turning(c: Context, size: Float, bold: Boolean, line: Float = 1.3f, spacing: Float = 0f, private val where: Int = Gravity.CENTER) : FrameLayout(c) {
    private class Side(val v: TextView) { val focus = Focus(v) }
    private val sides = List(2) { Side(c.label(size, bold, line, spacing).also { v -> v.gravity = where; addView(v, LayoutParams(-2, -2, where)) }) }
    private var i = 0
    private var key: Any? = null
    val view get() = sides[i].v
    init { clipChildren = false; clipToPadding = false }

    fun put(s: String, newKey: Any?, show: Boolean, delay: Long, from: Int, speed: Float) {
        if (show && key != null && newKey != key && sides[i].focus.shown) { sides[i].focus.to(false, 0, from); i = 1 - i }
        if (show || key == null) { key = newKey; if (sides[i].v.text.toString() != s) sides[i].v.text = s }
        sides[i].focus.to(show, if (show) delay else 0, from, if (show) speed else speed * 4)
    }
    fun reset() { key = null; sides.forEach { it.focus.reset() } }
    fun colour(c: Int) = sides.forEach { it.v.setTextColor(c) }
}

/** A switch with a third position: halfway, for a change that is waiting. */
class Toggle(c: Context) : View(c) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var at = 0f; private var live = 0f; private var size = 1f
    private var goal = -1
    private var run: ValueAnimator? = null
    var tone: Tone = Tone.of(dark = false, home = false); set(v) { field = v; invalidate() }

    fun put(state: Int) {
        if (state == goal) return
        val first = goal == -1; goal = state; run?.cancel()
        val a0 = at; val l0 = live; val s0 = size
        val a1 = when (state) { Item.WAITING -> 12f; Item.ON -> 24f; else -> 0f }
        val l1 = if (state == Item.ON) 1f else 0f; val s1 = if (state == Item.WAITING) .7f else 1f
        val f = { t: Float -> val e = Motion.EASE.getInterpolation(t); val q = Motion.CSS.getInterpolation(minOf(t * 1.4f, 1f)); at = a0 + (a1 - a0) * e; size = s0 + (s1 - s0) * e; live = l0 + (l1 - l0) * q; invalidate() }
        if (first) f(1f) else run = Motion.run(700, f = f)
    }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((56 * dp).toInt(), (48 * dp).toInt())
    override fun onDraw(c: Canvas) {
        p.color = Tone.mix(tone.track, tone.accent, live)
        c.drawRoundRect(0f, 8 * dp, 56 * dp, 40 * dp, 16 * dp, 16 * dp, p)
        p.color = Tone.mix(Color.WHITE, tone.onAccent, live)
        c.drawCircle((16 + at) * dp, 24 * dp, 12 * dp * size, p)
    }
}

/** The mark beside a setup step. It fills in when the step is done. */
class Tick(c: Context) : View(c) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path().apply { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f) }
    private var fill = 0f
    private var goal: Boolean? = null
    private var run: ValueAnimator? = null
    var tone: Tone = Tone.of(dark = false, home = false); set(v) { field = v; invalidate() }

    fun put(done: Boolean) {
        if (done == goal) return
        val first = goal == null; goal = done; run?.cancel(); val a = fill; val b = if (done) 1f else 0f
        val f = { t: Float -> fill = a + (b - a) * Motion.EASE.getInterpolation(t); invalidate() }
        if (first) f(1f) else run = Motion.run(700, f = f)
    }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((30 * dp).toInt(), (30 * dp).toInt())
    override fun onDraw(c: Canvas) {
        c.scale(dp, dp); p.color = tone.track; c.drawCircle(15f, 15f, 15f, p)
        c.scale(fill, fill, 15f, 15f); p.color = tone.accent; c.drawCircle(15f, 15f, 15f, p)
        c.translate(7f, 7f); c.scale(16 / 24f, 16 / 24f); line.strokeWidth = 3f; line.color = tone.onAccent; c.drawPath(path, line)
    }
}

/** The sun and moon in the top corner. */
class ModeIcon(c: Context) : View(c) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.8f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun path(d: String) = androidx.core.graphics.PathParser.createPathFromPathData(d)
    private val moon = path("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z")
    private val sun = path("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 3v1.5M12 19.5V21M3 12h1.5M19.5 12H21M5.6 5.6l1.1 1.1M17.3 17.3l1.1 1.1M18.4 5.6l-1.1 1.1M6.7 17.3l-1.1 1.1")
    var dark = false; set(v) { field = v; contentDescription = if (v) "Switch to light mode" else "Switch to dark mode"; invalidate() }
    var tone: Tone = Tone.of(dark = false, home = false); set(v) { field = v; invalidate() }
    override fun onDraw(c: Canvas) {
        c.translate(width / 2f - 11 * dp, height / 2f - 11 * dp); c.scale(22 * dp / 24, 22 * dp / 24)
        p.color = tone.ink; c.drawPath(if (dark) sun else moon, p)
    }
}
