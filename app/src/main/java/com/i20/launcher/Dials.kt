package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.roundToInt

/** GPS hızı. [bar]: ekranın üstündeki ince parçalı çizgi, değilse büyük rakam. Sınır aşılınca renk değişir. */
@SuppressLint("ViewConstructor")
class SpeedView(c: Context, private val p: Palette, private val bar: Boolean) : View(c) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var now = 0f
    private var goal: Float? = null
    private val u = resources.displayMetrics.density
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts[700]; letterSpacing = -.03f }
    private val note = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts[600] }
    private val glide = Glide(this)

    fun set(v: Float?) {
        if (v == goal) return
        goal = v; val from = now; val to = v ?: 0f
        if (from == to || !isAttachedToWindow) { glide.run(1) {}; now = to; invalidate() } else glide.run(700) { now = from + (to - from) * it; invalidate() }
    }

    override fun onDraw(g: Canvas) {
        val k = now.roundToInt(); val over = Prefs.limit in 1 until k; val h = height.toFloat()
        if (bar) { val n = 8; val sw = width.toFloat() / n
            for (i in 0 until n) { val part = (now / 200f * n - i).coerceIn(0f, 1f); val x = i * sw; val e = x + sw - 2 * u; val last = i >= n - 2
                fill.color = if (last) p.alert else p.text; fill.alpha = if (last) 90 else 45; g.drawRect(x, 0f, e, h, fill); fill.alpha = 255; if (part > 0f) g.drawRect(x, 0f, x + (e - x) * part, h, fill) }
            return }
        num.color = if (over) p.alert else if (goal == null) p.dim else p.text; note.color = if (over) p.alert else p.dim
        num.textSize = h * .80f; g.drawText("$k", 0f, h * .62f, num); note.textSize = h * .23f; g.drawText(if (over) "sınır ${Prefs.limit}" else "km/sa", 2 * u, h * .92f, note)
    }
}

/**
 * Ses ve parlaklık için kalın kaydırıcı. Dokunulan yere atlamaz: değer, parmak ne kadar kayarsa o kadar değişir.
 * Soldaki simgeye dokununca [icon] işi yapılır (seste sessize alma).
 */
@SuppressLint("ViewConstructor")
class Slide(c: Context, private val p: Palette, private val res: Int, private val name: String, private val top: () -> Int, private val get: () -> Int, private val set: (Int) -> Unit, private val icon: (() -> Unit)? = null, private val off: () -> Boolean = { false }) : View(c) {
    private val u = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts[700]; textAlign = Paint.Align.RIGHT }
    private val sign = c.getDrawable(res)!!.mutate(); private val shape = Path()
    private var x0 = 0f; private var from = 0; private var moved = false
    private var shown = -1f; private var goal = -1f; private val glide = Glide(this)
    var dragging = false; private set
    /** Parmak değdikçe çağrılır; ses penceresi açık kalsın diye. */
    var touched: () -> Unit = {}
    init { contentDescription = name; isClickable = true }

    fun update() {
        val k = get().toFloat() / top().coerceAtLeast(1); contentDescription = "$name ${get()}"
        if (goal < 0 || dragging) { glide.run(1) {}; goal = k; shown = k } else if (k != goal) { goal = k; val a = shown; glide.run(160) { shown = a + (k - a) * it; invalidate() } }
        invalidate()
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        touched()
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; from = get(); moved = false; dragging = true; parent.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> { if (!moved && abs(e.x - x0) > 8 * u) { moved = true; x0 = e.x }
                if (moved) { val v = (from + (e.x - x0) / width * top()).roundToInt().coerceIn(0, top()); if (v != get()) { set(v); update() } } }
            MotionEvent.ACTION_UP -> { if (!moved && x0 < height * 1.2f) icon?.invoke(); dragging = false; update() }
            MotionEvent.ACTION_CANCEL -> dragging = false
        }
        return true
    }
    override fun onDraw(g: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h * .28f; if (shown < 0) update()
        val x = (w * shown).coerceIn(0f, w); shape.rewind(); shape.addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW)
        g.save(); g.clipPath(shape); fill.shader = null; fill.color = p.tile; g.drawRect(0f, 0f, w, h, fill)
        fill.shader = LinearGradient(0f, 0f, w, 0f, p.accent[1], p.accent[0], Shader.TileMode.CLAMP); fill.alpha = if (off()) 90 else 255; g.drawRect(0f, 0f, x, h, fill); fill.shader = null
        if (x > 26 * u) { fill.color = -1; fill.alpha = 210; g.drawRoundRect(x - 11 * u, h * .28f, x - 7 * u, h * .72f, 2 * u, 2 * u, fill) }
        fill.alpha = 255; num.textSize = h * .42f; val s = (h * .46f).toInt(); val l = (h * .27f).toInt(); val t = ((h - s) / 2).toInt()
        for (part in 0..1) { g.save(); if (part == 0) g.clipRect(0f, 0f, x, h) else g.clipRect(x, 0f, w, h); val c = if (part == 0) -1 else p.text
            sign.setTint(c); sign.alpha = if (off()) 120 else 255; sign.setBounds(l, t, l + s, t + s); sign.draw(g); num.color = c; g.drawText(if (off()) "Sessiz" else "${get()}", w - h * .34f, h * .65f, num); g.restore() }
        g.restore()
    }
}

/** Aç kapa düğmesi. */
@SuppressLint("ViewConstructor")
class Toggle(c: Context, private val p: Palette, private val on: Boolean) : View(c) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(context.dp(58), context.dp(34))
    override fun onDraw(g: Canvas) { val h = height.toFloat(); val r = h / 2; fill.color = if (on) p.accent[1] else p.track; g.drawRoundRect(0f, 0f, width.toFloat(), h, r, r, fill); fill.color = -1; g.drawCircle(if (on) width - r else r, r, r * .76f, fill) }
}

/** Şarkının ilerleme çizgisi. Oturum destekliyorsa parmakla sarılır: dokunulan yere gider, bırakınca uygulanır. */
@SuppressLint("ViewConstructor")
class SeekLine(c: Context, private val p: Palette, private val seek: (Long) -> Unit) : View(c) {
    private val u = resources.displayMetrics.density; private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var pos = 0L; private var all = 0L; private var can = false; private var heldAt = 0L
    var dragging = false; private set
    /** Parmak kayarken gösterilecek süre */
    var moved: (Long) -> Unit = {}
    init { contentDescription = "Şarkının neresinde" }
    fun set(ms: Long, total: Long, seekable: Boolean) {
        all = total; can = seekable; if (dragging || android.os.SystemClock.elapsedRealtime() - heldAt < 700) return // oturum yeni yeri bildirene kadar geri zıplamasın
        pos = ms.coerceIn(0, total); invalidate()
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!can || all <= 0) return false
        if (e.actionMasked == MotionEvent.ACTION_CANCEL) { dragging = false; return true }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { dragging = true; parent.requestDisallowInterceptTouchEvent(true) }
        val r = 8 * u; pos = (((e.x - r) / (width - 2 * r)).coerceIn(0f, 1f) * all).toLong(); moved(pos); invalidate()
        if (e.actionMasked == MotionEvent.ACTION_UP) { dragging = false; heldAt = android.os.SystemClock.elapsedRealtime(); seek(pos) }
        return true
    }
    override fun onDraw(g: Canvas) {
        if (all <= 0) return
        val r = 8 * u; val y = height / 2f; val h = (if (dragging) 4f else 2.5f) * u; val x = r + (width - 2 * r) * (pos.toFloat() / all)
        fill.color = p.track; g.drawRoundRect(r, y - h, width - r, y + h, h, h, fill); fill.color = p.accent[0]; g.drawRoundRect(r, y - h, x, y + h, h, h, fill)
        if (can) { fill.color = -1; g.drawCircle(x, y, (if (dragging) 8f else 6f) * u, fill) }
    }
}
