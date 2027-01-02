package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock

/**
 * Teybin (Topway) kendi sesi, ekran parlaklığı ve akü voltajı.
 * Parlaklık 0x204: yazma (0x204, gece mi, 0-10); gelen arg1 gece mi, arg2 alt bayt gündüz, üst bayt gece değeri.
 * arg1 aynı zamanda far bilgisidir ([Car.light]). Kontak 0x202: yalnızca dinlenir, hiç yazılmaz ([Car.power]).
 * Parlaklık kipi 0x102, arg2: 0 otomatik (far yanınca teyp kendisi kısar), 1 hep gündüz, 2 hep gece. Yazma (0x102, 1, kip), saklama (0x102, 0x80); teybin kendi ayar ekranı da böyle yazar.
 * Voltaj 0x50c: gelen bayt dizisinde ilk iki bayt, yüzde bir volt.
 * Ses: Android medya sesine hiç dokunmaz; teybin ses çubuğuyla aynı yolu kullanır:
 * android.tw.john.TWUtil, mesaj 0x203. Yazma (0x203, 1, seviye), sessiz (0x203, 0, 0/1), sorma (0x203, 0xff).
 * Gelen mesajda arg1 seviye (en üst biti: sessizde), arg2 üst sınır (en üst biti: sorulan soruya cevap).
 */
@SuppressLint("PrivateApi", "StaticFieldLeak")
object Tw {
    private const val MODE = 0x102
    private const val POWER = 0x202
    private const val VOL = 0x203
    private const val LIGHT = 0x204
    private const val VOLT = 0x50c
    private var util: Any? = null
    private var w2: java.lang.reflect.Method? = null
    private var w3: java.lang.reflect.Method? = null
    var volume = -1; private set
    var max = 0; private set
    var mute = false; private set
    val ready get() = max > 0 && volume >= 0

    /** Akü voltajı; teyp bildirmediyse null. */
    var volts: Float? = null; private set
    /** 0-10; bilinmiyorsa -1. Teyp 10'dan büyüğünü yok sayar. */
    const val LIGHT_MAX = 10
    var light = -1; private set
    private var lightNight = false

    private val h = object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(m: Message) {
            when (m.what) {
                POWER -> return Car.power(m.arg1)
                MODE -> {
                    if (m.arg2 !in 0..2) return
                    if (m.arg2 != mode) { mode = m.arg2; ZLink.mark("Teybin parlaklık kipi: ${listOf("otomatik", "gündüz", "gece")[mode]}") }
                    if (Prefs.sameLight && mode == 0) setMode(1)
                    return
                }
                VOL -> {
                    val first = !ready; val v = m.arg1 and 0xffff
                    // Kaydırırken teybin geriden gelen cevapları çubuğu geri çekmesin
                    if (SystemClock.uptimeMillis() - setAt > 400) volume = v
                    max = m.arg2 and 0xffff; mute = m.arg1 < 0
                    if (first) ZLink.note("Teyp sesi: $volume/$max sessiz=$mute")
                    // En üst bit yoksa ses tuşla değişti: teyp kendi penceresini açar, bizimki onu örter
                    if (!first && m.arg2 >= 0) VolumePopup.show()
                    if (first) VolumePopup.prepare()
                    VolumePopup.update()
                }
                LIGHT -> {
                    if (light < 0) ZLink.note("Teyp parlaklığı: gece=${m.arg1} değer=${Integer.toHexString(m.arg2)}")
                    val was = light; val night = m.arg1 == 1; val turned = light < 0 || night != lightNight; lightNight = night; Car.light(night)
                    val day = m.arg2 and 0xff; val dark = m.arg2 shr 8 and 0xff
                    if (turned) ZLink.mark("Parlaklık bilgisi: gece=${m.arg1} gündüz değeri=$day gece değeri=$dark")
                    // Kaydırırken gelen eski değer çubuğu geri çekmesin
                    if (SystemClock.uptimeMillis() - lightAt > 1000) {
                        light = if (if (mode > 0) mode == 2 else night) dark else day
                        if (turned) level(day) else if (light != was && Prefs.bright > 0) Prefs.bright = light.coerceAtLeast(1) // teybin kendi ayarından değişti
                    }
                    if (light == was) return
                }
                VOLT -> {
                    val b = m.obj as? ByteArray ?: return
                    if (m.arg1 != 0 || b.size < 2 || b[0] < 0) return
                    val v = ((b[0].toInt() and 0x7f) * 256 + (b[1].toInt() and 0xff)) / 100f
                    if (volts == null) ZLink.note("Akü: $v V")
                    val was = volts; volts = v.takeIf { it in 5f..20f }
                    if (volts == was) return
                }
            }
            ZLink.unitChanged()
        }
    }

    fun init(c: Context) {
        // Üreticinin yerel kodu çökerse ana ekran açılıp kapanmasın: art arda 3 açılış yarım kalırsa bir daha denenmez.
        // Teybin elektriği açılışta kesilirse de yarım kalır, bu yüzden tek sefer yetmez. Yeni sürüm sayacı sıfırlar.
        val p = c.getSharedPreferences("tw2", Context.MODE_PRIVATE)
        val v = c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
        val tries = if (p.getLong("v", 0) == v) p.getInt("tries", 0) else 0
        if (tries >= 3) return ZLink.note("Teyp sesi kapalı: art arda 3 kez yarım kaldı")
        fun mark(n: Int) = p.edit().putLong("v", v).putInt("tries", n).commit()
        try {
            val k = Class.forName("android.tw.john.TWUtil")
            mark(tries + 1)
            val u = k.getConstructor().newInstance()
            val r = k.getMethod("open", ShortArray::class.java).invoke(u, shortArrayOf(MODE.toShort(), POWER.toShort(), VOL.toShort(), LIGHT.toShort(), VOLT.toShort())) as Int
            if (r != 0) { ZLink.note("Teyp sesi açılamadı: $r"); mark(0); return }
            k.getMethod("addHandler", String::class.java, Handler::class.java).invoke(u, "i20", h)
            k.getMethod("start").invoke(u)
            val i = Int::class.javaPrimitiveType
            w2 = k.getMethod("write", i, i); w3 = k.getMethod("write", i, i, i); util = u
            w2!!.invoke(u, VOL, 0xff); w2!!.invoke(u, MODE, 0xff); w2!!.invoke(u, LIGHT, 0xff)
            h.postDelayed({ mark(0) }, 1500)
        } catch (_: ClassNotFoundException) { // Topway değil
            if (c.applicationInfo.flags and 2 != 0 && java.io.File(c.filesDir, "demo").exists()) { volume = 16; max = 40; light = 8; volts = 14.3f; ZLink.unitChanged()
                // Emülatörde teybin mesajlarını taklit eder; yalnızca hata ayıklama sürümünde
                c.registerReceiver(object : android.content.BroadcastReceiver() { override fun onReceive(c: Context, i: android.content.Intent) {
                    when (i.getIntExtra("what", 0)) { -1 -> return ZLink.demo(i.getIntExtra("a", 0), i.getIntExtra("b", 0)); -2 -> return MediaService.demo(c) }
                    h.sendMessage(h.obtainMessage(i.getIntExtra("what", 0), i.getIntExtra("a", 0), i.getIntExtra("b", 0))) } }, android.content.IntentFilter("com.i20.launcher.TW")) }
        } catch (e: Throwable) { ZLink.note("Teyp sesi kullanılamıyor: ${e.cause ?: e}"); mark(0) }
    }

    /** Teybin parlaklık kipi; bilinmiyorsa -1. */
    private var mode = -1
    private var modeAt = -60_000L
    /** Otomatik kipte teyp, gece değeri gündüzle aynı olsa bile farla ekranı kısıyor; "hep gündüz" kipinde kısmaz. */
    private fun setMode(v: Int) {
        // Teyp yazdığımızı kabul etmezse her cevapta yeniden yazıp durma
        if (util == null || SystemClock.uptimeMillis() - modeAt < 30_000) return
        modeAt = SystemClock.uptimeMillis(); call { w3?.invoke(util, MODE, 1, v); w2?.invoke(util, MODE, 0x80); w2?.invoke(util, MODE, 0xff) }
    }
    /** Ayar değişti: açıksa hep gündüz, kapalıysa teybin otomatik kipi. */
    fun keepLight(on: Boolean) { Prefs.sameLight = on; modeAt = -60_000L; setMode(if (on) 1 else 0) }

    private var lightAt = -10_000L
    fun askLight() { if (util != null) call { w2?.invoke(util, LIGHT, 0xff) } }
    private var setAt = -10_000L
    private var sentAt = 0L
    private val send = Runnable { sentAt = SystemClock.uptimeMillis(); call { w3?.invoke(util, VOL, 1, volume) } }
    private val ask = Runnable { call { w2?.invoke(util, VOL, 0xff) } }
    /** Ekranda hemen değişir; teybe en çok 50 ms'de bir, son değer gönderilir. Bitince gerçek değer sorulur. */
    fun set(v: Int) {
        if (!ready) return
        volume = v.coerceIn(0, max); setAt = SystemClock.uptimeMillis()
        h.removeCallbacks(send); h.postDelayed(send, (sentAt + 50 - setAt).coerceAtLeast(0))
        h.removeCallbacks(ask); h.postDelayed(ask, 600)
        VolumePopup.update(); ZLink.unitChanged()
    }
    /** Ekran tamamen kararmasın diye alt sınır var. */
    fun setLight(v: Int) {
        if (light < 0) return
        lightAt = SystemClock.uptimeMillis(); light = v.coerceIn(1, LIGHT_MAX); Prefs.bright = light // teyp yazmaya cevap vermiyor, değeri biz tutarız
        write()
    }
    /** Teybin gece ve gündüz için ayrı parlaklığı var. İkisi aynı tutulunca far yanınca değer düşmez; içinde olunan durum en son yazılır. */
    private fun write() { val n = if (lightNight) 1 else 0; call { if (Prefs.sameLight) w3?.invoke(util, LIGHT, 1 - n, light); w3?.invoke(util, LIGHT, n, light) } }
    /** Far yandı ya da söndü: kullanıcının seçtiği parlaklığa dön. */
    private fun level(day: Int) {
        if (!Prefs.sameLight) return
        val v = (if (Prefs.bright > 0) Prefs.bright else day).coerceIn(1, LIGHT_MAX); if (v == light) return
        ZLink.mark("Parlaklık $light yerine $v yapıldı"); light = v; lightAt = SystemClock.uptimeMillis(); write()
    }
    fun toggleMute() { if (ready) call { w3?.invoke(util, VOL, 0, if (mute) 0 else 1) } }
    private fun call(f: () -> Unit) { try { f() } catch (e: Exception) { ZLink.note("Teyp sesi yazılamadı: ${e.cause ?: e}") } }
}
