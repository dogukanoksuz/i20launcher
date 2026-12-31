package com.i20.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Outline
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ana ekranın tamamı. Hem launcher'da hem de ZLink'in bekleme ekranının üstünde ([cover]) aynı görünüm kullanılır;
 * böylece CarPlay gelene kadar kullanıcı launcher'dan hiç ayrılmamış gibi görür.
 *
 * Yerleşim: solda sürüş paneli, sağda uygulama alanı, altta tek sıra. Ölçüler 1280x720'ye göredir.
 * Uygulama listesi ve ayarlar da sağdaki alanda açılır; sürüş paneli ve alt sıra hep yerinde kalır.
 */
@android.annotation.SuppressLint("ViewConstructor")
class HomeView(c: Context, private val cover: Boolean) : FrameLayout(c) {
    private companion object {
        /** Son konum; örtüyle ortaktır. */
        var lastFix: Location? = null
        const val X = 430; const val Y = 48; const val W = 850; const val H = 592
        /** Sürüş kartı: solda, ekranın kırpılan kenarından biraz içeride */
        const val SX = 6; const val SW = 414; const val SH = 640
    }
    private val park = PhotoView(c); private val drive = PhotoView(c)
    private val ui = FrameLayout(c)
    /** Harita ve müzik kartları; üstlerine panel açılınca çizilmezler. */
    private var area = FrameLayout(c)
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var volt: TextView
    private lateinit var belt: View
    private var beltUntil = 0L
    private val speeds = ArrayList<SpeedView>()
    /** Teypten ya da saatten yeni bilgi gelince çalışır */
    private val live = ArrayList<() -> Unit>()
    /** Yalnız dururken ya da yalnız sürerken görünenler */
    private val parked = ArrayList<View>(); private val driven = ArrayList<View>()
    private var map: MapView? = null
    private var savedAt = 0L
    private lateinit var quick: QuickPanel
    private var apps: AppsPanel? = null
    private var settings: SettingsPanel? = null
    private lateinit var music: View
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var bar: SeekLine
    private lateinit var play: ImageView
    private lateinit var art: ImageView
    /** Şarkının geçen ve toplam süresi */
    private var times: Pair<TextView, TextView>? = null
    private lateinit var status: TextView
    private lateinit var mark: ImageView
    private lateinit var wait: ProgressBar
    private lateinit var tile: View
    private lateinit var info: View
    private var built = false
    private var look: Pair<Int, Int>? = null
    private lateinit var pal: Palette
    private val tr = Locale("tr", "TR")
    private val timeTick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { refresh() } }
    private var on = false
    private var offAt = 0L

    init {
        // Araç, sağdaki harita gibi yuvarlak köşeli bir kartın içinde durur
        addView(FrameLayout(context).apply {
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF121316.toInt(), 0xFF17191C.toInt(), 0xFF25282D.toInt())).apply { cornerRadius = context.dp(20).toFloat() }; clipToOutline = true
            addView(park, LayoutParams(context.dp(400), context.dp(333)).apply { leftMargin = context.dp(7); topMargin = context.dp(152) })
            addView(drive, LayoutParams(context.dp(SW), context.dp(631)).apply { topMargin = context.dp(SH - 631) }); drive.visibility = INVISIBLE
        }, LayoutParams(context.dp(SW), context.dp(SH)).apply { leftMargin = context.dp(SX) })
        addView(ui)
        if (!cover) reveal { postDelayed({ App.instance.unit() }, 350); ZLink.note("Arayüz hazır: ${SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()} ms") }
    }
    /** [drawn]: ilk kare ekranda. */
    fun reveal(drawn: () -> Unit) {
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean { viewTreeObserver.removeOnPreDrawListener(this); post { post(drawn) }; return true }
        })
        invalidate()
    }
    /** Örtü önceden, gizliyken hazırlanır. */
    fun prebuild(from: HomeView?) { refresh(); showStatus(); from?.let { moving = it.moving; view(true) } }

    fun start() {
        if (on) return
        on = true
        if (offAt > 0 && SystemClock.elapsedRealtime() - offAt > 60_000) closePanel()
        context.registerReceiver(timeTick, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        refresh(); showStatus(); startGps(); if (!cover) Trip.start()
    }
    fun stop() { if (!on) return; on = false; offAt = SystemClock.elapsedRealtime(); context.unregisterReceiver(timeTick); stopGps() }

    fun resume() {
        ui.animate().cancel(); ui.alpha = 1f
        readLocation(); refresh()
        if (App.woke) {
            App.woke = false
            ui.alpha = 0f; ui.animate().alpha(1f).setStartDelay(0).setDuration(350).withEndAction(null).start()
            if (Prefs.belt) { beltUntil = SystemClock.elapsedRealtime() + 10_000; showBelt(); ui.postDelayed(::showBelt, 10_100) }
        }
        showStatus(); settings?.resumed()
    }

    /** Launcher'daki görünümün kaldığı yerden sürer. */
    fun continueFrom(o: HomeView) { beltUntil = o.beltUntil; showBelt() }

    /** Her şeyi kapatıp haritaya döner. */
    fun closePanel() { if (built) { quick.close(); apps?.close(); settings?.close() } }
    /** Ekran başka uygulamaya geçerken: ayarlar açık kalır, izin verip dönülebilsin. */
    fun leaving() { if (built) { quick.close(); if (apps?.picking != true) apps?.close() } }
    /** Geri tuşu en üsttekini kapatır. */
    fun back() { if (!built) return; if (quick.shown) quick.close() else if (apps?.shown == true) apps?.close() else settings?.close() }
    fun appsChanged() { apps?.fill() }
    fun permissionsChanged() { settings?.build(); map?.hint = hint(); if (on) { startGps(); if (!cover) Trip.start() } }
    /** "settings", "apps" ya da "pick:zlink" gibi. Örtüdeyken launcher'a geçip orada açar. */
    fun open(what: String) {
        if (cover) { ZLink.leave(); context.startActivity(Intent(context, MainActivity::class.java).putExtra("open", what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        quick.close()
        when { what == "settings" -> { apps?.close(true); if (settings?.shown == true) settings?.close() else settings?.open() }
            what.startsWith("pick:") -> apps?.open(what.drop(5))
            else -> if (apps?.shown == true) apps?.close() else apps?.open(null) }
    }
    fun fadeOut(then: () -> Unit) { ui.animate().alpha(0f).setStartDelay(0).setDuration(350).withEndAction(then).start() }

    private fun go(i: Intent) { if (cover) ZLink.leave(); context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    /** Örtüde boş bir yere dokunmak ZLink'i gösterir: geri görüş kamerası altta kalırsa hemen açılabilsin. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!cover) { if (e.actionMasked == 2) pulled(e); return true }
        if (e.actionMasked == 0) { ZLink.note("Örtü elle kaldırıldı"); ZLink.leave() }
        return true
    }
    /** Üst bölgeden aşağı kaydırma hızlı ayarları açar. */
    private var x0 = 0f
    private var y0 = 0f
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (!built || quick.shown || apps?.shown == true || settings?.shown == true) return false
        if (e.actionMasked == 0) { x0 = e.x; y0 = e.y }
        return e.actionMasked == 2 && pulled(e)
    }
    private fun pulled(e: MotionEvent): Boolean {
        if (!built || quick.shown || y0 >= context.dp(150) || e.y - y0 <= context.dp(34) || e.y - y0 <= 1.4f * abs(e.x - x0)) return false
        quick.open(); return true
    }

    private fun showBelt() { belt.visibility = if (SystemClock.elapsedRealtime() < beltUntil) View.VISIBLE else View.GONE }

    // GPS hızı: yalnızca bu ekran açıkken dinlenir.
    private val gps = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            ui.removeCallbacks(lost); ui.postDelayed(lost, 4000)
            if (plausible(l) && kotlin.math.abs(l.longitude - Prefs.lon) > .2) keep(l)
            if (l.hasSpeed() && Prefs.speed) showSpeed(l.speed * 3.6f)
            if (plausible(l)) { lastFix = l; map?.fix(l); if (SystemClock.elapsedRealtime() - savedAt > 10_000) { savedAt = SystemClock.elapsedRealtime(); keep(l); map?.hint = hint() } }
        }
        override fun onProviderDisabled(p: String) = showSpeed(null)
        override fun onProviderEnabled(p: String) {}
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
    }
    private val lost = Runnable { showSpeed(null) }
    private fun startGps() {
        showSpeed(null); map?.hint = hint()
        if (!Prefs.speed && map == null) return
        if (context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val lm = context.getSystemService(LocationManager::class.java)
        if (LocationManager.GPS_PROVIDER in lm.allProviders) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, gps)
    }
    private fun stopGps() { context.getSystemService(LocationManager::class.java).removeUpdates(gps); ui.removeCallbacks(lost); keepPlace() }
    fun keepPlace() { lastFix?.let(::keep) }
    private fun showSpeed(v: Float?) {
        if (built) for (s in speeds) s.set(v?.roundToInt()?.toFloat())
        val k = v ?: 0f
        // Geri sayım her konumda baştan başlamasın: GPS saniyede bir 0 bildirir
        if (k > 5f) { ui.removeCallbacks(halt); halting = false; if (!moving) { moving = true; view() } } else if (moving && !halting) { halting = true; ui.postDelayed(halt, 8000) } // kırmızı ışıkta hemen değişmesin
    }

    // Araç dururken yandan, sürerken şeritlerin arasında arkadan görünür. Bağlanırken selektör yapan yandan görünüm kalır.
    private var moving = false
    private var halting = false
    private val halt = Runnable { halting = false; moving = false; view() }
    private var road: Boolean? = null
    private val blend = Glide(this)
    private fun view(now: Boolean = false) {
        val d = moving && !ZLink.busy; if (d == road) return; val first = road == null || now || !isAttachedToWindow; road = d
        live.forEach { it() }
        val show = driven + drive; val hide = parked + park; val (a, b) = if (d) show to hide else hide to show
        if (first) { blend.run(1) {}; for (v in a) { v.alpha = 1f; v.visibility = View.VISIBLE }; for (v in b) v.visibility = View.INVISIBLE; return }
        for (v in a) { v.alpha = 0f; v.visibility = View.VISIBLE }
        blend.run(450, { for (v in b) v.visibility = View.INVISIBLE }) { k -> for (v in a) v.alpha = k; for (v in b) v.alpha = 1 - k }
    }

    /** Teypten yeni ses, parlaklık veya voltaj geldi. */
    fun unitChanged() { if (built) live.forEach { it() } }

    private fun readLocation() {
        if (context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val lm = context.getSystemService(LocationManager::class.java)
        lm.getProviders(true).mapNotNull { try { lm.getLastKnownLocation(it) } catch (_: SecurityException) { null } }
            .filter { plausible(it) && it.time > Prefs.placeAt }.maxByOrNull { it.elapsedRealtimeNanos }?.let(::keep)
    }
    /** Bayat ya da hatalı konum haritayı şaşırtmasın: boylam teybin saat dilimine uymalı. */
    private fun plausible(l: Location) = kotlin.math.abs(l.longitude - TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 240_000.0) < 40
    private fun keep(l: Location) { Prefs.lat = l.latitude.toFloat(); Prefs.lon = l.longitude.toFloat(); Prefs.placeAt = l.time; map?.let { Prefs.turn = it.heading } }

    private fun refresh() {
        val n = Prefs.lights == 1; for ((v, s) in listOf(park to Photos.PARK, drive to Photos.DRIVE)) { v.show(s, n); v.plate = Prefs.plate }
        val l = Prefs.accent to Prefs.pane // far değişince yalnızca aracın resmi ve yazısı değişir, ekran yeniden kurulmaz
        if (l != look) { look = l; built = true; pal = Palette(); setBackgroundColor(pal.page); build(pal); showStatus(); showBelt(); showSpeed(lastFix?.takeIf { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 3_000_000_000 && it.hasSpeed() && Prefs.speed }?.let { it.speed * 3.6f }) }
        clock.text = fmt("HH:mm"); live.forEach { it() }
    }
    // Saat dilimi değişebilir: teyp açılışta saati sonradan ayarlıyor
    private fun fmt(s: String) = formats.getOrPut(s) { SimpleDateFormat(s, tr) }.apply { timeZone = TimeZone.getDefault() }.format(Date())
    private val formats = HashMap<String, SimpleDateFormat>()

    /** Far, vurgu rengi ya da yerleşim değişti; ekran arkadayken de hazırlanır. */
    fun lookChanged() { if (built) { refresh(); settings?.resumed() } }

    private fun icon(res: Int, color: Int) = ImageView(context).apply { setImageResource(res); setColorFilter(color) }
    private fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0) = LinearLayout.LayoutParams(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h).apply { leftMargin = context.dp(l); topMargin = context.dp(t) }
    private fun grow(l: Int = 0) = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = context.dp(l) }
    private fun <T : View> put(v: T, x: Int, y: Int, w: Int, h: Int, to: FrameLayout = ui): T { to.addView(v, LayoutParams(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h).apply { leftMargin = context.dp(x); topMargin = context.dp(y) }); return v }
    private fun line(p: Palette, x: Int, y: Int, w: Int, h: Int, to: FrameLayout = ui) = put(View(context).apply { setBackgroundColor(p.text); alpha = .3f }, x, y, w, h, to)
    private fun glyph(res: Int, color: Int, d: String, pad: Int, f: () -> Unit) = icon(res, color).apply { contentDescription = d; val q = context.dp(pad); setPadding(q, q, q, q); background = pal.tile(context, 14, 0); tap(f) }

    private fun build(p: Palette) {
        val quickWas = ::quick.isInitialized && quick.shown; val pickWas = apps?.takeIf { it.shown }?.pick; val appsWas = apps?.shown == true; val keep = settings?.takeIf { it.shown }?.state()
        ui.removeAllViews(); area = FrameLayout(context); speeds.clear(); live.clear(); parked.clear(); driven.clear(); road = null; map = null
        side(p); top(p); bottom(p); ui.addView(area)
        when (Prefs.pane) { 1 -> mapWide(p); 2 -> musicWide(p); else -> split(p) }
        music.setOnClickListener { openMusic() } // düğmelerin dışına dokununca
        if (!cover) {
            settings = SettingsPanel(context, p, context as Activity, ::open) { area.visibility = if (it) View.INVISIBLE else View.VISIBLE }.also { put(it, X, Y, W, H); if (keep != null) it.open(keep) }
            apps = AppsPanel(context, p, ::open) { settings?.build(); area.visibility = if (it || settings?.shown == true) View.INVISIBLE else View.VISIBLE }.also { put(it, X, Y, W, H); if (appsWas) it.open(pickWas, true) }
        }
        quick = QuickPanel(context, p, ::open, ::go); ui.addView(quick, LayoutParams(-1, -1)); if (quickWas) quick.open(true)
        view(true); if (on) startGps()
    }

    // ---- Sürüş paneli. Teypten gelmeyen bilgiler (devir, vites, yakıt) yerine gerçekten bilinenler durur: sürüş süresi, far, akü.
    private fun side(p: Palette) {
        speeds += put(SpeedView(context, p, true), 6, 0, 414, 5); speeds += put(SpeedView(context, p, false), 13, 17, 200, 84)
        // Far kartın tam ortasında; sağında voltaj ve akü
        val lamp = put(icon(R.drawable.ic_lamp, p.dim), SX + SW / 2 - 13, 11, 26, 26); volt = mid(context.label(20f, p.text, 600), 300, 72).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }; val accu = put(icon(R.drawable.ic_battery, p.text), 380, 11, 26, 26)
        belt = put(LinearLayout(context).apply { gravity = Gravity.CENTER; background = p.glass(context, 24); setPadding(context.dp(18), 0, context.dp(20), 0)
            addView(icon(R.drawable.ic_belt, p.alert), lp(28, 28)); addView(context.label(20f, p.text, 600, "Kemerini tak"), lp(-2, -2, 10)) }, 212, 62, -2, 50)
        fun since() = (Trip.millis / 60_000).let { "%d:%02d".format(it / 60, it % 60) }
        date = context.label(18f, p.text, 600); val days = ArrayList<Pair<TextView, TextView>>()
        for ((y, l) in listOf(464 to parked, 604 to driven)) { val a = context.label(18f, p.text, 600); val b = context.label(18f, p.text, 600).apply { gravity = Gravity.END }; l += put(a, 16, y, 180, -2); l += put(b, 230, y, 180, -2); days += a to b }
        // Bu sürüş: süre, mesafe ve hızlar GPS'ten sayılır (Trip)
        val cells = ArrayList<TextView>()
        parked += put(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; background = p.box(context, 16, 0x12FFFFFF, true); setPadding(context.dp(16), context.dp(8), context.dp(8), context.dp(14))
            addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(icon(R.drawable.ic_f_map, p.accent[0]), lp(18, 18)); addView(context.label(18f, p.text, 700, "Bu sürüş"), grow(9))
                addView(LinearLayout(context).apply { gravity = Gravity.CENTER; background = p.tile(context, 11, 0x1CFFFFFF); contentDescription = "Sürüşü sıfırla"; addView(icon(R.drawable.ic_retry, p.dim), lp(17, 17)); addView(context.label(15f, p.text, 600, "Sıfırla"), lp(-2, -2, 7)); tap { Trip.reset(); live.forEach { it() } } }, lp(104, 38)) }, lp(-1, 40))
            addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL
                for ((i, t) in listOf("Süre", "Mesafe", "Ortalama", "En yüksek").withIndex()) { if (i > 0) addView(View(context).apply { setBackgroundColor(p.text); alpha = .12f }, lp(1, 44))
                    addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(if (i > 0) 12 else 0), 0, 0, 0); addView(context.label(14f, p.dim, 600, t)); addView(context.label(24f, p.text, 700).also(cells::add), lp(-2, -2, 0, 6)) }, LinearLayout.LayoutParams(0, -2, 1f)) } }, LinearLayout.LayoutParams(-1, 0, 1f))
        }, 15, 494, 396, 134)
        fun cell(i: Int, v: String, unit: String) { cells[i].text = android.text.SpannableString("$v $unit").apply { setSpan(android.text.style.RelativeSizeSpan(.55f), v.length, length, 0); setSpan(android.text.style.ForegroundColorSpan(p.dim), v.length, length, 0) } }
        live += { val on = Prefs.lights == 1; val v = Tw.volts?.let { String.format(tr, "%.1f", it) }
            for ((a, b) in days) { a.text = fmt("d MMMM"); b.text = fmt("EEEE") }
            lamp.setColorFilter(if (on) GREEN else p.dim); lamp.alpha = if (on) 1f else .55f; lamp.contentDescription = if (on) "Far yanıyor" else "Far sönük"
            volt.text = v?.let { "$it V" } ?: ""; accu.visibility = if (v == null) View.INVISIBLE else View.VISIBLE; volt.setTextColor(if ((Tw.volts ?: 14f) < 11.8f) p.alert else p.text); 
            cell(0, since(), ""); val km = Trip.meters / 1000; cell(1, if (km < 100) String.format(tr, "%.1f", km) else "${km.roundToInt()}", "km"); cell(2, Trip.average?.let { "${it.roundToInt()}" } ?: "–", "km/sa"); cell(3, if (Trip.top > 1.4f) "${(Trip.top * 3.6f).roundToInt()}" else "–", "km/sa") }
        line(p, 423, 303, 2, 79)
    }
    private val GREEN = 0xFF1FB455.toInt()

    private fun top(p: Palette) {
        // Hepsi 26 birimlik simge, ortası saatin rakamlarıyla aynı çizgide (y 24)
        fun sign(res: Int, x: Int, d: String, f: () -> Unit) = put(glyph(res, p.text, d, 10, f), x, 1, 46, 46)
        sign(R.drawable.ic_search, 430, "Uygulamalar") { open("apps") }; sign(R.drawable.ic_bell, 482, "Hızlı ayarlar") { quick.open() }; sign(R.drawable.ic_wifi, 972, "Wi-Fi") { quick.open() }
        val mute = sign(R.drawable.ic_volume, 1022, "Sessiz") { Tw.toggleMute() }; live += { mute.alpha = if (Tw.mute) .35f else 1f }
        sign(R.drawable.ic_bluetooth, 1072, "Bluetooth") { go(context.packageManager.getLaunchIntentForPackage("com.tw.bt") ?: Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
        put(glyph(R.drawable.ic_person, p.dim, "Ayarlar", 6) { open("settings") }.apply { background = p.tile(context, 18) }, 1127, 6, 36, 36)
        clock = mid(context.label(24f, p.text, 600).apply { setOnLongClickListener { open("settings"); true } }, 1184, 90)
    }
    /** Yazıyı üst çubukta simgelerle aynı eksene ortalar. */
    private fun mid(t: TextView, x: Int, w: Int) = put(t.apply { gravity = Gravity.CENTER_VERTICAL }, x, 0, w, 48)

    /** Alt sıra düz zeminde: solda ayarlar, ses ve hızlı ayarlar oku, ortada CarPlay ile uygulamalar, sağda ışık. */
    private fun bottom(p: Palette) {
        put(glyph(R.drawable.ic_car, p.text, "Ayarlar", 9) { open("settings") }, 22, 654, 52, 52)
        put(stepper(p, "SES", R.drawable.ic_volume, { if (Tw.ready) Tw.volume else null }) { Tw.set(Tw.volume + it) }, 82, 649, 168, 62)
        put(glyph(R.drawable.ic_up, p.text, "Hızlı ayarlar", 12) { quick.open() }, 284, 654, 52, 52)
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(carplay(p), lp(-2, 48)) }
        fun app(c: Long, key: String) = row.addView(mark(key, -1).apply { val q = context.dp(9); setPadding(q, q, q, q); background = p.badge(context, c.toInt()); opens(key) }, lp(48, 48, 17))
        app(0xFF6A35DC, "music"); app(0xFF21B08C, "phone"); app(0xFF2F86EC, "map")
        row.addView(glyph(R.drawable.ic_f_apps, p.text, "Uygulamalar", 10) { open("apps") }, lp(52, 52, 12)); row.addView(View(context).apply { setBackgroundColor(p.text); alpha = .3f }, lp(1, 28, 10)); app(0xFFE0338A, "youtube"); app(0xFF77797E, "chrome"); app(0xFF8A8C91, "settings")
        // Işık simgelerin hemen yanında durur, CarPlay yazısı açılınca onlarla kayar
        row.addView(stepper(p, "IŞIK", R.drawable.ic_look, { Tw.light.takeIf { it >= 0 } }) { Tw.setLight(Tw.light + it); unitChanged() }, lp(168, 62, 10))
        ui.addView(row, LayoutParams(-2, context.dp(64), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = context.dp(648); leftMargin = context.dp(125) })
    }
    /** ‹ değer › biçiminde ayar; altında simgesi ve adı. Değer yoksa gizli. Ortasına dokununca kaydırıcı açılır. */
    private fun stepper(p: Palette, name: String, res: Int, get: () -> Int?, add: (Int) -> Unit): View {
        val v = context.label(29f, p.text, 600).apply { gravity = Gravity.CENTER }
        val box = FrameLayout(context).apply {
            addView(View(context).apply { contentDescription = "$name kaydırıcısı"; tap { quick.open() } }, LayoutParams(-1, -1))
            addView(v, LayoutParams(-1, -2, Gravity.TOP).apply { topMargin = context.dp(4) }); addView(LinearLayout(context).apply { gravity = Gravity.CENTER; addView(icon(res, p.dim), lp(19, 19)); addView(context.label(14f, p.dim, 700, name), lp(-2, -2, 5)) }, LayoutParams(-1, context.dp(20), Gravity.BOTTOM).apply { bottomMargin = context.dp(1) })
            addView(glyph(R.drawable.ic_left, p.text, "$name azalt", 15) { add(-1); live.forEach { it() } }, LayoutParams(context.dp(48), -1, Gravity.START))
            addView(glyph(R.drawable.ic_right, p.text, "$name artır", 15) { add(1); live.forEach { it() } }, LayoutParams(context.dp(48), -1, Gravity.END))
        }
        live += { val n = get(); box.visibility = if (n == null) View.INVISIBLE else View.VISIBLE; v.text = n?.toString() }
        return box
    }

    // ---- Uygulama alanı: harita ve müzik yan yana, tam harita ya da tam müzik
    private fun pane(n: Int) { Prefs.pane = n; Look.check() }
    private fun split(p: Palette) {
        put(liveMap(p, 162), 430, 48, 420, 592, area); mapKeys(p, 850, 1);
        music = put(musicPane(p, 134, false), 860, 48, 420, 592, area)
        // Kartların arasındaki tutamak: kaydırınca o yandaki kart tüm alanı kaplar
        line(p, 854, 303, 2, 79, area)
        put(View(context).apply { contentDescription = "Bölmeyi kaydır"; var a = 0f; setOnTouchListener { v, e -> when (e.actionMasked) { 0 -> { a = e.rawX; v.parent.requestDisallowInterceptTouchEvent(true) }; 1 -> { val d = e.rawX - a; if (abs(d) > context.dp(40)) pane(if (d > 0) 1 else 2) } }; true } }, 838, 260, 34, 165, area)
    }
    private fun mapWide(p: Palette) {
        put(liveMap(p, 176).apply { covered = 536 to 100 }, 430, 48, 850, 592, area); mapKeys(p, 1280, 0);
        music = put(strip(p), 740, 544, 528, 84, area).also { map?.frost(it, 18) }
    }
    private fun musicWide(p: Palette) {
        music = put(musicPane(p, 250, true), 430, 48, 850, 592, area)
    }

    /** İnternetsiz harita; dokununca CarPlay'in haritası ya da seçilen harita uygulaması açılır. */
    private fun liveMap(p: Palette, low: Int) = MapView(context, p, low).apply {
        hint = hint()
        val l = lastFix; if (l != null) startAt(l.latitude, l.longitude) else if (Prefs.placed) startAt(Prefs.lat.toDouble(), Prefs.lon.toDouble()); l?.let { if (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < 5_000_000_000) fix(it) }
        setOnClickListener { if (!located() && ZLink.state != ZLink.State.CONNECTED) open("settings") else launch("map") }; setOnLongClickListener { open("pick:map"); true }; contentDescription = "Harita"
        map = this
    }
    /** Haritada yalnızca hiç konum bilinmiyorken yazılır; GPS kesilince son yer durur, işareti griye döner. */
    private fun hint() = if (!located()) "Konum izni yok" else if (Prefs.placed) "" else "İlk konum bekleniyor"
    private fun located() = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    private fun mapKeys(p: Palette, right: Int, to: Int) {
        fun key(res: Int, d: String, y: Int, f: () -> Unit) = put(glyph(res, p.text, d, 12, f).apply { background = p.clear(context, 13) }, right - 60, y, 48, 48, area).also { map?.frost(it, 13) }
        key(if (to == 1) R.drawable.ic_grow else R.drawable.ic_shrink, if (to == 1) "Haritayı büyüt" else "Haritayı küçült", 60) { pane(to) }
        key(R.drawable.ic_map, "Harita uygulaması", 116) { launch("map") }
    }

    /** Alt sıradaki düğme. CarPlay bağlıyken uygulama listesi dışında hepsi CarPlay'e geçer; değilse teypteki uygulamayı açar, uzun basınca değiştirilir. */
    private fun <T : View> T.opens(key: String): T {
        contentDescription = mapOf("chrome" to "Chrome", "youtube" to "YouTube", "map" to "Harita", "phone" to "Telefon", "apps" to "Uygulamalar", "settings" to "Ayarlar", "music" to "Müzik")[key]
        when (key) { "settings" -> tap { if (!ZLink.show(ZLink.HOME)) open(key) }; "music" -> tap { openMusic() }; else -> { tap { launch(key) }; setOnLongClickListener { open("pick:$key"); true } } }
        return this
    }
    /** Chrome ve YouTube'un yerine başka uygulama seçildiyse onun simgesi gelir. */
    private fun mark(key: String, color: Int): ImageView {
        val own = when (val k = if (key == "chrome" || key == "youtube") Prefs.app(key) else null) { null, "com.android.chrome", "com.google.android.youtube" -> null; else -> try { context.packageManager.getApplicationIcon(k) } catch (_: Exception) { null } }
        return if (own != null) ImageView(context).apply { setImageDrawable(own) } else icon(when (key) { "chrome" -> R.drawable.ic_web; "youtube" -> R.drawable.ic_video; "map" -> R.drawable.ic_f_map; "phone" -> R.drawable.ic_f_phone; "settings" -> R.drawable.ic_settings; "music" -> R.drawable.ic_music; else -> R.drawable.ic_apps }, color)
    }

    /** Alt sıradaki CarPlay düğmesi. Bağlanırken genişleyip ne olduğunu yazar; bağlanınca daralıp yeşile döner. */
    private fun carplay(p: Palette) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        mark = icon(R.drawable.ic_carplay, -1); wait = ProgressBar(context).apply { indeterminateTintList = ColorStateList.valueOf(-1) }; status = context.label(14f, p.dim, 600)
        tile = FrameLayout(context).apply { val q = context.dp(9); setPadding(q, q, q, q); addView(mark, LayoutParams(-1, -1)); addView(wait, LayoutParams(-1, -1)) }; addView(tile, lp(48, 48))
        name = context.label(17f, p.text, 700, "CarPlay")
        info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(context.dp(11), 0, 0, 0); addView(name, lp(-2, -2)); addView(status, lp(-2, -2, 0, 3)) }
        addView(info, LinearLayout.LayoutParams(0, -1)); wide = 0; wideTo = 0
        tap { if (cover) ZLink.leave() else if (ZLink.state == ZLink.State.FAILED) ZLink.retry() else if (!ZLink.openByUser()) open("pick:zlink") }
        setOnLongClickListener { open("pick:zlink"); true }
    }
    private lateinit var name: TextView
    private var wide = 0; private var wideTo = 0; private val widen = Glide(this); private var told: ZLink.State? = null
    private val fold = Runnable { spread(false); if (told == ZLink.State.FAILED) tile.background = pal.badge(context, pal.accent[1]) } // iPhone yanında değilse kırmızı kalmasın
    /** Yazının yanını tam yazı kadar açar; yazı değişince yeni boyuna kayar. */
    private fun spread(on: Boolean) {
        val text = kotlin.math.ceil(maxOf(name.paint.measureText(name.text.toString()), status.paint.measureText(status.text.toString()))).toInt() + 1
        val to = if (on) text + info.paddingLeft else 0; if (to == wideTo) return; wideTo = to; val from = wide
        if (on) for (v in listOf(name, status)) v.layoutParams.width = text // açılırken yazı kesilip noktalanmasın
        fun at(w: Int) { wide = w; info.layoutParams.width = w; info.alpha = (w / context.dp(60).toFloat()).coerceAtMost(1f); info.requestLayout() }
        if (!isAttachedToWindow) { widen.run(1) {}; at(to) } else widen.run(320) { at((from + (to - from) * it).roundToInt()) }
    }

    private fun artwork(r: Int) = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true; outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, context.dp(r).toFloat()) } }
    /** Önceki, çal, sonraki. */
    private fun controls(p: Palette, size: Int, gap: Int) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        fun b(res: Int, d: String, l: Int, f: () -> Unit) = glyph(res, p.text, d, size * 27 / 100, f).apply { background = p.tile(context, size / 2, 0) }.also { addView(it, lp(size, size, l)) }
        b(R.drawable.ic_prev, "Önceki", 0) { MediaService.send(88) }.winds(88)
        play = b(R.drawable.ic_play, "Çal veya duraklat", gap) { MediaService.send(if (MediaService.playing(MediaService.controller)) 127 else 126) }
        b(R.drawable.ic_next, "Sonraki", gap) { MediaService.send(87) }.winds(87)
    }
    /** Basılı tutunca sarar. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun View.winds(key: Int) {
        setOnLongClickListener { MediaService.hold(key); true }
        setOnTouchListener { v, e -> when (e.actionMasked) { 0 -> v.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start(); 1, 3 -> { v.animate().scaleX(1f).scaleY(1f).setDuration(180).start(); MediaService.release() } }; false }
    }
    private fun line(p: Palette) = SeekLine(context, p, MediaService::seek).apply { moved = { times?.first?.text = clockOf(it) } }
    /** Sığmayan ad kesilmez, yavaşça kayar. Harita akarken boşuna çizdirmesin diye üç turdan sonra durur. */
    private fun TextView.slides() = apply { isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.MARQUEE; marqueeRepeatLimit = 3; isHorizontalFadingEdgeEnabled = true; setFadingEdgeLength(context.dp(18)); isSelected = true }
    /** Tam haritanın altındaki tek satır müzik. */
    private fun strip(p: Palette) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; background = p.clear(context, 18); setPadding(context.dp(10), 0, context.dp(8), 0); times = null; bar = line(p)
        art = artwork(12); addView(art, lp(64, 64)); title = context.label(20f, p.text, 700).slides(); artist = context.label(16f, p.dim, 500)
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(artist, lp(-1, -2, 0, 3)); addView(bar, lp(-1, 24, -8, 0)) }, grow(14)); addView(controls(p, 60, 0), lp(-2, -1, 4))
    }
    /** Müzik paneli: üstte başlık satırı, ortada kapak, altta süre ve düğmeler. */
    private fun musicPane(p: Palette, size: Int, wide: Boolean) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF0F1A17.toInt(), 0xFF101C1B.toInt(), 0xFF1A2836.toInt())).apply { cornerRadius = context.dp(20).toFloat(); setStroke(context.dp(1), p.edge) }
        addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(context.dp(24), 0, context.dp(12), 0)
            addView(icon(R.drawable.ic_music, -1).apply { val q = context.dp(8); setPadding(q, q, q, q); background = p.badge(context, 0xFF6A35DC.toInt()) }, lp(40, 40)); addView(context.label(20f, p.text, 700, "Müzik"), grow(22))
            addView(glyph(if (wide) R.drawable.ic_shrink else R.drawable.ic_grow, p.text, if (wide) "Müziği küçült" else "Müziği büyüt", 12) { pane(if (wide) 0 else 2) }, lp(48, 48)) }, lp(-1, 70))
        addView(View(context).apply { setBackgroundColor(p.text); alpha = .12f }, lp(-1, 1)); val gap = if (wide) .3f else 1f; addView(View(context), LinearLayout.LayoutParams(1, 0, gap))
        art = artwork(10); addView(art, lp(size, size)); title = context.label(27f, p.text, 700).slides(); artist = context.label(20f, p.text, 500).apply { alpha = .8f }; val side = if (wide) 60 else 30
        addView(title, lp(-2, -2, side, if (wide) 18 else 28).apply { rightMargin = context.dp(side) }); addView(artist, lp(-2, -2, side, 8).apply { rightMargin = context.dp(side) }); addView(View(context), LinearLayout.LayoutParams(1, 0, gap))
        bar = line(p)
        addView(bar, lp(-1, 28, side - 8, 0).apply { rightMargin = context.dp(side - 8) }); val a = context.label(15f, p.dim, 500); val b = context.label(15f, p.dim, 500); times = a to b
        addView(LinearLayout(context).apply { addView(a, grow()); addView(b) }, lp(-1, -2, side, 0).apply { rightMargin = context.dp(side) })
        addView(controls(p, 76, 14), lp(-2, 76, 0, if (wide) 0 else 6).apply { bottomMargin = context.dp(if (wide) 6 else 24) })
    }

    /** CarPlay bağlıysa harita ve telefon orada, CarPlay'de karşılığı olmayanlar (YouTube, tarayıcı) CarPlay'in ana ekranında açılır; değilse düğmenin teypteki uygulaması. */
    private fun launch(key: String) {
        if (ZLink.show(when (key) { "map" -> ZLink.MAP; "phone" -> ZLink.PHONE; else -> ZLink.HOME })) return
        val i = Prefs.app(key)?.let { context.packageManager.getLaunchIntentForPackage(it) }; if (i != null) go(i) else open("pick:$key")
    }
    /** CarPlay bağlıysa "Şu an çalan" ekranı, değilse teypte çalan uygulama ya da müzik uygulaması. */
    private fun openMusic() {
        if (ZLink.show(ZLink.PLAYING)) return
        val pm = context.packageManager
        val i = MediaService.controller?.packageName?.let(pm::getLaunchIntentForPackage) ?: pm.getLaunchIntentForPackage("com.spotify.music") ?: pm.getLaunchIntentForPackage("com.tw.music") ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).takeIf { it.resolveActivity(pm) != null }
        if (i != null) go(i) else Toast.makeText(context, "Müzik uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
    }
    fun showStatus() {
        if (!built) return
        val st = ZLink.state
        // Aşamalar ancak gerçek sinyali gelince ilerler
        status.text = when (st) {
            ZLink.State.NOT_SET, ZLink.State.IDLE -> "Hazır"
            ZLink.State.CONNECTING -> when (ZLink.stage) { 0 -> "ZLink başlatılıyor"; 1 -> "iPhone aranıyor"; else -> "iPhone bağlanıyor" }
            ZLink.State.CONNECTED -> if (ZLink.busy) "Görüntü bekleniyor" else "iPhone bağlı"
            ZLink.State.FAILED -> "Bağlanmadı, dokun"
        }
        if (told != st || tile.background == null) { tile.background = pal.badge(context, when (st) { ZLink.State.CONNECTED -> GREEN; ZLink.State.FAILED -> 0xFFC2483F.toInt(); else -> pal.accent[1] }) }
        val news = told != st || ZLink.busy; told = st
        if (ZLink.busy) { ui.removeCallbacks(fold); spread(true) } else if (news && st == ZLink.State.FAILED) { spread(true); ui.removeCallbacks(fold); ui.postDelayed(fold, 5000) } else if (st != ZLink.State.FAILED) { ui.removeCallbacks(fold); spread(false) }
        tile.contentDescription = "CarPlay: ${status.text}"; park.flashing = ZLink.busy; view()
        showMusic()
        wait.visibility = if (ZLink.busy) View.VISIBLE else View.GONE; mark.visibility = if (ZLink.busy) View.INVISIBLE else View.VISIBLE
    }

    fun showMusic() {
        if (!built) return
        val c = MediaService.controller; val md = MediaService.info; val p = pal; val cp = MediaService.carplay; val (t, by) = MediaService.song
        // Ad henüz gelmediyse dokununca CarPlay'in "Şu an çalan" ekranı açılır
        val name = t.ifBlank { if (cp) "CarPlay" else "Müzik" }; if (title.text.toString() != name) title.text = name // aynı yazı kaymayı baştan başlatmasın
        artist.text = by.ifBlank { if (t.isNotBlank()) "" else if (cp) "Şarkı için dokun" else "Çalan yok" }; artist.visibility = if (artist.text.isNullOrBlank()) View.GONE else View.VISIBLE
        play.setImageResource(if (MediaService.playing(c)) R.drawable.ic_pause else R.drawable.ic_play)
        val b = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: if (cp) ZLink.cover else null
        if (b != null) { art.background = null; art.clearColorFilter(); art.setPadding(0, 0, 0, 0); art.setImageBitmap(b) }
        else { art.background = p.box(context, 0, 0xFF4B4E56.toInt()); val q = (art.layoutParams?.width ?: 0) * 28 / 100; art.setPadding(q, q, q, q); art.setImageResource(R.drawable.ic_music); art.setColorFilter(0xFFC9CCD2.toInt()) }
        progress()
    }
    private val step = Runnable { progress() }
    private fun clockOf(ms: Long) = (ms.coerceAtLeast(0) / 1000).let { "%02d:%02d".format(it / 60, it % 60) }
    /** Şarkının neresinde olduğumuz; süre bilinmiyorsa çubuk gizli. */
    private fun progress() {
        ui.removeCallbacks(step)
        val c = MediaService.controller; val st = c?.playbackState; val run = MediaService.playing(c); val phone = MediaService.carplay && PhoneSong.known
        val d = if (phone) (if (PhoneSong.timed) PhoneSong.duration else 0) else if (st == null) 0 else c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        bar.visibility = if (d > 0) View.VISIBLE else if (times == null) View.GONE else View.INVISIBLE; times?.let { (a, b) -> a.visibility = bar.visibility; b.visibility = bar.visibility }
        if (d <= 0 || !bar.isAttachedToWindow) return
        val pos = if (phone) PhoneSong.position else MediaService.position(st!!, run); bar.set(pos, d, !phone && MediaService.canSeek(c))
        times?.let { (a, b) -> if (!bar.dragging) a.text = clockOf(pos); b.text = clockOf(d) }
        if (run && on) ui.postDelayed(step, 1000)
    }
}
