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
    fun wake() { woke = true; Car.driveFrom = android.os.SystemClock.elapsedRealtime(); Trip.reset(); timer() }
    private fun timer() { main.removeCallbacks(rest); main.postDelayed(rest, REST - (android.os.SystemClock.elapsedRealtime() - Car.driveFrom).coerceAtLeast(0) % REST) }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        Car.init(this); Look.check()
        ZLink.init(this)
        // Ağır işler arka planda; ekran bunları beklemeden açılır
        Apps.load()
        kotlin.concurrent.thread { for (w in intArrayOf(700, 600, 500)) Fonts[w] }
        main.postDelayed(::unit, 3000) // ekran açılmadan başlatıldıysa
        if (Car.resumed) { woke = false; timer() } else wake()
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

/** Inter, uygulamayla gelir (assets/inter.ttf, OFL, değişken kalınlık). */
object Fonts {
    private val cache = java.util.concurrent.ConcurrentHashMap<Int, android.graphics.Typeface>()
    operator fun get(w: Int): android.graphics.Typeface = cache.getOrPut(w) { android.graphics.Typeface.Builder(App.instance.assets, "inter.ttf").setFontVariationSettings("'wght' $w, 'opsz' 32").setWeight(w).build() }
}

/** Renkler ve yüzeyler. Ekran hep koyudur; vurgu rengini kullanıcı seçer. */
class Palette {
    companion object {
        /** Ad, geçişin açık ve koyu ucu */
        val accents = listOf(
            Triple("Mavi", 0xFF5B9BF0, 0xFF3478E0), Triple("Turkuaz", 0xFF2CB9C0, 0xFF128791), Triple("Yeşil", 0xFF3DBE74, 0xFF1C9150), Triple("Altın", 0xFFD9A326, 0xFFA87608), Triple("Turuncu", 0xFFF58A3C, 0xFFD6600F),
            Triple("Kırmızı", 0xFFEE5565, 0xFFCB2A3F), Triple("Pembe", 0xFFEC5FA3, 0xFFC8357D), Triple("Mor", 0xFF9A76EC, 0xFF7047CC), Triple("Lacivert", 0xFF6A80DE, 0xFF3F55B8), Triple("Gri", 0xFF8A919E, 0xFF5D6470))
    }
    val accent = accents[Prefs.accent.coerceIn(accents.indices)].let { intArrayOf(it.second.toInt(), it.third.toInt()) }
    val onAccent = -1
    val text = -1
    val dim = 0xFFA9ACB2.toInt()
    val alert = 0xFFFF6961.toInt()
    /** Sayfa zemini */
    val page = 0xFF121316.toInt()
    /** Uygulama alanındaki panel ve içindeki satırlar */
    val pane = 0xFF1A1C1F.toInt()
    val row = 0xFF26282C.toInt()
    val edge = 0x26FFFFFF
    /** Buzlu camın rengi: bulanık haritanın üstüne sürülür */
    val frost = 0x9E34363D.toInt()
    val track = 0xFF45484F.toInt()
    val tile = 0xFF36383D.toInt()

    private fun ripple(g: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, g)
    fun box(c: Context, r: Int, color: Int, line: Boolean = false) = ripple(GradientDrawable().apply { setColor(color); cornerRadius = c.dp(r).toFloat(); if (line) setStroke(c.dp(1), edge) })
    /** Haritanın üstündeki cam kartın dokunma tepkisi; camın kendisini [MapView] çizer. */
    fun clear(c: Context, r: Int) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, GradientDrawable().apply { setColor(-1); cornerRadius = c.dp(r).toFloat() })
    /** Düz zemindeki cam: arkasında bulanıklaşacak bir şey yoktur, aynı renk ve kenar. */
    fun glass(c: Context, r: Int) = ripple(GradientDrawable().apply { setColor(0xD9202227.toInt()); cornerRadius = c.dp(r).toFloat(); setStroke(c.dp(1), edge) })
    fun tile(c: Context, r: Int, color: Int = tile) = box(c, r, color)
    fun accent(c: Context, r: Int) = ripple(GradientDrawable(GradientDrawable.Orientation.TL_BR, accent).apply { cornerRadius = c.dp(r).toFloat() })
    /** Uygulama simgesi zemini: üstten hafif aydınlık. */
    fun badge(c: Context, color: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(lift(color), color)).apply { cornerRadius = c.dp(12).toFloat() }
    private fun lift(c: Int): Int {
        val k = { v: Int -> (v + (255 - v) * .14f).toInt() }
        return android.graphics.Color.rgb(k(android.graphics.Color.red(c)), k(android.graphics.Color.green(c)), k(android.graphics.Color.blue(c)))
    }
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
