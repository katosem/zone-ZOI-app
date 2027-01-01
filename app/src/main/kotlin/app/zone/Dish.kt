package app.zone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Build
import android.os.SystemClock
import android.view.View
import androidx.annotation.RequiresApi
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The petri dish: home in the centre, a clear ring round it and colonies outside. */
object Dish {
    /** [h] is 0 out and 1 at home, [grow] opens the dish, [night] is dark mode. */
    const val SHADER = """
uniform float2 centre; uniform float unit, h, night, grow, spin, time;
uniform float3 agar, bead, spark;
const float N = 8.8;
float2 hash(float2 p){ float3 q = fract(float3(p.xyx) * float3(.1031, .1030, .0973)); q += dot(q, q.yzx + 33.33); return fract((q.xx + q.yz) * q.zy); }
float4 over(float4 c, float3 rgb, float a){ return float4(rgb * a, a) + c * (1. - a); }
half4 main(float2 xy){
  // y points down here and up in the design, so it is turned round.
  float2 p = float2(xy.x - centre.x, centre.y - xy.y) / unit;
  float px = 1.2 / unit, r = length(p), free = 1. - h;
  float4 c = float4(0.);
  float3 grey = mix(float3(.775, .77, .785), float3(.235, .23, .245), night);
  float wave = h * 1.75 - .30;
  float dry = max(1. - smoothstep(wave - .38, wave + .12, r), smoothstep(.97, 1., h));
  float3 gel = mix(agar, grey, dry);
  float D = 1.06 * grow;
  c = over(c, mix(gel, float3(1. - night), .30), 1. - smoothstep(D - px, D + px, r));
  float A = 1.01 * grow;
  float R = mix(.38, .72, h) * grow;
  float ring = smoothstep(R - .012, R + .012, r);
  float3 col = mix(mix(gel, float3(1.), mix(mix(.76, .62, dry), mix(.30, .10, dry), night)), gel, ring);
  float sn = sin(spin), cs = cos(spin);
  float2 q = float2(cs * p.x - sn * p.y, sn * p.x + cs * p.y), g = floor(q * N);
  float open = grow * 1.5 - .25;
  for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
    float2 id = g + float2(float(i), float(j)), k = hash(id + 7.), k2 = hash(id + 41.);
    float2 at = (id + .5 + (k - .5) * .5) / N;
    at += free * .010 * float2(sin(time * .8 + k.x * 6.28), cos(time * .7 + k.y * 6.28));
    float away = length(at);
    float alive = smoothstep(R + .04 + k2.x * .08, R + .15 + k2.x * .10, away) * (1. - smoothstep(.90, .94, away));
    alive *= smoothstep(away + k2.x * .10, away + .22 + k2.x * .10, open);
    float size = (.14 + .25 * k2.y) / N * alive;
    if (size < .002) continue;
    float3 b = mix(k.y > .84 ? spark : bead, mix(float3(.66, .655, .675), float3(.38, .375, .39), night), dry);
    col = mix(col, b, 1. - smoothstep(size - px, size + px, length(q - at)));
  }
  float H = .225 * smoothstep(0., .35, grow);
  col = mix(col, float3(mix(1., .93, night)), 1. - smoothstep(H - px, H + px, r));
  c = over(c, col, 1. - smoothstep(A - px, A + px, r));
  return half4(c);
}"""
    val AGAR = floatArrayOf(.90f, .24f, .40f)
    val BEAD = floatArrayOf(1f, .84f, .87f)
    val SPARK = floatArrayOf(1f, .76f, .28f)

    // ---- The still grey wallpaper. The same dish at home, drawn with plain circles because it is painted onto a bitmap.
    class Colony(val x: Float, val y: Float, val r: Float)
    const val N = 8.8f
    private fun fract(v: Float) = v - floor(v)
    private fun hash(x: Float, y: Float): Pair<Float, Float> {
        var a = fract(x * .1031f); var b = fract(y * .1030f); var c = fract(x * .0973f)
        val d = a * (b + 33.33f) + b * (c + 33.33f) + c * (a + 33.33f)
        a += d; b += d; c += d
        return fract((a + b) * c) to fract((a + c) * b)
    }
    fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** Where every colony sits once the dish has settled at home. The dish has radius 1 and y points up. */
    fun colonies(): List<Colony> = buildList {
        for (j in -11..10) for (i in -11..10) {
            val k = hash(i + 7f, j + 7f); val k2 = hash(i + 41f, j + 41f)
            val x = (i + .5f + (k.first - .5f) * .5f) / N; val y = (j + .5f + (k.second - .5f) * .5f) / N
            val away = hypot(x, y)
            val alive = step(.76f + k2.first * .08f, .87f + k2.first * .10f, away) * (1 - step(.90f, .94f, away)) *
                step(away + k2.first * .10f, away + .22f + k2.first * .10f, 1.25f)
            val size = (.14f + .25f * k2.second) / N * alive
            if (size >= .002f) add(Colony(x, y, size))
        }
    }

    /** Every spot a colony could grow, with the four numbers that make it different from its neighbours. */
    class Seed(val x: Float, val y: Float, val k: Float, val ky: Float, val k2: Float, val k2y: Float)
    fun seeds(): List<Seed> = buildList {
        for (j in -11..10) for (i in -11..10) {
            val k = hash(i + 7f, j + 7f); val k2 = hash(i + 41f, j + 41f)
            val x = (i + .5f + (k.first - .5f) * .5f) / N; val y = (j + .5f + (k.second - .5f) * .5f) / N
            if (hypot(x, y) < .96f) add(Seed(x, y, k.first, k.second, k2.first, k2.second))
        }
    }

    fun wallpaper(g: Canvas, w: Float, h: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val x = w / 2; val y = h / 2; val u = min(w, h) * .38f / 1.06f
        fun disc(px: Float, py: Float, r: Float, red: Float, green: Float, blue: Float) { paint.color = Color.rgb(red, green, blue); g.drawCircle(px, py, r, paint) }
        g.drawColor(Tone.HOME_PAGE)
        disc(x, y, u * 1.06f, .8425f, .839f, .8495f)
        disc(x, y, u * 1.01f, .775f, .77f, .785f)
        for (c in colonies()) disc(x + c.x * u, y - c.y * u, c.r * u, .66f, .655f, .675f)
        disc(x, y, u * .72f, .9145f, .9126f, .9183f)
        disc(x, y, u * .225f, 1f, 1f, 1f)
    }
}

private interface Painter { fun draw(c: Canvas, x: Float, y: Float, u: Float, h: Float, night: Float, grow: Float, spin: Float, time: Float) }

@RequiresApi(33)
private class ShaderPainter : Painter {
    private val shader = RuntimeShader(Dish.SHADER)
    private val paint = Paint().apply { shader = this@ShaderPainter.shader }
    override fun draw(c: Canvas, x: Float, y: Float, u: Float, h: Float, night: Float, grow: Float, spin: Float, time: Float) {
        shader.setFloatUniform("centre", x, y); shader.setFloatUniform("unit", u)
        shader.setFloatUniform("h", h); shader.setFloatUniform("night", night); shader.setFloatUniform("grow", grow)
        shader.setFloatUniform("spin", spin); shader.setFloatUniform("time", time)
        shader.setFloatUniform("agar", Dish.AGAR); shader.setFloatUniform("bead", Dish.BEAD); shader.setFloatUniform("spark", Dish.SPARK)
        c.drawCircle(x, y, u * 1.08f, paint)
    }
}

/** The same dish from plain circles, for phones before Android 13. The numbers are the shader's. */
private class CirclePainter : Painter {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seeds = Dish.seeds()
    private val stops = FloatArray(13) { it / 12f }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun mix(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { mix(a[it], b[it], t) }
    private fun grey(a: Float, b: Float, c: Float) = floatArrayOf(a, b, c)
    private fun rgb(c: FloatArray) = Color.rgb((c[0] * 255 + .5f).toInt(), (c[1] * 255 + .5f).toInt(), (c[2] * 255 + .5f).toInt())

    override fun draw(c: Canvas, x: Float, y: Float, u: Float, h: Float, night: Float, grow: Float, spin: Float, time: Float) {
        val free = 1 - h; val wave = h * 1.75f - .30f
        fun dry(r: Float) = max(1 - Dish.step(wave - .38f, wave + .12f, r), Dish.step(.97f, 1f, h))
        val still = mix(grey(.775f, .77f, .785f), grey(.235f, .23f, .245f), night)
        fun gel(r: Float) = mix(Dish.AGAR, still, dry(r))
        /** A disc whose colour can change from the centre outwards. */
        fun disc(size: Float, colour: (Float) -> FloatArray) {
            if (h == 0f || h == 1f) p.color = rgb(colour(0f))
            else { p.color = Color.BLACK; p.shader = RadialGradient(x, y, size * u, IntArray(stops.size) { rgb(colour(stops[it] * size)) }, stops, Shader.TileMode.CLAMP) }
            c.drawCircle(x, y, size * u, p); p.shader = null
        }
        if (grow < .01f) return
        disc(1.06f * grow) { mix(gel(it), grey(1 - night, 1 - night, 1 - night), .30f) }
        disc(1.01f * grow, ::gel)
        val ring = mix(.38f, .72f, h) * grow; val open = grow * 1.5f - .25f; val sn = sin(spin); val cs = cos(spin)
        val dot = mix(grey(.66f, .655f, .675f), grey(.38f, .375f, .39f), night)
        disc(ring) { r -> val d = dry(r); mix(gel(r), grey(1f, 1f, 1f), mix(mix(.76f, .62f, d), mix(.30f, .10f, d), night)) }
        for (s in seeds) {
            val qx = s.x + free * .010f * sin(time * .8f + s.k * 6.28f); val qy = s.y + free * .010f * cos(time * .7f + s.ky * 6.28f); val away = hypot(qx, qy)
            val alive = Dish.step(ring + .04f + s.k2 * .08f, ring + .15f + s.k2 * .10f, away) * (1 - Dish.step(.90f, .94f, away)) * Dish.step(away + s.k2 * .10f, away + .22f + s.k2 * .10f, open)
            val size = (.14f + .25f * s.k2y) / Dish.N * alive
            if (size < .002f) continue
            p.color = rgb(mix(if (s.ky > .84f) Dish.SPARK else Dish.BEAD, dot, dry(away)))
            c.drawCircle(x + (cs * qx + sn * qy) * u, y - (cs * qy - sn * qx) * u, size * u, p)
        }
        p.color = rgb(mix(grey(1f, 1f, 1f), grey(.93f, .93f, .93f), night)); c.drawCircle(x, y, .225f * Dish.step(0f, .35f, grow) * u, p)
    }
}

/**
 * Draws the dish and moves it. Every movement is a heavy spring with no bounce. At home nothing is drawn once it has
 * settled; out, the colonies drift slowly for as long as the app is on screen.
 */
class DishView(context: Context) : View(context) {
    private val painter: Painter = if (Build.VERSION.SDK_INT >= 33) ShaderPainter() else CirclePainter()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Fonts.semibold(context) }
    private val dp = resources.displayMetrics.density

    var home = false; private set
    private var dark = false
    private var growGoal = 0f
    private var h = 0f; private var hv = 0f
    private var g = 0f; private var gv = 0f
    private var n = 0f
    private var kick = 0f
    private var spin = 0f
    private var last = 0L
    private var rate = 1f

    /** Where the dish sits, in pixels. [full] is its size on the main screen, which the labels are sized for. */
    var cx = 0f; var cy = 0f; var unit = 1f; var full = 1f
    var labels = 1f
    var tone = Tone.of(dark = false, home = false)
    /** False while the app is off screen: nothing is drawn or scheduled. */
    var awake = false
        set(v) { field = v; last = 0; removeCallbacks(again); if (v) invalidate() }
    private val again = Runnable { invalidate() }

    fun aim(home: Boolean, dark: Boolean, grow: Float) {
        if (home == this.home && dark == this.dark && grow == growGoal) return
        this.home = home; this.dark = dark; growGoal = grow; invalidate()
    }
    /** Starts from nothing, in the colours of [home]. [quick] opens in about half a second. */
    fun restart(home: Boolean, dark: Boolean, quick: Boolean) {
        this.home = home; this.dark = dark; h = if (home) 1f else 0f; hv = 0f; g = 0f; gv = 0f; growGoal = 0f; n = if (dark) 1f else 0f
        rate = if (quick) 3.5f else 1f; invalidate()
    }
    fun settle() { h = if (home) 1f else 0f; hv = 0f; g = growGoal; gv = 0f; n = if (dark) 1f else 0f; kick = 0f; invalidate() }
    fun pulse() { if (!Motion.calm) { kick = 1f; invalidate() } }

    /** Moves everything on by one frame. True while something is still moving. */
    private fun move(): Boolean {
        val now = SystemClock.uptimeMillis()
        val dt = if (last == 0L) .016f else min((now - last) / 1000f, .05f)
        last = now
        val hGoal = if (home) 1f else 0f; val nGoal = if (dark) 1f else 0f
        if (Motion.calm) { h = hGoal; g = growGoal; n = nGoal; hv = 0f; gv = 0f; kick = 0f; return false }
        kick *= exp(-dt * 2.6f); if (kick < .004f) kick = 0f
        if (growGoal == 0f) { g = 0f; gv = 0f }
        repeat(8) {
            val s = dt / 8
            hv += ((hGoal - h) * 12.5f - hv * 7.07f) * s; h += hv * s
            val f = s * rate
            gv += ((growGoal - g) * 12.5f - gv * 7.07f) * f; g += gv * f
        }
        spin += dt * .045f * (1 - h.coerceIn(0f, 1f))
        n += (nGoal - n) * (1 - exp(-dt * 4)); if (abs(nGoal - n) < .002f) n = nGoal
        val growing = abs(growGoal - g) + abs(gv) > .0008f
        if (!growing) { g = growGoal; gv = 0f; rate = 1f }
        val turning = abs(hGoal - h) + abs(hv) > .0008f
        if (!turning) { h = hGoal; hv = 0f }
        return kick > 0 || n != nGoal || growing || turning
    }

    override fun onDraw(c: Canvas) {
        if (!awake) return
        val moving = move()
        val u = unit * (1 - .13f * if (kick > 0) sin((1 - kick) * PI.toFloat()) else 0f)
        val hh = h.coerceIn(0f, 1f); val gg = g.coerceIn(0f, 1f)
        if (gg > 0) {
            painter.draw(c, cx, cy, u, hh, n, gg, spin, if (Motion.calm) 0f else (SystemClock.uptimeMillis() % 1_000_000) / 1000f)
        }
        if (labels > 0) label(c, hh, gg)
        if (moving) postInvalidateOnAnimation()
        // The drift is slow enough that 30 frames a second looks the same as 120 and uses far less battery.
        else if (!home && !Motion.calm) { removeCallbacks(again); postDelayed(again, 30) }
        else last = 0
    }

    private fun smooth(v: Float) = v.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    private fun write(c: Canvas, s: String, x: Float, y: Float, size: Float, colour: Int, alpha: Float) {
        ink.textSize = size; ink.color = colour; ink.alpha = (alpha * 255).toInt()
        c.drawText(s, x, y - (ink.ascent() + ink.descent()) / 2, ink)
    }
    private fun label(c: Canvas, h: Float, g: Float) {
        val z = unit / full
        val o = ((g - .15f) / .3f).coerceIn(0f, 1f)
        if (o > 0) write(c, "Home", cx, cy, 14 * dp * z * (.8f + .2f * o), Tone.INK, o * labels)
        // "You" curves in from the colonies to a spot above home.
        val f = smooth(h); val a = .66f + (PI.toFloat() / 2 - .66f) * f; val d = .76f - .29f * f; val e = smooth((g - .72f) / .26f)
        if (e <= 0) return
        val x = cx + cos(a) * d * unit; val y = cy - sin(a) * d * unit; val s = dp * z * (.6f + .4f * e)
        ink.color = tone.ink; ink.alpha = (e * labels * 255).toInt()
        c.drawRoundRect(x - 22 * s, y - 13 * s, x + 22 * s, y + 13 * s, 13 * s, 13 * s, ink)
        write(c, "You", x, y, 13 * s, tone.onInk, e * labels)
    }
}

object Fonts {
    private var bold: Typeface? = null
    private var plain: Typeface? = null
    private fun make(c: Context, weight: Int): Typeface = if (Build.VERSION.SDK_INT >= 29) Typeface.CustomFallbackBuilder(FontFamily.Builder(
        Font.Builder(c.resources, R.font.hanken_grotesk).setFontVariationSettings("'wght' $weight").setWeight(weight).build()).build())
        .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)).setSystemFallback("sans-serif").build() else old(c, weight)
    /** Android 8 and 9 can only set the weight of a font that is in a file. */
    private fun old(c: Context, weight: Int): Typeface {
        val f = File(c.cacheDir, "font.ttf")
        if (!f.exists()) c.resources.openRawResource(R.font.hanken_grotesk).use { i -> f.outputStream().use { i.copyTo(it) } }
        return Typeface.Builder(f).setFontVariationSettings("'wght' $weight").setWeight(weight).setFallback("sans-serif").build() ?: Typeface.DEFAULT
    }
    fun semibold(c: Context): Typeface = bold ?: make(c, 600).also { bold = it }
    fun regular(c: Context): Typeface = plain ?: make(c, 400).also { plain = it }
}
