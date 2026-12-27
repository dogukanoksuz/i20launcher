package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.roundToInt

/** Yay şeklinde GPS hız göstergesi. Sınır ayarlıysa yayın üstünde işaretlenir, aşılınca renk değişir. */
@SuppressLint("ViewConstructor")
class SpeedView(c: Context, private val p: Palette) : View(c) {
    private var now = 0f
    private val u = resources.displayMetrics.density
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 11 * u }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts[700]; textSize = 74 * u; textAlign = Paint.Align.CENTER; letterSpacing = -.03f }
    private val note = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts[600]; textSize = 19 * u; textAlign = Paint.Align.CENTER }
    private val box = RectF()

    private val glide = Glide(this)
    private var goal = 0f
    fun set(v: Float) {
        if (v == goal) return
        goal = v; val from = now; glide.run(700) { now = from + (v - from) * it; invalidate() }
    }

    override fun onDraw(g: Canvas) {
        val m = 10 * u; box.set(m, m, width - m, width - m)
        val cx = width / 2f; val top = 180f
        val over = Prefs.limit in 1 until now.roundToInt()
        arc.shader = null; arc.color = p.text; arc.alpha = 34
        g.drawArc(box, 150f, 240f, false, arc)
        val sweep = 240f * (now / top).coerceIn(0f, 1f)
        if (sweep > 1f) {
            arc.alpha = 255
            if (over) arc.color = p.alert
            else arc.shader = SweepGradient(cx, cx, intArrayOf(p.accent[0], p.accent[1], p.accent[0]), floatArrayOf(0f, .67f, 1f)).apply { setLocalMatrix(Matrix().apply { setRotate(140f, cx, cx) }) }
            g.drawArc(box, 150f, sweep, false, arc)
        }
        if (Prefs.limit > 0) {
            arc.shader = null; arc.color = p.alert; arc.alpha = 255
            g.drawArc(box, 150f + 240f * Prefs.limit / top - .6f, 1.2f, false, arc)
        }
        num.color = if (over) p.alert else p.text; g.drawText(now.roundToInt().toString(), cx, cx + 25 * u, num)
        note.color = if (over) p.alert else p.dim; g.drawText(if (over) "sınır ${Prefs.limit}" else "km/sa", cx, cx + 58 * u, note)
    }
}
