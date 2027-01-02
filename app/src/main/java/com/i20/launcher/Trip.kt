package com.i20.launcher

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

/**
 * Bu sürüşün mesafesi ve hızları, GPS'ten. CarPlay açıkken de saysın diye [TripService] dinler.
 * Marşta launcher kapatılsa da sürsün diye diske yazılır.
 */
object Trip {
    private val p by lazy { App.instance.getSharedPreferences("trip", Context.MODE_PRIVATE) }
    private var loaded = false
    private var from = 0L
    /** Metre ve m/sn */
    var meters = 0.0; private set
    var top = 0f; private set
    private var last: Location? = null
    /** Bunun altı (5 km/sa) sürüş sayılmaz. */
    private const val CRAWL = 5 / 3.6f
    /** Hızın gerçek sayılması için art arda gereken konum sayısı */
    private const val STEADY = 3
    private val speeds = ArrayDeque<Float>()
    private var pending = 0.0
    private var savedAt = 0L

    private fun load() { if (loaded) return; loaded = true; from = p.getLong("from", SystemClock.elapsedRealtime()); meters = p.getFloat("m", 0f).toDouble(); top = p.getFloat("top", 0f) }
    fun reset() { loaded = true; from = SystemClock.elapsedRealtime(); meters = 0.0; top = 0f; last = null; speeds.clear(); pending = 0.0; save() }
    /** [now]: süreç birazdan ölebilir, yazılana kadar bekle. */
    @SuppressLint("ApplySharedPref")
    fun save(now: Boolean = false) { load(); savedAt = SystemClock.elapsedRealtime(); p.edit().putLong("from", from).putFloat("m", meters.toFloat()).putFloat("top", top).let { if (now) it.commit() else it.apply() } }

    val millis: Long get() { load(); return (SystemClock.elapsedRealtime() - from).coerceAtLeast(0) }
    /** km/sa; henüz anlamlı değilse null */
    val average: Float? get() { val t = millis; return if (t < 60_000 || meters < 200) null else (meters / t * 3600).toFloat() }

    fun fix(l: Location) {
        load(); val v = if (l.hasSpeed()) l.speed else 0f
        val a = last; last = l
        // Yavaş sürünme ve dururken titreyen GPS yazılmaz
        if (v < CRAWL || v > 70f || l.hasAccuracy() && l.accuracy > 40) { speeds.clear(); pending = 0.0; return }
        speeds.addLast(v); if (speeds.size > STEADY) speeds.removeFirst()
        if (a != null) {
            val dt = (l.elapsedRealtimeNanos - a.elapsedRealtimeNanos) / 1e9; val d = a.distanceTo(l).toDouble()
            // Konum, hızın izin verdiğinden fazla atladıysa hızla hesapla; tünel gibi uzun boşlukta iki nokta arası alınır
            if (dt > 0) pending += if (dt < 3) min(d, v * dt * 1.5 + 3) else if (d / dt <= 70) d else 0.0
        }
        // Birkaç konum boyunca sürmeyen hız dalgalanması sayılmaz
        if (speeds.size < STEADY) return
        meters += pending; pending = 0.0; top = max(top, speeds.min())
        if (SystemClock.elapsedRealtime() - savedAt > 15_000) save()
    }

    @SuppressLint("NewApi")
    fun start() { try { App.instance.startForegroundService(Intent(App.instance, TripService::class.java)) } catch (e: Exception) { ZLink.note("Sürüş kaydı başlamadı: ${e.message}") } }
    fun stop() { if (loaded) save(); App.instance.stopService(Intent(App.instance, TripService::class.java)) }
}

class TripService : Service() {
    private var on = false
    private val gps = object : LocationListener {
        override fun onLocationChanged(l: Location) { Gps.fix(); Trip.fix(l) }
        override fun onProviderDisabled(p: String) {}
        override fun onProviderEnabled(p: String) {}
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
    }
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("trip", "Sürüş kaydı", NotificationManager.IMPORTANCE_MIN))
        startForeground(7, Notification.Builder(this, "trip").setSmallIcon(R.drawable.ic_car).setContentTitle("Sürüş kaydı").build())
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) { stopSelf(); return START_NOT_STICKY }
        val lm = getSystemService(LocationManager::class.java)
        if (!on && LocationManager.GPS_PROVIDER in lm.allProviders) { on = true; lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, gps); Gps.begin(); lm.registerGnssStatusCallback(Gps.sky, android.os.Handler(mainLooper)) }
        return START_NOT_STICKY
    }
    override fun onDestroy() { val lm = getSystemService(LocationManager::class.java); lm.removeUpdates(gps); lm.unregisterGnssStatusCallback(Gps.sky); super.onDestroy() }
}

/** GPS'in neden konum vermediği anlaşılsın diye uydu sayısı ve sinyal; bulma ve kopma anları kayda geçer. */
object Gps {
    private fun now() = SystemClock.elapsedRealtime()
    private var from = 0L
    private var fixAt = 0L
    private var had = false
    private var saidAt = 0L
    private var seen = 0
    private var used = 0
    /** En güçlü dört uydunun ortalaması, dB-Hz. Açık havada iyi bir antende 40 dolayıdır. */
    private var signal = 0

    fun begin() { from = now(); saidAt = from; had = false; fixAt = 0 }
    fun fix() {
        fixAt = now()
        if (!had) { had = true; ZLink.mark("GPS: konum ${(fixAt - from) / 1000} sn sonra bulundu, $sats") }
    }
    private val sats get() = "uydu $used/$seen, sinyal $signal"
    val sky = object : android.location.GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: android.location.GnssStatus) {
            val all = (0 until s.satelliteCount).map { s.getCn0DbHz(it) }.filter { it > 0 }.sortedDescending()
            seen = all.size; used = (0 until s.satelliteCount).count { s.usedInFix(it) }; signal = all.take(4).let { if (it.isEmpty()) 0 else it.average().toInt() }
            val t = now()
            if (had && t - fixAt > 10_000) { had = false; from = fixAt; saidAt = t; ZLink.mark("GPS: konum koptu, $sats") }
            else if (!had && t - saidAt > 60_000) { saidAt = t; ZLink.mark("GPS: ${(t - from) / 1000} sn'dir konum yok, $sats") }
        }
    }
    fun status() = when { from == 0L -> "Kapalı"; had && now() - fixAt < 10_000 -> "Konum var, $sats"; else -> "Aranıyor, $sats" }
}
