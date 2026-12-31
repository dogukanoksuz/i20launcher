package com.i20.launcher

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/**
 * CarPlay'de çalan şarkının adı, sanatçısı ve süresi.
 *
 * ZLink bunları medya oturumuna yazmaz, ama arka plan servisi teybin içindeki 1555 kapısından (yalnızca 127.0.0.1) verir.
 * Paket: tür (u32) ve boy (u32), ikisi de küçük uçlu, ardından gövde. Tür 10 "şimdi çalan" bilgisidir; gövdesi iPhone'un
 * gönderdiği iAP2 alanlarıdır: boy (u16, başlık dahil), numara (u16), değer; hepsi büyük uçlu ve iç içe olabilir.
 * iPhone yalnızca değişeni gönderir, bu yüzden bağlantı iPhone bağlanmadan kurulmaya çalışılır. Buradan hiçbir şey yazılmaz.
 */
object PhoneSong {
    private const val PORT = 1555
    private const val SONG = 10
    private val main = Handler(Looper.getMainLooper())

    /** Aşağıdakiler yalnızca ana iş parçacığında değişir. */
    var title = ""; private set
    var artist = ""; private set
    var duration = 0L; private set
    /** null: iPhone bildirmedi */
    var playing: Boolean? = null; private set
    private var id: Long? = null
    private var elapsed = -1L; private var at = 0L
    val known get() = title.isNotBlank()
    val position: Long get() = if (elapsed < 0) 0 else (elapsed + if (playing == true) SystemClock.elapsedRealtime() - at else 0).coerceIn(0, maxOf(duration, 0))
    val timed get() = known && duration > 0 && elapsed >= 0

    private var worker: Thread? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var want = false
    /** Rapor için: bağlantının son durumu */
    @Volatile var status = "denenmedi"; private set

    /** Bağlantı durumu değiştikçe çağrılır. */
    fun check() {
        want = Prefs.zlink != null && (ZLink.state == ZLink.State.CONNECTING || ZLink.state == ZLink.State.CONNECTED)
        if (!want) { clear(); try { socket?.close() } catch (_: IOException) {} }
        else if (worker?.isAlive != true) worker = Thread(::loop, "sarki").apply { isDaemon = true; start() }
    }
    fun clear() { title = ""; artist = ""; duration = 0; playing = null; id = null; elapsed = -1 }

    private fun say(s: String) { if (s != status) { status = s; ZLink.note("Şarkı bağlantısı: $s") } }
    private fun loop() {
        var tries = 0
        while (want) {
            try {
                Socket().use { s -> socket = s; s.connect(InetSocketAddress("127.0.0.1", PORT), 2000); tries = 0; say("açık, bilgi bekleniyor"); read(DataInputStream(s.getInputStream().buffered())) }
            } catch (e: EOFException) { if (want) say("ZLink kapattı") }
            catch (e: Exception) { if (want) say(if (e is java.net.ConnectException || e is java.net.SocketTimeoutException) "kapalı" else "koptu: ${e.javaClass.simpleName}") }
            socket = null; tries++
            if (want) try { Thread.sleep(if (tries < 20) 1500 else 10_000) } catch (_: InterruptedException) { return }
        }
    }
    private fun read(d: DataInputStream) {
        val seen = HashSet<Int>()
        while (want) {
            val type = Integer.reverseBytes(d.readInt()); val size = Integer.reverseBytes(d.readInt())
            if (size < 0 || size > 1 shl 20) throw IOException("beklenmeyen paket: tür $type boy $size")
            val b = ByteArray(size); d.readFully(b)
            if (seen.add(type)) ZLink.note("Şarkı bağlantısı: tür $type paketi geldi ($size bayt)")
            if (type == SONG) { say("bilgi geliyor"); main.post { if (want) apply(b) } }
        }
    }

    // ---- Paket çözme
    private fun u(b: ByteArray, at: Int, n: Int): Long { var v = 0L; for (i in 0 until n) v = v shl 8 or (b[at + i].toLong() and 0xff); return v }
    /** Alanları gezer; bozuk bir boy görünce durur. */
    private fun fields(b: ByteArray, from: Int, to: Int, f: (id: Int, at: Int, n: Int) -> Unit) {
        var i = from
        while (i + 4 <= to) { val n = u(b, i, 2).toInt(); if (n < 4 || i + n > to) return; f(u(b, i + 2, 2).toInt(), i + 4, n - 4); i += n }
    }
    private fun text(b: ByteArray, at: Int, n: Int) = String(b, at, n, Charsets.UTF_8).substringBefore('\u0000').trim()

    private fun apply(b: ByteArray) {
        val was = Triple(title, artist, duration); val ran = playing
        var newId: Long? = null; var newTitle: String? = null; var newArtist: String? = null; var albumArtist: String? = null; var newDuration: Long? = null; var newElapsed: Long? = null
        fields(b, 0, b.size) { group, at, n ->
            if (group == 0) fields(b, at, at + n) { f, x, m -> when (f) {
                0 -> if (m == 8) newId = u(b, x, 8)
                1 -> newTitle = text(b, x, m)
                4 -> if (m == 4) newDuration = u(b, x, 4)
                12 -> newArtist = text(b, x, m)
                14 -> albumArtist = text(b, x, m)
            } } else if (group == 1) fields(b, at, at + n) { f, x, m -> when (f) {
                0 -> if (m == 1) playing = when (b[x].toInt()) { 1 -> true; 0, 2 -> false; else -> null }
                1 -> if (m == 4) newElapsed = u(b, x, 4)
            } }
        }
        // Çalma durumu değişince geçen süre o ana sabitlenir
        if (ran != playing && newElapsed == null && elapsed >= 0) { if (ran == true) elapsed += SystemClock.elapsedRealtime() - at; at = SystemClock.elapsedRealtime() }
        if (newId != null && newId != id) { id = newId; title = ""; artist = ""; duration = 0; elapsed = -1 }
        newTitle?.let { if (it != title && newDuration == null && title.isNotEmpty()) { duration = 0; elapsed = -1 }; title = it }
        (newArtist ?: albumArtist?.takeIf { artist.isEmpty() })?.let { artist = it }
        newDuration?.let { duration = it }
        newElapsed?.let { elapsed = it; at = SystemClock.elapsedRealtime() }
        if (was != Triple(title, artist, duration) || ran != playing || newElapsed != null) MediaService.onChange?.invoke()
    }
}
