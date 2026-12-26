package app.zone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Colours for one state. */
class Look(val page: Int, val dish: Int, val clear: Int, val rim: Int, val dot: Int, val text: Int, val soft: Int)

/** The petri dish: home in the centre, a clear ring round it, dots outside, and a marker for me. */
object Dish {
    val IN = Look(c("#E4E4E4"), c("#D6D6D6"), c("#EEEEEE"), c("#B4B4B4"), c("#A2A2A2"), c("#2E2E2E"), c("#5E5E5E"))
    val OUT = Look(c("#F3B6C4"), c("#EDA5B6"), c("#F8CDD7"), c("#D98BA0"), c("#C26C84"), c("#3A1020"), c("#6B2F43"))
    private fun c(s: String) = Color.parseColor(s)
    fun look(inside: Boolean) = if (inside) IN else OUT

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private const val CLEAR = 0.52f

    @Synchronized
    fun draw(g: Canvas, x: Float, y: Float, r: Float, k: Look, metres: Double?, marker: Boolean) {
        fun disc(px: Float, py: Float, pr: Float, colour: Int) { paint.style = Paint.Style.FILL; paint.color = colour; g.drawCircle(px, py, pr, paint) }
        disc(x, y, r, k.dish)
        paint.style = Paint.Style.STROKE; paint.color = k.rim; paint.strokeWidth = r * 0.012f
        g.drawCircle(x, y, r, paint)
        val random = Random(7) // the same dots every time
        var n = 0
        while (n < 90) {
            val dx = random.nextFloat() * 2 - 1; val dy = random.nextFloat() * 2 - 1
            val size = 0.012f + random.nextFloat() * 0.026f
            if (hypot(dx, dy) !in (CLEAR + size + 0.02f)..(0.95f - size)) continue
            disc(x + dx * r, y + dy * r, size * r, k.dot); n++
        }
        disc(x, y, r * CLEAR, k.clear)
        disc(x, y, r * 0.075f, k.soft)
        if (!marker || metres == null) return
        // Inside 200 m stays within the clear ring; further away moves out among the dots.
        val far = if (metres <= 200) metres / 200 * (CLEAR - 0.04) else CLEAR + 0.06 + min((metres - 200) / 3000, 1.0) * 0.34
        val a = -PI / 4
        val mx = x + (far * cos(a) * r).toFloat(); val my = y + (far * sin(a) * r).toFloat()
        disc(mx, my, r * 0.05f, k.page); disc(mx, my, r * 0.034f, k.text)
    }

    fun wallpaper(g: Canvas, w: Float, h: Float) {
        g.drawColor(IN.page)
        draw(g, w / 2, h / 2, w * 0.38f, IN, null, false)
    }
}

class DishView(context: Context) : View(context) {
    override fun onDraw(g: Canvas) {
        val s = Zone.state
        Dish.draw(g, width / 2f, height / 2f, min(width, height) / 2f * 0.98f, Dish.look(s.zone.inside), s.metres, true)
    }
    override fun onMeasure(w: Int, h: Int) {
        val side = min(MeasureSpec.getSize(w), (resources.displayMetrics.heightPixels * 0.5).toInt())
        setMeasuredDimension(MeasureSpec.getSize(w), side)
    }
}
