package com.i20.launcher

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

object Prefs {
    private lateinit var p: SharedPreferences
    fun init(c: Context) { p = c.getSharedPreferences("s", Context.MODE_PRIVATE) }
    var zlink: String? get() = p.getString("zlink", null); set(v) = p.edit().putString("zlink", v).apply()
    var autoSwitch: Boolean get() = p.getBoolean("auto", true); set(v) = p.edit().putBoolean("auto", v).apply()
    var autoConnect: Boolean get() = p.getBoolean("connect", true); set(v) = p.edit().putBoolean("connect", v).apply()
    /** CarPlay Wi-Fi ağını teyp uyanınca telefonu beklemeden aç. */
    var earlyWifi: Boolean get() = p.getBoolean("earlywifi", true); set(v) = p.edit().putBoolean("earlywifi", v).apply()
    /** Son CarPlay bağlantısı kablosuz muydu? */
    var wireless: Boolean get() = p.getBoolean("wireless", true); set(v) { if (v != wireless) p.edit().putBoolean("wireless", v).apply() }
    /** Uygulamanın müzik komutlarında tepki verdiği yol. */
    fun way(pkg: String, def: Int) = p.getInt("way_$pkg", def)
    fun wayKnown(pkg: String) = p.getBoolean("wayok_$pkg", false)
    fun setWay(pkg: String, v: Int, sure: Boolean = false) = p.edit().putInt("way_$pkg", v).putBoolean("wayok_$pkg", sure).apply()
    /** ZLink'in bekleme ekranını kendi ekranımızla ört. */
    var cover: Boolean get() = p.getBoolean("cover", true); set(v) = p.edit().putBoolean("cover", v).apply()
    /** İzleme kapalıyken CarPlay görüntüsü için beklenen saniye. */
    var wait: Int get() = p.getInt("wait", 8); set(v) = p.edit().putInt("wait", v).apply()
    /** 0 otomatik, 1 gündüz, 2 gece */
    var theme: Int get() = p.getInt("theme", 0); set(v) = p.edit().putInt("theme", v).apply()
    var name: String get() = p.getString("name", "")!!; set(v) = p.edit().putString("name", v).apply()
    var plate: String get() = p.getString("plate", "")!!; set(v) = p.edit().putString("plate", v).apply()
    /** 0 otomatik, 1 yüksek, 2 orta, 3 düşük */
    var quality: Int get() = p.getInt("quality", 0); set(v) = p.edit().putInt("quality", v).apply()
    /** Otomatikte ölçülen kademe: 2 yüksek .. 0 düşük */
    var autoQuality: Int get() = p.getInt("autoq", 2); set(v) = p.edit().putInt("autoq", v).apply()
    /** Alt bardaki butonların uygulamaları: chrome, youtube, map, phone */
    fun app(k: String): String? = p.getString(k, when (k) { "chrome" -> "com.android.chrome"; "youtube" -> "com.google.android.youtube"; else -> null })
    fun setApp(k: String, v: String?) = p.edit().putString(k, v).apply()
    /** Palette.accents sırası */
    var accent: Int get() = p.getInt("accent", 0); set(v) = p.edit().putInt("accent", v).apply()
    var speed: Boolean get() = p.getBoolean("speed", true); set(v) = p.edit().putBoolean("speed", v).apply()
    /** km/sa, 0 kapalı */
    var limit: Int get() = p.getInt("limit", 0); set(v) = p.edit().putInt("limit", v).apply()
    var belt: Boolean get() = p.getBoolean("belt", true); set(v) = p.edit().putBoolean("belt", v).apply()
    var rest: Boolean get() = p.getBoolean("rest", true); set(v) = p.edit().putBoolean("rest", v).apply()
    // Konum yoksa Türkiye'nin ortası.
    var lat: Float get() = p.getFloat("lat", 39f); set(v) = p.edit().putFloat("lat", v).apply()
    var lon: Float get() = p.getFloat("lon", 35f); set(v) = p.edit().putFloat("lon", v).apply()

    /** Temanın gökyüzü: elle seçilen temada sabit, otomatikte gerçek güneş. */
    fun sky(now: Long = System.currentTimeMillis()): Float = when (theme) {
        1 -> 30f; 2 -> -9f; else -> sunAltitude(now, lat.toDouble(), lon.toDouble()).toFloat()
    }

    fun isNight(now: Long = System.currentTimeMillis()) = when (theme) {
        1 -> false; 2 -> true; else -> sunAltitude(now, lat.toDouble(), lon.toDouble()) < -0.8
    }

    /** Güneşin ufuktan yüksekliği (derece). İnternetsiz hesap. */
    fun sunAltitude(ms: Long, lat: Double, lon: Double): Double {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms }
        val h = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
        val g = 2 * PI / 365 * (c.get(Calendar.DAY_OF_YEAR) - 1 + (h - 12) / 24)
        val eq = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val d = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g)
        val ha = Math.toRadians((h * 60 + eq + 4 * lon) / 4 - 180)
        val la = Math.toRadians(lat)
        return Math.toDegrees(asin(sin(la) * sin(d) + cos(la) * cos(d) * cos(ha)))
    }
}
