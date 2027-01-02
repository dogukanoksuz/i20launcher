package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings

/**
 * Teybin CarPlay Wi-Fi ağını uyanışta erkenden açar. ZLink ağı ancak telefon Bluetooth'tan bağlanınca açıyor ve ~1,5 sn bekletiyor.
 * Ağın adına ve şifresine dokunmaz. Yalnızca teyp uyanıp uçak modunu kapattıktan sonra, bir kez dener; telefon gelmezse kapatır.
 */
@SuppressLint("StaticFieldLeak", "PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
object Hotspot {
    private const val OFF = 11
    private const val ON = 13
    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private var ours = false
    private var wasAirplane = false

    fun allowed(c: Context) = Settings.System.canWrite(c)
    private fun airplane() = Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1

    fun init(c: Context) {
        app = c.applicationContext; wasAirplane = airplane()
        app.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.AIRPLANE_MODE_ON), false, object : ContentObserver(main) {
            override fun onChange(self: Boolean) {
                val now = airplane(); val opened = wasAirplane && !now; wasAirplane = now
                if (now) { Car.save(); main.removeCallbacksAndMessages(null); ours = false } else if (opened) wake()
            }
        })
    }

    private fun wake() {
        if (!Prefs.earlyWifi || !Prefs.autoConnect || Prefs.zlink == null || !Prefs.wireless || !allowed(app) || !ZLink.justWoke) return
        val t = SystemClock.elapsedRealtime(); val wifi = app.getSystemService(WifiManager::class.java)
        // Wi-Fi yongası Bluetooth ile ortak: önce sistem Wi-Fi'yi kendisi toparlasın
        main.postDelayed(object : Runnable { override fun run() {
            if (airplane() || ZLink.stage >= 2 || ZLink.state == ZLink.State.CONNECTED) return
            if (!wifi.isWifiEnabled) { if (SystemClock.elapsedRealtime() - t < 6000) main.postDelayed(this, 200) else ZLink.note("Wi-Fi ağı erken açılmadı: Wi-Fi kapalı"); return }
            if (ap(wifi) != OFF) return ZLink.note("Wi-Fi ağı zaten açılıyor: ${ap(wifi)}")
            open(wifi)
        } }, 800)
    }

    private fun open(wifi: WifiManager) {
        val t = SystemClock.elapsedRealtime()
        try {
            val c = Class.forName("android.net.ConnectivityManager\$OnStartTetheringCallback")
            ConnectivityManager::class.java.getMethod("startTethering", Int::class.java, Boolean::class.java, c, Handler::class.java)
                .invoke(app.getSystemService(ConnectivityManager::class.java), 0, false, TetherCallback { ours = false; ZLink.note("Wi-Fi ağı açılamadı") }, main)
        } catch (e: Throwable) { return ZLink.note("Wi-Fi ağı açılamadı: ${(e.cause ?: e)}") }
        ours = true; ZLink.note("CarPlay Wi-Fi ağı erkenden açılıyor")
        main.postDelayed(object : Runnable { override fun run() {
            val s = ap(wifi)
            if (s == ON) ZLink.note("CarPlay Wi-Fi ağı hazır: ${SystemClock.elapsedRealtime() - t} ms") else if (ours && SystemClock.elapsedRealtime() - t < 8000) main.postDelayed(this, 200)
        } }, 200)
        main.postDelayed(::giveBack, 30_000)
    }

    /** Telefon bulundu: ağ artık ZLink'in. Bağlantı sonra kopsa da kapatılmaz, yoksa yeniden bağlanamaz. */
    fun phoneFound() { ours = false }
    /** Telefon gelmediyse ağı kapat: teyp kendi Wi-Fi'sine dönebilsin. Telefon bulunduysa ağ artık ZLink'indir. */
    private fun giveBack() {
        if (!ours) return
        ours = false
        if (ZLink.stage >= 2 || ZLink.state == ZLink.State.CONNECTED) return
        try { ConnectivityManager::class.java.getMethod("stopTethering", Int::class.java).invoke(app.getSystemService(ConnectivityManager::class.java), 0); ZLink.note("Telefon gelmedi, Wi-Fi ağı kapatıldı") }
        catch (e: Throwable) { ZLink.note("Wi-Fi ağı kapatılamadı: ${(e.cause ?: e)}") }
    }

    private fun ap(w: WifiManager) = try { WifiManager::class.java.getMethod("getWifiApState").invoke(w) as Int } catch (e: Exception) { -1 }
}
