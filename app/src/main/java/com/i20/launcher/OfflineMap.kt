package com.i20.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.location.Location
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import java.util.zip.Inflater
import kotlin.math.*

/**
 * İnternetsiz Türkiye haritası. assets/harita.bin, OpenStreetMap verisinden tools/harita/harita.cpp ile üretilir (ODbL).
 * Dosya 13. yakınlık karelerinden oluşur; her karede 4096 birim vardır. Kareler ayrı iş parçacığında resme çevrilir, ekranda yalnızca resimler kaydırılır.
 */
object OfflineMap {
    const val EXT = 4096
    const val SIDE = 8192.0 * EXT
    /** Bir karenin bu kadar parçaya bölünmüş hali yakın görünümde kullanılır. */
    const val PARTS = 4
    class Road(val kind: Int, val name: String, val p: ShortArray)
    class Place(val x: Double, val y: Double, val kind: Int, val name: String)
    class Tile(val sea: Boolean, val areas: List<Path>, val roads: List<Road>, val places: List<Place>)
    private val EMPTY = Tile(false, List(4) { Path() }, emptyList(), emptyList())

    private var buf: ByteBuffer? = null
    private var x0 = 0; private var y0 = 0; private var nx = 0; private var ny = 0
    private var opened = false
    @Synchronized private fun open(): ByteBuffer? {
        if (!opened) { opened = true
            try {
                App.instance.assets.openFd("harita.bin").use { f -> f.createInputStream().channel.use { c -> buf = c.map(FileChannel.MapMode.READ_ONLY, f.startOffset, f.length).order(ByteOrder.LITTLE_ENDIAN) } }
                val b = buf!!; x0 = b.getInt(8); y0 = b.getInt(12); nx = b.getInt(16); ny = b.getInt(20)
            } catch (e: Exception) { ZLink.note("Harita açılamadı: ${e.message}"); buf = null } }
        return buf
    }
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor { Thread(it, "harita").apply { priority = Thread.MIN_PRIORITY } }
    private val tiles = lru<Long, Tile>(9) {}
    private fun <K, V> lru(n: Int, gone: (V) -> Unit) = object : LinkedHashMap<K, V>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<K, V>) = (size > n).also { if (it) gone(e.value) } }

    /** Yalnızca harita iş parçacığından çağrılır. */
    private fun tile(x: Int, y: Int): Tile = tiles.getOrPut(x.toLong() shl 32 or y.toLong()) { read(x, y) }
    private fun read(tx: Int, ty: Int): Tile {
        val b = open() ?: return EMPTY; val i = tx - x0; val j = ty - y0; if (i < 0 || j < 0 || i >= nx || j >= ny) return EMPTY
        val at = 24 + 4 * (j * nx + i); val from = b.getInt(at); val n = b.getInt(at + 4) - from; if (n <= 4) return EMPTY
        val zip = ByteArray(n - 4); (b.duplicate() as java.nio.Buffer).also { it.position(from + 4) }.let { (it as ByteBuffer).get(zip) }
        val d = ByteArray(b.getInt(from)); Inflater().apply { setInput(zip); inflate(d); end() }
        var p = 0
        fun v(): Int { var r = 0; var s = 0; while (true) { val q = d[p++].toInt(); r = r or (q and 127 shl s); if (q >= 0) return r; s += 7 } }
        fun z(): Int { val q = v(); return q ushr 1 xor -(q and 1) }
        fun str(): String { val l = v(); p += l; return String(d, p - l, l) }
        val sea = d[p++].toInt() == 1; val names = arrayOfNulls<String>(v() + 1); names[0] = ""; for (k in 1 until names.size) names[k] = str()
        val areas = List(4) { Path().apply { fillType = Path.FillType.EVEN_ODD; repeat(v()) { val c = v(); var x = 0; var y = 0; for (k in 0 until c) { x += z(); y += z(); if (k == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat()) }; close() } } }
        val roads = List(v()) { val k = d[p++].toInt(); val name = names[v()]!!; val c = v(); var x = 0; var y = 0; val a = ShortArray(c * 2); for (q in 0 until c) { x += z(); y += z(); a[q * 2] = x.toShort(); a[q * 2 + 1] = y.toShort() }; Road(k, name, a) }
        val places = List(v()) { val k = d[p++].toInt(); val x = v(); val y = v(); Place(tx.toDouble() * EXT + x, ty.toDouble() * EXT + y, k, str()) }
        return Tile(sea, areas, roads, places)
    }

    // ---- Kare resimleri. parts=1 uzak, PARTS yakın görünüm. Ana ekran ve bağlanma örtüsü aynı resimleri paylaşır.
    data class Key(val parts: Int, val x: Int, val y: Int)
    private val shots = HashMap<Key, Bitmap>(); private val used = HashMap<Key, Long>(); private val asked = HashSet<Key>()
    private val spare = ArrayList<Bitmap>()
    private const val PX = 768
    val watchers = LinkedHashSet<View>()
    /** Hazırsa resmi verir, değilse ister; gelince görünümler yenilenir. */
    fun shot(k: Key): Bitmap? {
        shots[k]?.let { used[k] = SystemClock.uptimeMillis(); return it }
        if (asked.size < 24 && asked.add(k)) { val b = spare.removeLastOrNull(); io.execute { val r = try { draw(k, b) } catch (e: Throwable) { ZLink.note("Harita karesi çizilemedi: ${e.message}"); null }
            main.post { asked -= k; if (r != null) { shots[k] = r; used[k] = SystemClock.uptimeMillis(); trim(); watchers.forEach { it.invalidate() } } } } }
        return null
    }
    private fun trim() { while (shots.size > 26) { val old = used.minByOrNull { it.value }!!; if (SystemClock.uptimeMillis() - old.value < 1500) return; shots.remove(old.key)?.let { if (spare.size < 3) spare += it }; used.remove(old.key) } }
    /** Harita ekrandan kalkınca belleği boşaltır. */
    fun release() { if (watchers.isEmpty()) { shots.clear(); used.clear(); spare.clear(); io.execute { tiles.clear() } } }

    private val WIDE = floatArrayOf(28f, 23f, 18f, 14f, 11f, 7.5f, 16f)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val ground = 0xFF181821.toInt()
    private fun draw(k: Key, reuse: Bitmap?): Bitmap {
        val b = reuse ?: Bitmap.createBitmap(PX, PX, Bitmap.Config.RGB_565); val g = Canvas(b)
        val t = tile(Math.floorDiv(k.x, k.parts), Math.floorDiv(k.y, k.parts)); val water = 0xFF1B2D44.toInt()
        g.drawColor(if (t.sea) water else ground); val s = PX * k.parts / EXT.toFloat(); val part = EXT / k.parts
        g.scale(s, s); g.translate(-Math.floorMod(k.x, k.parts) * part.toFloat(), -Math.floorMod(k.y, k.parts) * part.toFloat())
        pen.style = Paint.Style.FILL
        for ((i, c) in listOf(0xFF212029, 0xFF182C29, water.toLong(), water.toLong()).withIndex()) { pen.color = c.toInt(); g.drawPath(t.areas[i], pen) }
        pen.style = Paint.Style.STROKE
        val by = arrayOfNulls<Path>(7) // sınıf başına tek yol: küçükten büyüğe çizilir
        val x0 = Math.floorMod(k.x, k.parts) * part - 40; val y0 = Math.floorMod(k.y, k.parts) * part - 40; val x1 = x0 + part + 80; val y1 = y0 + part + 80
        for (r in t.roads) { val p = r.p; var a = 32767; var c = 32767; var e = -32768; var f = -32768; for (i in p.indices step 2) { a = min(a, p[i].toInt()); e = max(e, p[i].toInt()); c = min(c, p[i + 1].toInt()); f = max(f, p[i + 1].toInt()) }
            if (e < x0 || a > x1 || f < y0 || c > y1) continue; val q = by[r.kind] ?: Path().also { by[r.kind] = it }; q.moveTo(p[0].toFloat(), p[1].toFloat()); for (i in 2 until p.size step 2) q.lineTo(p[i].toFloat(), p[i + 1].toFloat()) }
        for (i in intArrayOf(6, 5, 4, 3, 2, 1, 0)) { val q = by[i] ?: continue; pen.strokeWidth = max(WIDE[i], (if (i == 5) 1.1f else 2f) / s)
            pen.color = (when (i) { 6 -> water.toLong(); 5 -> 0xFF30353C; 4 -> 0xFF3B4149; 3, 2 -> 0xFF4A515B; else -> 0xFF616A78}).toInt(); g.drawPath(q, pen) }
        return b
    }

    // ---- Konumun çevresi: üzerinde bulunulan yol ve yakındaki yer adları
    class Around(val road: String, val places: List<Place>, val covered: Boolean)
    fun around(x: Double, y: Double, done: (Around) -> Unit) = io.execute {
        val r = try { near(x, y) } catch (e: Throwable) { ZLink.note("Harita okunamadı: ${e.message}"); Around("", emptyList(), false) }; main.post { done(r) } }
    private fun near(x: Double, y: Double): Around {
        val tx = (x / EXT).toInt(); val ty = (y / EXT).toInt(); val t = tile(tx, ty); val px = (x - tx.toDouble() * EXT).toFloat(); val py = (y - ty.toDouble() * EXT).toFloat()
        var best = 34f; var road = ""
        for (r in t.roads) { if (r.name.isEmpty() || r.kind > 5) continue; val p = r.p; for (i in 0 until p.size - 2 step 2) { val ax = p[i].toFloat(); val ay = p[i + 1].toFloat(); val dx = p[i + 2] - ax; val dy = p[i + 3] - ay
            val u = (((px - ax) * dx + (py - ay) * dy) / max(dx * dx + dy * dy, 1f)).coerceIn(0f, 1f); val d = hypot(px - ax - u * dx, py - ay - u * dy) + r.kind * 1.2f; if (d < best) { best = d; road = r.name } } }
        val l = ArrayList<Place>(); var any = false; for (j in -1..1) for (i in -1..1) { val q = tile(tx + i, ty + j); l += q.places; any = any || q.roads.isNotEmpty() }
        l.sortBy { it.kind }; return Around(road, l, any)
    }
    fun x(lon: Double) = (lon + 180) / 360 * SIDE
    fun y(lat: Double): Double { val s = sin(Math.toRadians(lat)); return (.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * SIDE }
}

/** Gidiş yönüne dönen eğik harita. Araç dururken yeniden çizilmez. [low]: konum işaretinin alttan uzaklığı. */
@SuppressLint("ViewConstructor")
class MapView(c: Context, private val p: Palette, private val low: Int) : View(c) {
    private val u = resources.displayMetrics.density
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val haze = Paint(); private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var lat = 0.0; private var x = 0.0; private var y = 0.0; private var turn = 0f; private var scale = 1.1f
    private var fx = 0.0; private var fy = 0.0; private var fturn = 0f; private var fscale = 1.1f
    private var gx = 0.0; private var gy = 0.0; private var gturn = 0f; private var gscale = 1.1f
    private var t0 = 0L; private var moving = false; private var fixedAt = 0L
    private var around = OfflineMap.Around("", emptyList(), true); private var askedAt = 0L
    /** Konum yokken yazılacak açıklama */
    var hint = ""
        set(v) { if (v != field) { field = v; invalidate() } }
    /** Sağ altta müzik kartının kapladığı en ve boy; oraya yer adı yazılmaz. */
    var covered: Pair<Int, Int>? = null
    // ---- Buzlu cam: haritanın sekizde bir küçük kopyası her karede bulanıklaştırılır, kartların altına yayılır.
    // Android 10'da hazır bulanıklık yok. Kopya yaklaşık 106x74 nokta olduğu için işlemciyi yormaz.
    private class Pane(val v: View, val r: Float)
    private val panes = ArrayList<Pane>()
    /** [v] haritanın üstünde durur; altına cam çizilir. Haritayla aynı kapta olmalı. */
    fun frost(v: View, r: Int) { panes += Pane(v, r * u) }
    private var small = arrayOfNulls<Bitmap>(2); private var turnOf = 0; private var ink1 = IntArray(0); private var ink2 = IntArray(0)
    private val soft = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1.7f, 0f, 0f, 0f, -8f, 0f, 1.7f, 0f, 0f, -8f, 0f, 0f, 1.7f, 0f, -8f, 0f, 0f, 0f, 1f, 0f))) }
    private val SMALL = .125f / u
    /** Bulanık kopyayı hazırlar. İki resim sırayla kullanılır: ekran kartı öncekini okurken üstüne yazılmasın. */
    private fun blur(paint: (Canvas) -> Unit) {
        val w = (width * SMALL).toInt() + 1; val h = (height * SMALL).toInt() + 1; turnOf = 1 - turnOf
        val b = small[turnOf]?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { small[turnOf] = it }
        val g = Canvas(b); g.drawColor(OfflineMap.ground); paint(g)
        if (ink1.size != w * h) { ink1 = IntArray(w * h); ink2 = IntArray(w * h) }
        b.getPixels(ink1, 0, w, 0, 0, w, h); repeat(3) { spread(ink1, ink2, w, h); spread(ink2, ink1, h, w) }; b.setPixels(ink1, 0, w, 0, 0, w, h)
        soft.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(1 / SMALL, 1 / SMALL) }) }
    }
    /** Satır boyunca 5 noktalık ortalama; sonucu çevirerek yazar, ikinci geçiş sütunları halleder. */
    private fun spread(a: IntArray, o: IntArray, w: Int, h: Int) {
        for (y in 0 until h) { val l = y * w; var cr = 0; var cg = 0; var cb = 0
            for (i in -2..2) { val c = a[l + i.coerceIn(0, w - 1)]; cr += c shr 16 and 255; cg += c shr 8 and 255; cb += c and 255 }
            for (x in 0 until w) { o[x * h + y] = (0xFF shl 24) or (cr / 5 shl 16) or (cg / 5 shl 8) or cb / 5
                val p = a[l + min(x + 3, w - 1)]; val q = a[l + max(x - 2, 0)]; cr += (p shr 16 and 255) - (q shr 16 and 255); cg += (p shr 8 and 255) - (q shr 8 and 255); cb += (p and 255) - (q and 255) } }
    }
    private fun frosted(g: Canvas, l: Float, t: Float, e: Float, b: Float, r: Float) {
        g.drawRoundRect(l, t, e, b, r, r, soft); fill.color = p.frost; g.drawRoundRect(l, t, e, b, r, r, fill)
        edge.strokeWidth = u; edge.shader = LinearGradient(0f, t, 0f, b, 0x4DFFFFFF, 0x1FFFFFFF, Shader.TileMode.CLAMP); val i = u / 2; g.drawRoundRect(l + i, t + i, e - i, b - i, r - i, r - i, edge)
    }
    private val stale = Runnable { invalidate() }
    private val credit = Runnable { invalidate() }
    private companion object { var creditUntil = 0L }
    /** Sıradaki kare; tek olmalı, yoksa her konumda çizim hızlanır. */
    private val next = Runnable { invalidate() }

    val heading get() = gturn
    /** Bilinen son yer; GPS gelene kadar soluk işaretle durur. */
    fun startAt(la: Double, lo: Double) { lat = la; x = OfflineMap.x(lo); y = OfflineMap.y(la); gx = x; gy = y; turn = Prefs.turn; gturn = turn; look(); invalidate() }
    fun fix(l: Location) {
        val nx = OfflineMap.x(l.longitude); val ny = OfflineMap.y(l.latitude); val was = fixedAt; fixedAt = SystemClock.elapsedRealtime(); lat = l.latitude
        removeCallbacks(stale); postDelayed(stale, 6100)
        val far = hypot(nx - x, ny - y) * unit() > 400; val v = if (l.hasSpeed()) l.speed else 0f
        if (v > 2f) { val step = hypot(nx - gx, ny - gy) * unit(); if (l.hasBearing() && l.bearing != 0f) gturn = l.bearing else if (step > 5 && step < 400) gturn = Math.toDegrees(atan2(nx - gx, gy - ny)).toFloat() } // bazı alıcılar yön vermez
        gscale = if (v < 14f) 1.1f else (1.1f + (v - 14f) * .06f).coerceAtMost(2.3f)
        if (was == 0L || far) { x = nx; y = ny; gx = nx; gy = ny; turn = gturn; scale = gscale; moving = false; look(); invalidate(); return }
        if (hypot(nx - gx, ny - gy) * unit() < 2.5 && v < 1f && abs(gscale - scale) < .02f) { if (fixedAt - was > 6000) invalidate(); return } // dururken GPS titremesi çizdirmesin
        fx = x; fy = y; fturn = turn; fscale = scale; gx = nx; gy = ny; t0 = SystemClock.uptimeMillis(); moving = true; if (fixedAt - askedAt > 1900) look(); invalidate()
    }
    private fun unit() = 40075016.7 / OfflineMap.SIDE * cos(Math.toRadians(lat))
    private fun look() { askedAt = SystemClock.elapsedRealtime(); OfflineMap.around(gx, gy) { around = it; if (it.road.isNotEmpty() && fixedAt > 0) Prefs.road = it.road; tags.keys.retainAll(it.places.toSet()); invalidate() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); OfflineMap.watchers += this }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(stale); removeCallbacks(next); removeCallbacks(credit); OfflineMap.watchers -= this; postDelayed({ OfflineMap.release() }, 3000) }
    /** Köşeler kırpılmaz, sayfa rengiyle boyanır: eğik çizimde kırpma ekran kartını yoruyor. */
    private val corners = Path().apply { fillType = Path.FillType.EVEN_ODD }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { corners.rewind(); corners.fillType = Path.FillType.EVEN_ODD; corners.addRect(0f, 0f, w.toFloat(), h.toFloat(), Path.Direction.CW); val r = context.dp(20).toFloat(); corners.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), r, r, Path.Direction.CW)
        val g = OfflineMap.ground; haze.shader = LinearGradient(0f, 0f, 0f, h * .22f, intArrayOf(g, g, g and 0xFFFFFF), floatArrayOf(0f, .30f, 1f), Shader.TileMode.CLAMP) }

    private val m = Matrix(); private val q = Matrix(); private val f = FloatArray(9); private val pt = FloatArray(2); private val boxes = ArrayList<RectF>()
    override fun onDraw(g: Canvas) {
        if (moving) { val k = ((SystemClock.uptimeMillis() - t0) / 1050f).coerceAtMost(1f); x = fx + (gx - fx) * k; y = fy + (gy - fy) * k; scale = fscale + (gscale - fscale) * k
            val d = ((gturn - fturn) % 360 + 540) % 360 - 180; val e = min(1f, k * 1.4f); turn = fturn + d * e; if (k >= 1f) moving = false else { removeCallbacks(next); postDelayed(next, 58) } }
        val w = width.toFloat(); val h = height.toFloat(); g.drawColor(OfflineMap.ground); if (lat == 0.0) { note(g, hint); for (o in panes) if (o.v.isShown) { fill.color = p.row; g.drawRoundRect((o.v.left - left).toFloat(), (o.v.top - top).toFloat(), (o.v.right - left).toFloat(), (o.v.bottom - top).toFloat(), o.r, o.r, fill) }; fill.color = p.page; g.drawPath(corners, fill); return }
        // Dünya birimi -> ekran: konuma taşı, yöne döndür, geriye yatır
        val s = (unit() / scale * u).toFloat(); val d = 900f * u; val cx = w / 2; val cy = h - low * u
        f[0] = 1f; f[1] = -cx / d; f[2] = cx; f[3] = 0f; f[4] = .62f - cy / d; f[5] = cy; f[6] = 0f; f[7] = -1f / d; f[8] = 1f
        m.setValues(f); m.preRotate(-turn); m.preScale(s, s)
        val e = OfflineMap.EXT; val r = Math.toRadians(turn.toDouble()); val dx = sin(r); val dy = -cos(r); val un = unit()
        fun layer(g: Canvas, k: Float, parts: Int, reach: Double, back: Double) { val size = e / parts.toDouble(); val half = size * .71
            val ax = x + dx * reach / 2 / un; val ay = y + dy * reach / 2 / un; val rr = reach / un / 2 + size
            for (j in floor((ay - rr) / size).toInt()..floor((ay + rr) / size).toInt()) for (i in floor((ax - rr) / size).toInt()..floor((ax + rr) / size).toInt()) {
                val ox = (i + .5) * size - x; val oy = (j + .5) * size - y; val ahead = (ox * dx + oy * dy) * un; val side = abs(-ox * dy + oy * dx) * un; val hm = half * un
                if (ahead < -back - hm || ahead > reach + hm || side > hm + w / 2 * scale / u * (1 + max(0.0, ahead + hm) / (900 * scale)) * 1.02) continue
                val b = OfflineMap.shot(OfflineMap.Key(parts, i, j)) ?: continue
                q.set(m); q.preTranslate((i * size - x).toFloat(), (j * size - y).toFloat()); val z = (size / b.width).toFloat(); q.preScale(z, z); if (k != 1f) q.postScale(k, k); g.save(); g.concat(q); g.drawBitmap(b, 0f, 0f, pic); g.restore() } }
        fun tiles(g: Canvas, k: Float) { layer(g, k, 1, 4300.0, 250.0 * scale); layer(g, k, OfflineMap.PARTS, 900.0 * scale, 250.0 * scale) }
        tiles(g, 1f); blur { tiles(it, SMALL) }
        g.drawRect(0f, 0f, w, h * .22f, haze)
        // Yer adları dik yazılır; üst üste binen yazılmaz
        boxes.clear(); boxes += RectF(cx - 60 * u, cy - 40 * u, cx + 60 * u, cy + 74 * u); boxes += RectF(w - 74 * u, 0f, w, 126 * u) // işaret ve sağ üstteki düğmeler
        covered?.let { (a, b) -> boxes += RectF(w - a * u, h - b * u, w, h) }
        for (o in around.places) { pt[0] = (o.x - x).toFloat(); pt[1] = (o.y - y).toFloat(); val fwd = (pt[0] * dx + pt[1] * dy) * un; if (fwd < -200 || fwd > 4000) continue; m.mapPoints(pt); if (pt[0] < 40 * u || pt[0] > w - 40 * u || pt[1] < h * .13f || pt[1] > h - 30 * u) continue
            val t = tags.getOrPut(o) { tag(o) }; val b = RectF(pt[0] - t.width / 2f, pt[1] - t.height / 2f, pt[0] + t.width / 2f, pt[1] + t.height / 2f); if (b.left < 4 * u || b.right > w - 4 * u || boxes.any { RectF.intersects(it, b) }) continue; boxes += b
            g.drawBitmap(t, b.left, b.top, null) }
        val live = fixedAt > 0 && SystemClock.elapsedRealtime() - fixedAt < 6000; val blue = if (live) p.accent[1] else 0xFF8A9099.toInt()
        fill.color = 0x33000000; g.drawCircle(cx, cy + 2 * u, 24 * u, fill); fill.color = blue; g.drawCircle(cx, cy, 22 * u, fill); fill.color = -1; g.drawCircle(cx, cy, 18.5f * u, fill); fill.color = blue
        arrow.rewind(); arrow.moveTo(cx, cy - 11 * u); arrow.lineTo(cx + 9 * u, cy + 9 * u); arrow.lineTo(cx, cy + 5 * u); arrow.lineTo(cx - 9 * u, cy + 9 * u); arrow.close(); g.drawPath(arrow, fill)
        val say = if (!around.covered) "Bu bölgenin haritası yok" else hint.ifEmpty { around.road.ifEmpty { if (live) "" else Prefs.road } }; if (say.isNotEmpty()) pill(g, say, cx, cy + 46 * u, w)
        for (o in panes) if (o.v.isShown) frosted(g, (o.v.left - left).toFloat(), (o.v.top - top).toFloat(), (o.v.right - left).toFloat(), (o.v.bottom - top).toFloat(), o.r)
        fill.color = p.page; g.drawPath(corners, fill)
        // Kaynak yazısı açılışta 5 saniye görünür; kalıcı hali Ayarlar > Sistem'in altında
        if (creditUntil == 0L) creditUntil = SystemClock.elapsedRealtime() + 5000
        val rest = creditUntil - SystemClock.elapsedRealtime(); if (rest <= 0) return
        removeCallbacks(credit); postDelayed(credit, rest + 20)
        ink.typeface = Fonts[600]; ink.textSize = 11 * u; val a = ink.measureText("© OpenStreetMap") + 20 * u; frosted(g, 12 * u, 12 * u, 12 * u + a, 34 * u, 11 * u); ink.color = p.dim; g.drawText("© OpenStreetMap", 12 * u + a / 2, 27 * u, ink)
    }
    /** Kenarlıklı yazı her karede çizilince pahalı; bir kez resme çevrilir. */
    private val tags = HashMap<OfflineMap.Place, Bitmap>()
    private fun tag(o: OfflineMap.Place): Bitmap {
        ink.typeface = Fonts[if (o.kind < 3) 700 else 600]; ink.textSize = (if (o.kind < 2) 22 else if (o.kind == 2) 18 else 15) * u
        val b = Bitmap.createBitmap((ink.measureText(o.name) + 12 * u).toInt(), (ink.textSize * 1.6f).toInt(), Bitmap.Config.ARGB_8888); val g = Canvas(b); val x = b.width / 2f; val y = b.height * .68f
        ink.style = Paint.Style.STROKE; ink.strokeWidth = 4 * u; ink.color = OfflineMap.ground; g.drawText(o.name, x, y, ink); ink.style = Paint.Style.FILL; ink.color = 0xFFA3ABB8.toInt(); g.drawText(o.name, x, y, ink); return b
    }
    private val arrow = Path()
    private fun note(g: Canvas, s: String) = pill(g, s, width / 2f, height / 2f, width.toFloat())
    private fun pill(g: Canvas, s: String, x: Float, y: Float, w: Float) { ink.typeface = Fonts[600]; ink.textSize = 17 * u; val t = android.text.TextUtils.ellipsize(s, android.text.TextPaint(ink), w * .8f, android.text.TextUtils.TruncateAt.END).toString(); val a = ink.measureText(t) / 2 + 16 * u
        if (lat == 0.0) { fill.color = p.row; g.drawRoundRect(x - a, y - 17 * u, x + a, y + 17 * u, 17 * u, 17 * u, fill) } else frosted(g, x - a, y - 17 * u, x + a, y + 17 * u, 17 * u); ink.color = p.text; g.drawText(t, x, y + 6 * u, ink) }
}
