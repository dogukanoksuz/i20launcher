package com.i20.launcher

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread

/** Araç modelleri bir kez, arka planda okunur; bağlanma örtüsü de aynı veriyi kullanır. */
object Meshes {
    class Part(val blend: Boolean, val v: ByteBuffer, val x: ByteBuffer, val count: Int)
    private val tasks = HashMap<String, FutureTask<List<Part>>>()
    @Synchronized private fun task(c: Context, f: String) = tasks.getOrPut(f) {
        FutureTask {
            val b = ByteBuffer.wrap(c.applicationContext.assets.open(f).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
            fun cut(n: Int): ByteBuffer { val d = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder()); val s = b.slice(); s.limit(n); d.put(s); d.position(0); b.position(b.position() + n); return d }
            List(b.int) { val blend = b.int == 1; val nv = b.int; val ni = b.int; Part(blend, cut(nv * 20), cut((ni + 1) / 2 * 4), ni) }
        }.also { t -> thread(name = f) { t.run() } }
    }
    fun preload(c: Context) { task(c, "car_lo.bin"); if (Prefs.quality != 3 && !(Prefs.quality == 0 && Prefs.autoQuality == 0)) task(c, "car_hi.bin") }
    fun ready(c: Context, f: String) = task(c, f).isDone
    fun get(c: Context, f: String): List<Part> = task(c, f).get()
}
