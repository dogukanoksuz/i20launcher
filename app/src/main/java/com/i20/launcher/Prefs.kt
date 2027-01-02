package com.i20.launcher

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var p: SharedPreferences
    fun init(c: Context) { p = c.getSharedPreferences("s", Context.MODE_PRIVATE) }
    var zlink: String? get() = p.getString("zlink", null); set(v) = p.edit().putString("zlink", v).apply()
    var autoSwitch: Boolean get() = p.getBoolean("auto", true); set(v) = p.edit().putBoolean("auto", v).apply()
    var autoConnect: Boolean get() = p.getBoolean("connect", true); set(v) = p.edit().putBoolean("connect", v).apply()
    /** CarPlay Wi-Fi ağını teyp uyanınca telefonu beklemeden aç. Varsayılan kapalı: telefon ağa ZLink hazır olmadan giriyor, ZLink onu atınca bağlantı kopabiliyor. */
    var earlyWifi: Boolean get() = p.getBoolean("earlywifi2", false); set(v) = p.edit().putBoolean("earlywifi2", v).apply()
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
    var name: String get() = p.getString("name", "")!!; set(v) = p.edit().putString("name", v).apply()
    var plate: String get() = p.getString("plate", "")!!; set(v) = p.edit().putString("plate", v).apply()
    /** Alt bardaki butonların uygulamaları: chrome, youtube, map, phone */
    fun app(k: String): String? = p.getString(k, when (k) { "chrome" -> "com.android.chrome"; "youtube" -> "com.google.android.youtube"; else -> null })
    fun setApp(k: String, v: String?) = p.edit().putString(k, v).apply()
    /** Uygulama alanı: 0 harita ve müzik yan yana, 1 tam harita, 2 tam müzik */
    var pane: Int get() = p.getInt("alan2", 1); set(v) = p.edit().putInt("alan2", v).apply()
    /** Far yanınca teyp ekranı kısmasın: gece parlaklığı gündüzküyle aynı tutulur. */
    var sameLight: Boolean get() = p.getBoolean("samelight", true); set(v) = p.edit().putBoolean("samelight", v).apply()
    /** Kullanıcının seçtiği parlaklık, 1-10; seçmediyse -1 */
    var bright: Int get() = p.getInt("bright", -1); set(v) = p.edit().putInt("bright", v).apply()
    /** Son bilinen yol ya da yer adı ve gidiş yönü: GPS yokken de görünür. */
    var road: String get() = p.getString("road", "")!!; set(v) { if (v != road) p.edit().putString("road", v).apply() }
    var turn: Float get() = p.getFloat("turn", 0f); set(v) = p.edit().putFloat("turn", v).apply()
    var placeAt: Long get() = p.getLong("placeat", 0); set(v) = p.edit().putLong("placeat", v).apply()
    /** Palette.accents sırası */
    var accent: Int get() = p.getInt("renk", 0); set(v) = p.edit().putInt("renk", v).apply()
    /** Son bilinen far durumu: 1 yanıyor, 0 sönük, -1 teyp bildirmiyor. Saklanır ki açılışta araç doğru görünsün. */
    var lights: Int get() = p.getInt("lights", -1); set(v) = p.edit().putInt("lights", v).apply()
    /** Kontak açıkken ekran sönerse geri aç. */
    var stayOn: Boolean get() = p.getBoolean("stayon", true); set(v) = p.edit().putBoolean("stayon", v).apply()
    var speed: Boolean get() = p.getBoolean("speed", true); set(v) = p.edit().putBoolean("speed", v).apply()
    /** km/sa, 0 kapalı */
    var limit: Int get() = p.getInt("limit", 0); set(v) = p.edit().putInt("limit", v).apply()
    var belt: Boolean get() = p.getBoolean("belt", true); set(v) = p.edit().putBoolean("belt", v).apply()
    var rest: Boolean get() = p.getBoolean("rest", true); set(v) = p.edit().putBoolean("rest", v).apply()
    /** Daha önce GPS konumu alındı mı? */
    val placed get() = p.contains("lat")
    // Konum yoksa Türkiye'nin ortası.
    var lat: Float get() = p.getFloat("lat", 39f); set(v) = p.edit().putFloat("lat", v).apply()
    var lon: Float get() = p.getFloat("lon", 35f); set(v) = p.edit().putFloat("lon", v).apply()
}
