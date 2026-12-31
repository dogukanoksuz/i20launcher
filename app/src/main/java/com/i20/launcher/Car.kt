package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings

/**
 * Kontak ve far. İkisi de teybin mikrodenetleyicisinden [Tw] üzerinden gelir.
 *
 * Kontak (0x202): 1 kontak gitti, 5 geri geldi, 6 açık (yaklaşık 3 sn'de bir tekrarlanır). Marşta kontak bir an düşer;
 * teybin servisi bunu kapanma sanıp açık uygulamaları, bu launcher'ı da, zorla kapatır ve ekranı söndürebilir. Bunu
 * engelleyemeyiz. Kesintinin kısa olduğunu tanıyıp kaldığımız yerden sürer, kontak açıksa ekranı geri açarız.
 *
 * Far (0x204, arg1): teybin gece parlaklığına geçmek için kullandığı bilginin aynısı.
 */
@SuppressLint("StaticFieldLeak")
object Car {
    /** Bundan kısa kesinti marş sayılır, açılış baştan oynatılmaz. */
    const val BLIP = 30_000L
    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private val p by lazy { app.getSharedPreferences("session", Context.MODE_PRIVATE) }
    private val pm by lazy { app.getSystemService(PowerManager::class.java) }
    private fun now() = SystemClock.elapsedRealtime()
    val interactive get() = pm.isInteractive

    /** Launcher az önce kapatılıp yeniden mi başlatıldı? */
    var resumed = false; private set
    private var boot = 0

    fun init(c: Context) {
        app = c
        boot = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val same = p.getInt("boot", -1) == boot; val gap = now() - p.getLong("alive", 0)
        resumed = same && gap in 0..BLIP
        ZLink.mark(if (!same) "Teyp sıfırdan açıldı (açılış $boot), ${now() / 1000} sn önce" else if (resumed) "Launcher kapatılmıştı, ${gap / 1000.0} sn sonra kaldığı yerden sürüyor" else "Launcher yeniden başladı")
        p.edit().putInt("boot", boot).apply()
        main.postDelayed(poll, 5000)
        // Teybin diğer gece işaretleri. Farla değiştikleri doğrulanmadı: temayı etkilemez, yalnızca kayda geçer.
        fun xt() = try { Settings.System.getString(c.contentResolver, "XTVIEWNight") } catch (_: Exception) { null }
        var was = xt()
        c.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, object : android.database.ContentObserver(main) {
            override fun onChange(self: Boolean) { val v = xt(); if (v != was) { ZLink.mark("XTVIEWNight: $was > $v"); was = v } } })
        val dark = object : android.content.BroadcastReceiver() { override fun onReceive(x: Context, i: android.content.Intent) {
            @Suppress("DEPRECATION") ZLink.mark("darktheme yayını: ${i.extras?.keySet()?.joinToString { k -> "$k=${i.extras?.get(k)}" }}") } }
        val f = android.content.IntentFilter("com.tw.action.darktheme")
        if (android.os.Build.VERSION.SDK_INT >= 33) c.registerReceiver(dark, f, Context.RECEIVER_EXPORTED) else c.registerReceiver(dark, f)
    }

    /** Teyp birazdan bizi kapatabilir. commit: süreç ölmeden diske yazılmış olmalı. */
    @SuppressLint("ApplySharedPref")
    fun save() { Trip.save(true); ZLink.home?.keepPlace(); p.edit().putLong("alive", now()).commit() }

    /** Sürüşün başladığı an; mola süresi marşta sıfırlanmasın. */
    var driveFrom: Long get() = p.getLong("drive", now()); set(v) = p.edit().putLong("drive", v).apply()

    // ---- Kontak
    private var last = -1
    private var offAt = 0L
    private var darkAt = 0L
    val power get() = last

    fun power(s: Int) {
        if (s != last) {
            ZLink.mark("Kontak durumu: $last > $s"); last = s
            if (s == 1) { offAt = now(); save() }
        }
        if (s != 5 && s != 6) return
        // Ekran söndükten sonra da "kontak açık" geliyorsa sönmemesi gerekiyordu. Kontak kapalıyken bu bilgi gelmez, akü bitmez.
        if (darkAt > 0 && !interactive && now() - darkAt < 60_000 && Prefs.stayOn) { darkAt = 0; wakeScreen() }
        if (offAt > 0) { val gap = now() - offAt; offAt = 0; ZLink.ignition(gap) }
    }
    fun screenOff() { darkAt = now(); save(); Trip.stop() }
    fun screenOn() { darkAt = 0 }

    @Suppress("DEPRECATION")
    private fun wakeScreen() {
        ZLink.mark("Kontak açık ama ekran sönmüş, geri açılıyor")
        try { pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE, "i20:kontak").acquire(5000) }
        catch (e: Exception) { ZLink.mark("Ekran açılamadı: ${e.message}") }
    }

    // ---- Far
    private var heard = false
    private var want: Boolean? = null
    /** Değişikliği teyp kendisi bildirir; kaçırılırsa diye ara ara sorulur. */
    private val poll = object : Runnable { override fun run() {
        main.postDelayed(this, 5000)
        if (!interactive || last == 1) return
        // Eskiden kalan far bilgisiyle takılı kalma: teyp dört soruşta da susuyorsa güneşe dön
        if (!heard && ++asked == 5 && Prefs.lights >= 0) { Prefs.lights = -1; ZLink.mark("Teyp far bilgisi vermiyor, güneşe göre"); Look.check() }
        Tw.askLight()
    } }
    private var asked = 0
    private val apply = object : Runnable {
        override fun run() {
            val on = want ?: return
            // Marş sırasında farlar bir an söner: kontak dönene kadar tema değişmesin
            if (!on && last == 1) { main.postDelayed(this, 1500); return }
            if (Prefs.lights == (if (on) 1 else 0)) return
            Prefs.lights = if (on) 1 else 0; ZLink.mark(if (on) "Far yandı" else "Far söndü"); Look.check()
        }
    }
    fun light(on: Boolean) {
        val first = !heard; heard = true
        if (on == want) return
        want = on; main.removeCallbacks(apply)
        if (first) ZLink.mark("Far bilgisi geliyor: ${if (on) "yanıyor" else "sönük"}")
        main.postDelayed(apply, if (first) 0 else if (on) 150 else 1200)
    }
}

/** Görünümü belirleyen her şey. Biri değişince açık olan bütün ekranlar, CarPlay üstündeki ses penceresi de, yenilenir. */
object Look {
    data class Key(val lights: Int, val accent: Int, val pane: Int)
    fun now() = Key(Prefs.lights, Prefs.accent, Prefs.pane)
    private var last: Key? = null
    val watchers = LinkedHashSet<() -> Unit>()
    fun check() {
        val k = now(); if (k == last) return
        val first = last == null; last = k
        if (!first) { ZLink.lookChanged(); watchers.toList().forEach { it() } }
    }
}
