package com.i20.launcher

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import kotlin.math.min
import kotlin.math.roundToInt

class App : Application() {
    companion object {
        lateinit var instance: App; private set
        /** Teyp yeni açıldı ya da uyandı: ana ekran açılış animasyonunu bir kez oynatır. */
        var woke = true
        private const val REST = 2 * 60 * 60 * 1000L
    }
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val rest = object : Runnable {
        override fun run() {
            // Toast, CarPlay açıkken de üstte görünür.
            if (Prefs.rest) android.widget.Toast.makeText(this@App, "2 saat oldu. Kısa bir mola iyi gelir.", android.widget.Toast.LENGTH_LONG).show()
            main.postDelayed(this, REST)
        }
    }
    fun wake() { woke = true; main.removeCallbacks(rest); main.postDelayed(rest, REST) }
    fun sleep() = main.removeCallbacks(rest)

    override fun onCreate() {
        super.onCreate()
        instance = this;
        Prefs.init(this)
        ZLink.init(this)
        // Ağır işler arka planda; ekran bunları beklemeden açılır
        Meshes.preload(this); Apps.load()
        kotlin.concurrent.thread { for (w in intArrayOf(700, 600, 500)) Fonts[w] }
        main.postDelayed(::unit, 3000) // ekran açılmadan başlatıldıysa
        wake()
    }
    private var unitOn = false
    /** Teyp servisine bağlanmak ana iş parçacığını tutar; ilk görüntüden sonra yapılır. */
    fun unit() { if (!unitOn) { unitOn = true; Tw.init(this) } }
}

/** Tasarım 1280x720 birim üzerinden; teybin dpi ayarı ne olursa olsun ekrana aynı oranda oturur. */
fun designContext(base: Context): Context {
    // Activity context bu aşamada hazır değil, uygulamanınki kullanılır.
    val m = App.instance.getSystemService(android.hardware.display.DisplayManager::class.java)
        .getDisplay(android.view.Display.DEFAULT_DISPLAY)
        .let { d -> android.util.DisplayMetrics().also { @Suppress("DEPRECATION") d.getRealMetrics(it) } }
    val w = maxOf(m.widthPixels, m.heightPixels); val h = min(m.widthPixels, m.heightPixels)
    val c = Configuration(base.resources.configuration)
    c.densityDpi = (160 * min(w / 1280f, h / 720f)).roundToInt().coerceAtLeast(80)
    c.fontScale = 1f
    return base.createConfigurationContext(c)
}

/** Tek yazı tipi, değişken kalınlık (assets/inter.ttf, OFL). */
object Fonts {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, android.graphics.Typeface>()
    operator fun get(w: Int) = cache.getOrPut(w) {
        android.graphics.Typeface.Builder(App.instance.assets, "inter.ttf").setFontVariationSettings("'wght' $w, 'opsz' 32").setWeight(w).build()
    }
}

class Palette(val night: Boolean) {
    companion object {
        val accents = listOf("Gün batımı" to intArrayOf(0xFFFFA26B.toInt(), 0xFFFF6F52.toInt()), "Buz" to intArrayOf(0xFFC3E2FF.toInt(), 0xFF82BCF7.toInt()),
            "Nane" to intArrayOf(0xFFB4F0CF.toInt(), 0xFF67D3A0.toInt()), "Beyaz" to intArrayOf(0xFFFFFFFF.toInt(), 0xFFDDE2EA.toInt()))
    }
    val accent = accents[Prefs.accent.coerceIn(accents.indices)].second
    val onAccent = 0xFF1B100C.toInt()
    val text = if (night) 0xFFF6F5F8.toInt() else 0xFF10161D.toInt()
    val dim = if (night) 0xFFBBBED0.toInt() else 0xFF394651.toInt()
    val alert = if (night) 0xFFFF9385.toInt() else 0xFF9E1C14.toInt()
    val solid = if (night) intArrayOf(0xFF12152A.toInt(), 0xFF090B14.toInt()) else intArrayOf(0xFFE3EAF0.toInt(), 0xFFCDD7DF.toInt())
    private val glass = if (night) intArrayOf(0x9E1E2238.toInt(), 0xB80D0F1C.toInt()) else intArrayOf(0xC7FFFFFF.toInt(), 0x9EFFFFFF.toInt())
    private val edge = if (night) 0x24FFFFFF else 0x99FFFFFF.toInt()
    val tile = if (night) 0x17FFFFFF else 0x14101C28

    private fun ripple(g: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(if (night) 0x33FFFFFF else 0x22000000), g, g)
    /** Büyük yüzeyler: yarı saydam, ince ışıklı kenar. */
    fun glass(c: Context, r: Int) = ripple(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, glass).apply { cornerRadius = c.dp(r).toFloat(); setStroke(c.dp(1), edge) })
    fun tile(c: Context, r: Int, color: Int = tile) = ripple(GradientDrawable().apply { setColor(color); cornerRadius = c.dp(r).toFloat() })
    fun accent(c: Context, r: Int) = ripple(GradientDrawable(GradientDrawable.Orientation.TL_BR, accent).apply { cornerRadius = c.dp(r).toFloat() })
    fun page() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, solid)
}

fun Context.label(size: Float, color: Int, weight: Int = 500, t: CharSequence = "") = android.widget.TextView(this).apply {
    text = t; textSize = size; setTextColor(color); typeface = Fonts[weight]; includeFontPadding = false
    maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
}

/** Basınca hafifçe küçülür. */
@android.annotation.SuppressLint("ClickableViewAccessibility")
fun View.tap(f: () -> Unit) {
    setOnClickListener { f() }
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            0 -> v.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start()
            1, 3 -> v.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
        }; false
    }
}

/** Teypte sistem animasyonları kapalı (ölçek 0) olduğu için geçişleri kendimiz yürütürüz. k: 0..1, yavaşlayarak. */
class Glide(private val v: View) {
    private var id = 0
    fun run(ms: Int, end: () -> Unit = {}, f: (Float) -> Unit) {
        val me = ++id; var t0 = 0L
        fun step() {
            if (me != id) return
            val now = android.view.animation.AnimationUtils.currentAnimationTimeMillis(); if (t0 == 0L) t0 = now
            val x = ((now - t0).toFloat() / ms).coerceIn(0f, 1f); f(1f - (1f - x) * (1f - x) * (1f - x))
            if (x < 1f) v.postOnAnimation(::step) else end()
        }
        step()
    }
}

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

fun Activity.immersive() {
    if (android.os.Build.VERSION.SDK_INT >= 30) {
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.apply {
            hide(WindowInsets.Type.systemBars())
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    } else @Suppress("DEPRECATION") {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
}
