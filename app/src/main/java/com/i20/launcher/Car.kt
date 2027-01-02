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
 * Kontak (0x202): 1 kontak gitti (8-10 sn sonra bildirilir), 9 uykuya geçmeden geri geldi, 5 uykudan geri geldi, 6 açık (yaklaşık 3 sn'de bir), 2 marş anı: ekranı 1 sn teybin kendisi karartır. Marşta kontak bir an düşer;
 * teybin servisi bunu kapanma sanıp açık uygulamaları zorla kapatır ve ekranı söndürebilir. Launcher'ı [Spare] korur;
 * yine de kapatılırsa kesintinin kısa olduğunu tanıyıp kaldığımız yerden sürer, kontak açıksa ekranı geri açarız.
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
        kotlin.concurrent.thread { if (Spare.here && !Spare.on()) Spare.add() }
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

    @get:SuppressLint("ApplySharedPref") @set:SuppressLint("ApplySharedPref")
    var zlinkWasFront: Boolean get() = p.getBoolean("zfront", false); set(v) { if (v != zlinkWasFront) p.edit().putBoolean("zfront", v).commit() }

    // ---- Kontak
    private var last = -1
    private var offAt = 0L
    private var darkAt = 0L
    val power get() = last

    fun power(s: Int) {
        if (s != last) {
            // Kapanırken önde ZLink varsa teyp uyanınca onu yeniden açar. Teyp süreci öldürüp yeniden başlattıysa bilgi tazelenmez.
            if ((s == 1 || s == 4) && last != 1 && last != 4 && now() - android.os.Process.getStartElapsedRealtime() > 20_000) zlinkWasFront = ZLink.front
            ZLink.mark("Kontak durumu: $last > $s"); last = s
            if (s == 1) { offAt = now(); save() }
        }
        if (s != 5 && s != 6 && s != 9) return
        // Ekran söndükten sonra da "kontak açık" geliyorsa sönmemesi gerekiyordu. Kontak kapalıyken bu bilgi gelmez, akü bitmez.
        // Uyanırken ekranı teyp kendisi açar. Aynı anda biz de açarsak denetleyici ekranı dinlenme kipine alıyor ve karanlık kalıyor: önce ona süre ver.
        if (darkAt > 0 && !interactive && now() - darkAt < 60_000 && Prefs.stayOn) { if (!saving) { saving = true; main.postDelayed(rescue, 6000) } }
        if (offAt > 0) { val gap = now() - offAt; offAt = 0; ZLink.ignition(gap) }
    }
    fun screenOff() { darkAt = now(); save(); Trip.stop() }
    fun screenOn() { darkAt = 0; Trip.start() } // launcher artık kapatılmadığı için CarPlay öndeyken de yeniden başlamalı

    /** Teyp 6 saniyede ekranı açmadıysa ve kontak hâlâ açıksa. */
    private var saving = false
    private val rescue = Runnable { saving = false; if (darkAt > 0 && !interactive && (last == 6 || last == 9)) { darkAt = 0; wakeScreen() } }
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

/** Teybin kontak düşünce kapatmadığı uygulamaların listesi: her satırda bir paket adı. com.tw.service her kapanışta yeniden okur. */
object Spare {
    private val f = java.io.File(android.os.Environment.getExternalStorageDirectory(), ".Tcfg/sleepKillPackage.cfg")
    private val me get() = App.instance.packageName
    val here get() = f.parentFile!!.isDirectory
    fun on() = try { f.readLines().any { it.trim() == me } } catch (_: Exception) { false }
    /** Listedeki başka satırlara dokunmaz. */
    fun add() = try {
        val old = if (f.exists()) f.readText() else ""
        if (!on()) f.writeText(old + (if (old.isEmpty() || old.endsWith("\n")) "" else "\n") + me + "\n")
        ZLink.mark("Launcher, marşta kapatılmayacaklar listesine yazıldı"); on()
    } catch (e: Exception) { ZLink.note("Kapatılmayacaklar listesi yazılamadı: ${e.message}"); false }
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
