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
    private var savedAt = 0L

    private fun load() { if (loaded) return; loaded = true; from = p.getLong("from", SystemClock.elapsedRealtime()); meters = p.getFloat("m", 0f).toDouble(); top = p.getFloat("top", 0f) }
    fun reset() { loaded = true; from = SystemClock.elapsedRealtime(); meters = 0.0; top = 0f; last = null; save() }
    /** [now]: süreç birazdan ölebilir, yazılana kadar bekle. */
    @SuppressLint("ApplySharedPref")
    fun save(now: Boolean = false) { load(); savedAt = SystemClock.elapsedRealtime(); p.edit().putLong("from", from).putFloat("m", meters.toFloat()).putFloat("top", top).let { if (now) it.commit() else it.apply() } }

    val millis: Long get() { load(); return (SystemClock.elapsedRealtime() - from).coerceAtLeast(0) }
    /** km/sa; henüz anlamlı değilse null */
    val average: Float? get() { val t = millis; return if (t < 60_000 || meters < 200) null else (meters / t * 3600).toFloat() }

    fun fix(l: Location) {
        load(); val v = if (l.hasSpeed()) l.speed else 0f; if (v in top..70f) top = v
        val a = last; if (a == null) { last = l; return }
        val dt = (l.elapsedRealtimeNanos - a.elapsedRealtimeNanos) / 1e9; if (dt <= 0) return
        val d = a.distanceTo(l)
        if (d / dt > 70) { last = l; return } // GPS sıçraması
        if (v < 1f && d < 25) return // dururken titreme mesafe yazmasın
        meters += d; last = l
        if (SystemClock.elapsedRealtime() - savedAt > 15_000) save()
    }

    @SuppressLint("NewApi")
    fun start() { try { App.instance.startForegroundService(Intent(App.instance, TripService::class.java)) } catch (e: Exception) { ZLink.note("Sürüş kaydı başlamadı: ${e.message}") } }
    fun stop() { if (loaded) save(); App.instance.stopService(Intent(App.instance, TripService::class.java)) }
}

class TripService : Service() {
    private var on = false
    private val gps = object : LocationListener {
        override fun onLocationChanged(l: Location) = Trip.fix(l)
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
        if (!on && LocationManager.GPS_PROVIDER in lm.allProviders) { on = true; lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, gps) }
        return START_NOT_STICKY
    }
    override fun onDestroy() { getSystemService(LocationManager::class.java).removeUpdates(gps); super.onDestroy() }
}
