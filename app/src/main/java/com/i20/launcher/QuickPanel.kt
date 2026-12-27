package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*

/** Ana ekranda yukarıdan aşağı kaydırınca açılan hızlı ayarlar. */
@SuppressLint("ViewConstructor")
class QuickPanel(c: Context, private val p: Palette, private val go: (Intent) -> Unit, private val rebuild: () -> Unit) : FrameLayout(c) {
    private val wifi = c.applicationContext.getSystemService(WifiManager::class.java)
    private val tiles = ArrayList<() -> Unit>()
    private var light: SeekBar? = null
    private var vol: SeekBar? = null
    private var dragging = false
    private var sure = 0L
    private val glide = Glide(this)
    private val poll = object : Runnable { override fun run() { refresh(); postDelayed(this, 700) } }

    private val sheet = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(c.dp(30), c.dp(30), c.dp(30), c.dp(18))
        val r = c.dp(44).toFloat()
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, p.solid).apply { cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r) }
    }

    init {
        visibility = GONE; setBackgroundColor(0x99000000.toInt()); fill()
        addView(sheet, LayoutParams(c.dp(820), -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        setOnClickListener { close() }
    }

    /** Teypten ses ve parlaklık bilgisi sonradan gelebilir; gelince yeniden doldurulur. */
    private var filled: Any? = null
    private fun known() = Tw.ready to (Tw.light >= 0)
    private fun fill() {
        val c = context; filled = known(); sheet.removeAllViews(); tiles.clear(); light = null; vol = null
        val row = LinearLayout(c)
        tile(row, { R.drawable.ic_wifi }, { "Wi-Fi" }, { wifi.isWifiEnabled }) { toggleWifi() }
        tile(row, { R.drawable.ic_bluetooth }, { "Bluetooth" }, { false }) {
            go(c.packageManager.getLaunchIntentForPackage("com.tw.bt") ?: Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
        if (Tw.ready) tile(row, { R.drawable.ic_volume }, { "Sessiz" }, { Tw.mute }) { Tw.toggleMute() }
        tile(row, { if (Prefs.theme == 1) R.drawable.ic_look else R.drawable.ic_moon }, { listOf("Otomatik", "Gündüz", "Gece")[Prefs.theme] }, { Prefs.theme != 0 }) { Prefs.theme = (Prefs.theme + 1) % 3; rebuild() }
        tile(row, { R.drawable.ic_settings }, { "Ayarlar" }, { false }) { go(Intent(c, SettingsActivity::class.java)) }
        sheet.addView(row, LinearLayout.LayoutParams(-1, c.dp(124)))
        if (Tw.light >= 0) light = slider(R.drawable.ic_look, "Parlaklık", Tw.LIGHT_MAX) { Tw.setLight(it) }
        if (Tw.ready) vol = slider(R.drawable.ic_volume, "Ses", Tw.max) { Tw.set(it) }
        sheet.addView(View(c).apply { background = p.tile(c, 3, p.dim) }, LinearLayout.LayoutParams(c.dp(64), c.dp(6)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = c.dp(20) })
    }

    private fun tile(row: LinearLayout, res: () -> Int, name: () -> String, on: () -> Boolean, f: () -> Unit) {
        val i = ImageView(context); val t = context.label(19f, p.text, 600)
        val v = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(i, LinearLayout.LayoutParams(context.dp(38), context.dp(38))); addView(t, LinearLayout.LayoutParams(-2, -2).apply { topMargin = context.dp(12) })
            tap { f(); refresh() } }
        var was: Boolean? = null
        tiles += { val o = on(); val fg = if (o) p.onAccent else p.text
            i.setImageResource(res()); i.setColorFilter(fg); t.setTextColor(fg); t.text = name()
            if (o != was) { was = o; v.background = if (o) p.accent(context, 30) else p.tile(context, 30) } }
        row.addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (row.childCount > 0) leftMargin = context.dp(14) })
    }

    private fun slider(res: Int, name: String, top: Int, set: (Int) -> Unit): SeekBar {
        val s = SeekBar(context).apply {
            contentDescription = name; max = top; splitTrack = false
            progressTintList = ColorStateList.valueOf(p.accent[1]); thumbTintList = ColorStateList.valueOf(p.text); progressBackgroundTintList = ColorStateList.valueOf(p.dim)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { if (user) set(v) }
                override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(s: SeekBar) { postDelayed({ dragging = false }, 600) }
            })
        }
        sheet.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; background = p.tile(context, 30); setPadding(context.dp(22), 0, context.dp(14), 0)
            addView(ImageView(context).apply { setImageResource(res); setColorFilter(p.text) }, LinearLayout.LayoutParams(context.dp(32), context.dp(32)))
            addView(s, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = context.dp(6) })
        }, LinearLayout.LayoutParams(-1, context.dp(72)).apply { topMargin = context.dp(14) })
        return s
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
        if (filled != known() && !dragging) fill()
        tiles.forEach { it() }
        if (!dragging) { light?.progress = Tw.light; vol?.progress = Tw.volume }
    }

    val shown get() = visibility == VISIBLE
    fun open() {
        if (shown) return
        visibility = VISIBLE; refresh(); removeCallbacks(poll); postDelayed(poll, 700)
        val d = context.dp(200); glide.run(220) { alpha = it; sheet.translationY = -d * (1 - it) }
    }
    fun close() {
        if (!shown) return
        removeCallbacks(poll)
        val d = context.dp(200); glide.run(160, { visibility = GONE }) { alpha = 1 - it; sheet.translationY = -d * it }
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
