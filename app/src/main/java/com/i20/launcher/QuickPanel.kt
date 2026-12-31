package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*

/** Yukarıdan aşağı kaydırınca ya da zile dokununca açılan hızlı ayarlar. */
@SuppressLint("ViewConstructor")
class QuickPanel(c: Context, private val p: Palette, private val open: (String) -> Unit, private val go: (Intent) -> Unit) : FrameLayout(c) {
    private val wifi = c.applicationContext.getSystemService(WifiManager::class.java)
    private val tiles = ArrayList<() -> Unit>()
    private val slides = ArrayList<Slide>()
    private var sure = 0L
    private val glide = Glide(this)
    private val poll = object : Runnable { override fun run() { refresh(); postDelayed(this, 700) } }

    private val sheet = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(c.dp(20), c.dp(16), c.dp(20), c.dp(20)); background = p.box(c, 20, p.pane, true); elevation = c.dp(16).toFloat() }

    init {
        visibility = GONE; setBackgroundColor(0x80000000.toInt()); fill()
        addView(sheet, LayoutParams(c.dp(850), -2).apply { leftMargin = c.dp(430); topMargin = c.dp(48) })
        setOnClickListener { close() }
    }

    /** Teypten ses ve parlaklık bilgisi sonradan gelebilir; gelince yeniden doldurulur. */
    private var filled: Any? = null
    private fun known() = Tw.ready to (Tw.light >= 0)
    private fun fill() {
        val c = context; filled = known(); sheet.removeAllViews(); tiles.clear(); slides.clear()
        val hello = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) { in 5..11 -> "Günaydın"; in 12..17 -> "İyi günler"; in 18..22 -> "İyi akşamlar"; else -> "İyi geceler" }
        sheet.addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(c.label(22f, p.text, 700, if (Prefs.name.isBlank()) hello else "$hello, ${Prefs.name}"), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = c.dp(6) })
            addView(ImageView(c).apply { setImageResource(R.drawable.ic_close); setColorFilter(p.text); contentDescription = "Kapat"; val q = c.dp(12); setPadding(q, q, q, q); background = p.tile(c, 14, 0); tap { close() } }, LinearLayout.LayoutParams(c.dp(48), c.dp(48))) })
        val row = LinearLayout(c)
        tile(row, { R.drawable.ic_wifi }, { "Wi-Fi" }, { if (wifi.isWifiEnabled) "Açık" else "Kapalı" }, { wifi.isWifiEnabled }) { toggleWifi() }
        tile(row, { R.drawable.ic_bluetooth }, { "Bluetooth" }, { "Aç" }, { false }) { go(c.packageManager.getLaunchIntentForPackage("com.tw.bt") ?: Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        if (Tw.ready) tile(row, { R.drawable.ic_volume }, { "Sessiz" }, { if (Tw.mute) "Açık" else "Kapalı" }, { Tw.mute }) { Tw.toggleMute() }
        tile(row, { R.drawable.ic_apps }, { "Uygulamalar" }, { "Aç" }, { false }) { open("apps") }
        tile(row, { R.drawable.ic_settings }, { "Ayarlar" }, { "Aç" }, { false }) { open("settings") }
        sheet.addView(row, LinearLayout.LayoutParams(-1, c.dp(116)).apply { topMargin = c.dp(10) })
        fun slide(s: Slide) { slides += s; sheet.addView(s, LinearLayout.LayoutParams(-1, c.dp(76)).apply { topMargin = c.dp(12) }) }
        if (Tw.ready) slide(Slide(c, p, R.drawable.ic_volume, "Ses", { Tw.max }, { Tw.volume }, Tw::set, Tw::toggleMute) { Tw.mute })
        if (Tw.light >= 0) slide(Slide(c, p, R.drawable.ic_look, "Parlaklık", { Tw.LIGHT_MAX }, { Tw.light }, Tw::setLight))
    }

    private fun tile(row: LinearLayout, res: () -> Int, name: () -> String, state: () -> String, on: () -> Boolean, f: () -> Unit) {
        val i = ImageView(context); val t = context.label(18f, p.text, 700); val s = context.label(15f, p.dim, 500)
        val v = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(context.dp(18), 0, context.dp(10), 0)
            addView(i, LinearLayout.LayoutParams(context.dp(30), context.dp(30))); addView(t, LinearLayout.LayoutParams(-2, -2).apply { topMargin = context.dp(12) }); addView(s, LinearLayout.LayoutParams(-2, -2).apply { topMargin = context.dp(3) })
            tap { f(); refresh() } }
        var was: Boolean? = null
        tiles += { val o = on(); i.setImageResource(res()); i.setColorFilter(if (o) p.onAccent else p.text); t.setTextColor(if (o) p.onAccent else p.text); s.setTextColor(if (o) 0xD9FFFFFF.toInt() else p.dim); t.text = name(); s.text = state()
            if (o != was) { was = o; v.background = if (o) p.accent(context, 16) else p.box(context, 16, p.row) } }
        row.addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (row.childCount > 0) leftMargin = context.dp(10) })
    }

    @Suppress("DEPRECATION")
    private fun toggleWifi() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (wifi.isWifiEnabled && MediaService.carplay && now - sure > 4000) {
            sure = now; Toast.makeText(context, "CarPlay kopar. Kapatmak için tekrar dokun.", Toast.LENGTH_LONG).show(); return
        }
        sure = 0
        if (!wifi.setWifiEnabled(!wifi.isWifiEnabled)) go(Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    fun refresh() {
        val hold = slides.any { it.dragging }
        if (filled != known() && !hold) fill()
        tiles.forEach { it() }; slides.forEach { if (!it.dragging) it.update() }
    }

    val shown get() = visibility == VISIBLE
    fun open(now: Boolean = false) {
        if (shown) return
        fill(); visibility = VISIBLE; refresh(); removeCallbacks(poll); postDelayed(poll, 700)
        if (now) { glide.run(1) {}; alpha = 1f; sheet.translationY = 0f; return }
        val d = context.dp(60); glide.run(200) { alpha = it; sheet.translationY = -d * (1 - it) }
    }
    fun close() {
        if (!shown) return
        removeCallbacks(poll); val d = context.dp(60); glide.run(150, { visibility = GONE }) { alpha = 1 - it; sheet.translationY = -d * it }
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(poll) }

    // Yukarı kaydırınca kapanır
    private var y0 = 0f
    private var x0 = 0f
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == 0) { y0 = e.y; x0 = e.x }
        if (e.actionMasked == 2 && y0 - e.y > context.dp(40) && y0 - e.y > 1.5f * kotlin.math.abs(e.x - x0)) { close(); return true }
        return false
    }
}
