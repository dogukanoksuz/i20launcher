package com.i20.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.*
import android.widget.*
import java.util.Locale

/** Tüm uygulamalar. "pick" verilirse seçilen uygulamayı kaydeder. */
class AppsActivity : Activity() {
    override fun attachBaseContext(b: Context) = super.attachBaseContext(designContext(b))

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val p = Palette(Prefs.isNight()); val pick = intent.getStringExtra("pick")
        val grid = Apps.grid(this, p)
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = p.page()
            addView(header(p, when (pick) { "zlink" -> "ZLink uygulamasını seç"; "chrome" -> "Chrome butonu neyi açsın?"; "youtube" -> "YouTube butonu neyi açsın?"; "map" -> "Harita butonu neyi açsın?"; "phone" -> "Telefon butonu neyi açsın?"; else -> "Uygulamalar" }))
            addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        })
        immersive()
        fun show() {
            // ZLink seçerken adında ZLink geçenler önde
            val items = Apps.items.sortedBy { if (pick == "zlink" && "zlink" in (it.label + it.pkg).lowercase(Locale.ROOT)) 0 else 1 }
            grid.adapter = Apps.Grid(this, items, p, pick != null); grid.setOnItemClickListener { _, _, i, _ -> choose(items[i], pick) }
        }
        show(); if (Apps.items.isEmpty()) { val old = Apps.onChange; Apps.onChange = { old?.invoke(); if (!isDestroyed) show() } }
    }

    private fun choose(a: Apps.Item, pick: String?) {
        when (pick) {
            "zlink" -> { Prefs.zlink = a.pkg; ZLink.note("ZLink seçildi: ${a.pkg}"); ZLink.retry() }
            "chrome", "youtube", "map", "phone" -> Prefs.setApp(pick, a.pkg)
            else -> if (!Apps.open(this, a)) return
        }
        finish()
    }
}

fun Activity.header(p: Palette, t: String) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(48), dp(32), dp(32), dp(22))
    addView(label(44f, p.text, 600, t), LinearLayout.LayoutParams(0, -2, 1f))
    if (this@header is AppsActivity && intent.getStringExtra("pick") == null) addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_settings); setColorFilter(p.text); contentDescription = "Launcher ayarları"
        setPadding(dp(20), dp(20), dp(20), dp(20)); background = p.glass(context, 34); tap { startActivity(android.content.Intent(context, SettingsActivity::class.java)); finish() }
    }, LinearLayout.LayoutParams(dp(68), dp(68)).apply { rightMargin = dp(16) })
    addView(ImageView(context).apply { setImageResource(R.drawable.ic_close); setColorFilter(p.text); contentDescription = "Kapat"
        setPadding(dp(20), dp(20), dp(20), dp(20)); background = p.glass(context, 34); tap { finish() } }, LinearLayout.LayoutParams(dp(68), dp(68)))
}
