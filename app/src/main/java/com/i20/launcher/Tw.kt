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
 * Voltaj 0x50c: gelen bayt dizisinde ilk iki bayt, yüzde bir volt.
 * Ses: Android medya sesine hiç dokunmaz; teybin ses çubuğuyla aynı yolu kullanır:
 * android.tw.john.TWUtil, mesaj 0x203. Yazma (0x203, 1, seviye), sessiz (0x203, 0, 0/1), sorma (0x203, 0xff).
 * Gelen mesajda arg1 seviye (en üst biti: sessizde), arg2 üst sınır (en üst biti: sorulan soruya cevap).
 */
@SuppressLint("PrivateApi", "StaticFieldLeak")
object Tw {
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
                    lightNight = m.arg1 == 1; light = if (lightNight) m.arg2 shr 8 and 0xff else m.arg2 and 0xff
                }
                VOLT -> {
                    val b = m.obj as? ByteArray ?: return
                    if (m.arg1 != 0 || b.size < 2 || b[0] < 0) return
                    val v = ((b[0].toInt() and 0x7f) * 256 + (b[1].toInt() and 0xff)) / 100f
                    if (volts == null) ZLink.note("Akü: $v V")
                    volts = v.takeIf { it in 5f..20f }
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
            val r = k.getMethod("open", ShortArray::class.java).invoke(u, shortArrayOf(VOL.toShort(), LIGHT.toShort(), VOLT.toShort())) as Int
            if (r != 0) { ZLink.note("Teyp sesi açılamadı: $r"); mark(0); return }
            k.getMethod("addHandler", String::class.java, Handler::class.java).invoke(u, "i20", h)
            k.getMethod("start").invoke(u)
            val i = Int::class.javaPrimitiveType
            w2 = k.getMethod("write", i, i); w3 = k.getMethod("write", i, i, i); util = u
            w2!!.invoke(u, VOL, 0xff); w2!!.invoke(u, LIGHT, 0xff)
            h.postDelayed({ mark(0) }, 1500)
        } catch (_: ClassNotFoundException) { // Topway değil
            if (c.applicationInfo.flags and 2 != 0 && java.io.File(c.filesDir, "demo").exists()) { volume = 16; max = 40; light = 8; volts = 14.3f; ZLink.unitChanged() }
        } catch (e: Throwable) { ZLink.note("Teyp sesi kullanılamıyor: ${e.cause ?: e}"); mark(0) }
    }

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
        light = v.coerceIn(1, LIGHT_MAX) // teyp yazmaya cevap vermiyor, değeri biz tutarız
        call { w3?.invoke(util, LIGHT, if (lightNight) 1 else 0, light) }
    }
    fun toggleMute() { if (ready) call { w3?.invoke(util, VOL, 0, if (mute) 0 else 1) } }
    private fun call(f: () -> Unit) { try { f() } catch (e: Exception) { ZLink.note("Teyp sesi yazılamadı: ${e.cause ?: e}") } }
}
