package com.i20.launcher

import java.util.concurrent.TimeUnit

/**
 * Android, USB kablosu takılı değilken adb izin penceresini hemen kapatır; service.adb.tcp.port doluysa kapatmaz.
 * Bu ayarı uygulama yetkisiyle yazmayı dener. Sistem izin vermezse hiçbir şey değişmez; teyp yeniden başlayınca silinir.
 */
object Adb {
    private const val PORT = "service.adb.tcp.port"
    private fun run(vararg c: String): String = try {
        val p = ProcessBuilder(*c).redirectErrorStream(true).start()
        if (!p.waitFor(3, TimeUnit.SECONDS)) { p.destroy(); "zaman aşımı" } else p.inputStream.bufferedReader().readText().trim()
    } catch (e: Exception) { "hata: ${e.message}" }

    fun port() = run("getprop", PORT)
    /** Teybin zaten açtığı port korunur. */
    fun prepare(): Boolean {
        val out = run("setprop", PORT, "5100"); val now = port()
        ZLink.note("adb hazırlama: port=[$now] ${out.take(160)}")
        return now == "5100"
    }
    fun dump() = run("getprop").lines().filter { Regex("adb|usb|debuggable|ro\\.secure|selinux|platform", RegexOption.IGNORE_CASE).containsMatchIn(it) }.joinToString("\n") { "  $it" }
}
