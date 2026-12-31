package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.view.View
import java.util.concurrent.Executors

/** Araç resimleri (assets/foto_*, tools/foto ile hazırlanır). Yapay zekâyla üretilmiş araç fotoğraflarından kesilir. Dururkenki resmin zemini saydamdır; farı sönük ve yanık halleri vardır. */
object Photos {
    /** [plate] plakanın köşeleri (sol üst, sağ üst, sağ alt, sol alt), [lamps] selektör için far yerleri ve yarıçapları. */
    class Shot(val file: String, val plate: FloatArray, val lamps: FloatArray)
    /** Dururken: önden */
    val PARK = Shot("park", floatArrayOf(.76027f, .65065f, .91426f, .62558f, .91426f, .67184f, .76049f, .70130f), floatArrayOf(.5398f, .5586f, 210f, .9501f, .5263f, 110f))
    /** Sürerken: arkadan, yolda; sahne tools/foto/yol.swift ile çizilir ve paneli tümüyle kaplar */
    val DRIVE = Shot("surus", floatArrayOf(.43512f, .75469f, .56488f, .75469f, .56488f, .77192f, .43512f, .77192f), floatArrayOf())
    private fun path(s: Shot, lit: Boolean) = "foto_${s.file}${if (lit) "_far" else ""}.png"

    // Ana ekran ve bağlanma örtüsü aynı resmi paylaşır. İki görünümün far sönük ve yanık halleri tutulur.
    private val cache = object : LinkedHashMap<String, Bitmap>(4, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > 4 }
    fun load(s: Shot, lit: Boolean): Bitmap = path(s, lit).let { p -> synchronized(cache) { cache.getOrPut(p) { decode(p) } } }
    private fun decode(p: String) = App.instance.assets.open(p).use { BitmapFactory.decodeStream(it)!! }
    private val io = Executors.newSingleThreadExecutor()
    /** Far yanınca beklemesin diye diğer hali de hazırlar. */
    fun warm(s: Shot, lit: Boolean) = io.execute { try { load(s, lit) } catch (_: Exception) {} }
}

/** Araç resmini gösterir, plakayı üstüne yazar. Durağandır: değişiklik yoksa hiç çizilmez. */
@SuppressLint("ViewConstructor")
class PhotoView(c: Context) : View(c) {
    private var shot: Photos.Shot? = null
    private var lit = false
    private var now: Bitmap? = null
    private var old: Bitmap? = null
    private var mix = 1f
    private val glide = Glide(this)
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD); textSize = 200f; textAlign = Paint.Align.CENTER }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val m = Matrix(); private val plateM = Matrix()

    var plate = ""
        set(v) { if (v != field) { field = v; invalidate() } }
    /** Bağlanırken selektör atar. */
    var flashing = false
        set(v) { if (v != field) { field = v; t0 = android.view.animation.AnimationUtils.currentAnimationTimeMillis(); invalidate() } }
    private var t0 = 0L

    fun show(s: Photos.Shot, lit: Boolean) {
        if (s === shot && lit == this.lit) return
        val next = try { Photos.load(s, lit) } catch (e: Exception) { ZLink.note("Araç resmi açılamadı: ${e.message}"); return }
        shot = s; this.lit = lit; old = now; now = next; fit()
        if (old == null || !isAttachedToWindow) { old = null; glide.run(1) {}; mix = 1f } else glide.run(450, { old = null; invalidate() }) { mix = it; invalidate() }
        Photos.warm(s, !lit); invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = fit()
    private fun fit() {
        val b = now ?: return; if (width == 0) return
        m.setScale(width / b.width.toFloat(), height / b.height.toFloat())
        // 1040x220'lik düz plakayı fotoğraftaki dörtgene oturtur
        val q = FloatArray(8) { (shot?.plate ?: return)[it] * if (it % 2 == 0) b.width else b.height }
        plateM.setPolyToPoly(floatArrayOf(0f, 0f, 1040f, 0f, 1040f, 220f, 0f, 220f), 0, q, 0, 4); plateM.postConcat(m)
    }

    override fun onDraw(g: Canvas) {
        val b = now ?: return
        old?.let { pic.alpha = ((1 - mix) * 255).toInt(); g.drawBitmap(it, m, pic) }
        pic.alpha = (mix * 255).toInt(); g.drawBitmap(b, m, pic)
        if (plate.isNotBlank()) {
            g.save(); g.concat(plateM)
            ink.color = 0xFF0C0C0D.toInt(); ink.textScaleX = 1f
            ink.textScaleX = (840f / ink.measureText(plate)).coerceAtMost(1.25f)
            g.drawText(plate, 565f, 182f, ink); g.restore()
        }
        if (!flashing) return
        val s = (android.view.animation.AnimationUtils.currentAnimationTimeMillis() - t0) / 1000f % 2.4f
        val on = maxOf(pulse(s, .9f, 1.08f), pulse(s, 1.26f, 1.50f))
        if (on > 0f) shot?.lamps?.let { l -> for (i in l.indices step 3) lamp(g, b, l[i], l[i + 1], l[i + 2], if (i == 0) on else on * .75f) }
        // Çakmalar arasında boşuna çizme
        if (s in .8f..1.6f) postInvalidateOnAnimation() else postInvalidateDelayed((((.8f - s + 2.4f) % 2.4f) * 1000).toLong() + 8)
    }
    private fun pulse(s: Float, a: Float, b: Float) = ((minOf(s - a, b - s) + .05f) / .05f).coerceIn(0f, 1f)
    private fun lamp(g: Canvas, b: Bitmap, x: Float, y: Float, r: Float, k: Float) {
        g.save(); g.concat(m); val cx = x * b.width; val cy = y * b.height; val rr = r * b.width / 1280f
        glow.shader = RadialGradient(cx, cy, rr, intArrayOf(Color.argb((255 * k).toInt(), 255, 252, 244), Color.argb((90 * k).toInt(), 255, 248, 232), 0), floatArrayOf(0f, .22f, 1f), Shader.TileMode.CLAMP)
        g.drawCircle(cx, cy, rr, glow); g.restore()
    }
}
