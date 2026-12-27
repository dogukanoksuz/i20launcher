package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.*

/** Bağlantı aşamaları. Bir adım ancak gerçek sinyali gelince işaretlenir. */
@SuppressLint("ViewConstructor")
class StagePanel(c: Context, private val p: Palette) : LinearLayout(c) {
    private val names = listOf("ZLink başlatıldı", "iPhone bulundu", "iPhone bağlandı", "CarPlay ekranı hazır")
    private val doing = listOf("ZLink başlatılıyor", "iPhone aranıyor", "iPhone bağlanıyor", "CarPlay ekranı bekleniyor")
    private val rows = names.map { n ->
        val ok = ImageView(c); val spin = ProgressBar(c).apply { indeterminateTintList = ColorStateList.valueOf(p.accent[1]) }
        val t = c.label(23f, p.dim, 500, n)
        addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL
            addView(FrameLayout(c).apply { addView(ok, FrameLayout.LayoutParams(-1, -1)); addView(spin, FrameLayout.LayoutParams(-1, -1)) }, LayoutParams(c.dp(30), c.dp(30)))
            addView(t, LayoutParams(-2, -2).apply { leftMargin = c.dp(16) }) }, LayoutParams(-1, c.dp(43)))
        Triple(ok, spin, t)
    }
    init {
        orientation = VERTICAL; background = p.glass(c, 32); setPadding(c.dp(24), c.dp(22), c.dp(24), c.dp(16))
        addView(c.label(25f, p.text, 700, "CarPlay hazırlanıyor"), 0, LayoutParams(-2, -2).apply { bottomMargin = c.dp(12) })
        show(ZLink.stage)
    }
    fun show(done: Int) = rows.forEachIndexed { i, (ok, spin, t) ->
        spin.visibility = if (i == done) View.VISIBLE else View.GONE
        ok.visibility = if (i == done) View.GONE else View.VISIBLE
        ok.setImageResource(if (i < done) R.drawable.ic_check else R.drawable.ic_dot)
        ok.setColorFilter(if (i < done) p.accent[1].let { if (p.night) it else p.text } else p.dim)
        t.text = if (i == done) doing[i] else names[i]
        t.setTextColor(if (i <= done) p.text else p.dim); t.typeface = Fonts[if (i == done) 700 else 500]
    }
}
