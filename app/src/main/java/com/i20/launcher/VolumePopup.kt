package com.i20.launcher

import android.annotation.SuppressLint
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
    private var slide: Slide? = null
    private val hide = Runnable { close() }

    private var look: Any? = null
    private var over: Any? = null

    /** Gizli olarak hazırlar. Tema değişince ya da bağlanma örtüsü üstüne gelince yeniden kurar. */
    fun prepare() {
        val app = App.instance
        if (!Tw.ready || !Settings.canDrawOverlays(app)) return
        val now = Look.now(); val top = ZLink.top
        if (view != null && look == now && (top == null || over === top)) return
        if (slide?.dragging == true) return // parmak kaydırıcıdayken; sonraki değişiklikte yenilenir
        val open = body?.visibility == View.VISIBLE
        remove(); look = now; over = top; build(app)
        if (open) { again(); body?.visibility = View.VISIBLE; touch(true) }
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
        val c = designContext(app); val p = Palette()
        val v = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(c.dp(24), c.dp(6), c.dp(24), c.dp(14)); val r = c.dp(24).toFloat()
            background = GradientDrawable().apply { setColor(p.pane); cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r) }
        }
        v.addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(c.label(18f, p.text, 700, "Ses"), LinearLayout.LayoutParams(0, -2, 1f)); addView(c.label(15f, p.dim, 500, "Sessize almak için simgeye dokun")) }, LinearLayout.LayoutParams(-1, -2).apply { leftMargin = c.dp(4); rightMargin = c.dp(4) })
        slide = Slide(c, p, R.drawable.ic_volume, "Ses", { Tw.max }, { Tw.volume }, Tw::set, Tw::toggleMute) { Tw.mute }.apply { touched = ::again }
        v.addView(slide, LinearLayout.LayoutParams(-1, c.dp(84)).apply { topMargin = c.dp(10) })
        val l = WindowManager.LayoutParams(c.dp(780), maxOf(c.dp(152), 166), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; windowAnimations = 0 }
        app.getSystemService(WindowManager::class.java).addView(FrameLayout(c).also { it.addView(v.apply { visibility = View.INVISIBLE }, FrameLayout.LayoutParams(-1, -1)); view = it }, l)
        body = v; lp = l; update()
    }
    private fun again() { main.removeCallbacks(hide); main.postDelayed(hide, 2900) }
    fun update() { if (view != null) slide?.update() }
    private fun close() { if (slide?.dragging == true) return again(); body?.visibility = View.INVISIBLE; touch(false) }
    private fun remove() {
        main.removeCallbacks(hide); view?.let { App.instance.getSystemService(WindowManager::class.java).removeViewImmediate(it) }
        view = null; body = null; lp = null; slide = null
    }
}
