package com.i20.launcher

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*

/**
 * Teybin ses tuşuna basılınca çıkan pencerenin yerine geçer. Teyp kendi penceresini yine açar (üstte ortada, 700 piksel);
 * bu pencere aynı yerde, ondan büyük (teybinki 158 piksel) ve opak olduğu için onu örter. Teybinki 2,5 saniyede kapanır, bu biraz sonra.
 * Penceresi hep ekranda, boş ve dokunulmaz durur; tuşa basınca yalnızca içi çizilir. Gizli pencere görünür olurken
 * sistemden yeni yüzey istiyor ve teybinki bazen önce davranıyordu.
 */
@SuppressLint("StaticFieldLeak")
object VolumePopup {
    private val main = Handler(Looper.getMainLooper())
    private var view: FrameLayout? = null
    private var body: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private var bar: SeekBar? = null
    private var text: TextView? = null
    private var icon: ImageView? = null
    private var drag = false
    private val hide = Runnable { close() }

    private var look: Any? = null
    private var over: Any? = null

    /** Gizli olarak hazırlar. Tema değişince ya da bağlanma örtüsü üstüne gelince yeniden kurar. */
    fun prepare() {
        val app = App.instance
        if (!Tw.ready || !Settings.canDrawOverlays(app)) return
        val now = Prefs.isNight() to Prefs.accent; val top = ZLink.top
        if (view != null && look == now && (top == null || over === top)) return
        remove(); look = now; over = top; build(app)
    }
    fun show() {
        prepare(); val v = body ?: return
        again(); if (v.visibility != View.VISIBLE) { update(); v.visibility = View.VISIBLE; touch(true) }
    }
    private fun touch(on: Boolean) {
        val l = lp ?: return; val f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        l.flags = if (on) l.flags and f.inv() else l.flags or f
        App.instance.getSystemService(WindowManager::class.java).updateViewLayout(view ?: return, l)
    }
    private fun build(app: App) {
        val c = designContext(app); val p = Palette(Prefs.isNight())
        val v = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(c.dp(20), 0, c.dp(28), 0)
            val r = c.dp(38).toFloat()
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, p.solid).apply { cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r) }
        }
        icon = ImageView(c).apply { setImageResource(R.drawable.ic_volume); setColorFilter(p.text); val q = c.dp(20); setPadding(q, q, q, q); tap { Tw.toggleMute(); again() } }
        v.addView(icon, LinearLayout.LayoutParams(c.dp(76), c.dp(76)))
        bar = SeekBar(c).apply {
            max = Tw.max; splitTrack = false
            progressTintList = ColorStateList.valueOf(p.accent[1]); thumbTintList = ColorStateList.valueOf(p.text); progressBackgroundTintList = ColorStateList.valueOf(p.dim)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, n: Int, user: Boolean) { if (user) { Tw.set(n); again() } }
                override fun onStartTrackingTouch(s: SeekBar) { drag = true }
                override fun onStopTrackingTouch(s: SeekBar) { drag = false }
            })
        }
        v.addView(bar, LinearLayout.LayoutParams(0, -1, 1f))
        text = c.label(40f, p.text, 700).apply { gravity = Gravity.CENTER }
        v.addView(text, LinearLayout.LayoutParams(c.dp(76), -2).apply { leftMargin = c.dp(8) })
        val l = WindowManager.LayoutParams(c.dp(780), maxOf(c.dp(124), 164), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; windowAnimations = 0 }
        app.getSystemService(WindowManager::class.java).addView(FrameLayout(c).also { it.addView(v.apply { visibility = View.INVISIBLE }, FrameLayout.LayoutParams(-1, -1)); view = it }, l)
        body = v; lp = l; update()
    }
    private fun again() { main.removeCallbacks(hide); main.postDelayed(hide, 2900) }
    fun update() {
        if (view == null) return
        text?.text = Tw.volume.toString(); icon?.alpha = if (Tw.mute || Tw.volume == 0) .35f else 1f
        if (!drag) bar?.progress = Tw.volume
    }
    private fun close() { drag = false; body?.visibility = View.INVISIBLE; touch(false) }
    private fun remove() {
        main.removeCallbacks(hide); view?.let { App.instance.getSystemService(WindowManager::class.java).removeViewImmediate(it) }
        view = null; body = null; lp = null; bar = null; text = null; icon = null; drag = false
    }
}
