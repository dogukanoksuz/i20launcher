package com.i20.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.content.res.ColorStateList
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

/**
 * Ana ekranın tamamı. Hem launcher'da hem de ZLink'in bekleme ekranının üstünde ([cover]) aynı görünüm kullanılır;
 * böylece CarPlay gelene kadar kullanıcı launcher'dan hiç ayrılmamış gibi görür.
 */
@android.annotation.SuppressLint("ViewConstructor")
class HomeView(c: Context, private val cover: Boolean) : FrameLayout(c) {
    val car = CarView(c)
    private val ui = FrameLayout(c)
    private lateinit var clock: TextView
    private lateinit var date: TextView
    private lateinit var greet: TextView
    private lateinit var speed: SpeedView
    private lateinit var volt: TextView
    private lateinit var voltBox: View
    private lateinit var panel: QuickPanel
    private var panelOpen = false
    private var apps: AppsPanel? = null
    private lateinit var belt: View
    private var beltUntil = 0L
    private lateinit var music: View
    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var play: ImageView
    private lateinit var art: ImageView
    private lateinit var bar: ProgressBar
    private lateinit var status: TextView
    private lateinit var stages: StagePanel
    private lateinit var volume: SeekBar
    private lateinit var volumeBox: View
    private lateinit var wait: ProgressBar
    private lateinit var retry: ImageView
    private var night: Boolean? = null
    private var accent = -1
    private val tr = Locale("tr", "TR")

    private val timeTick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { refresh() } }
    private var on = false

    /** 3D sahne hazır olana kadar son görüntüsü durur; ekran sahneyi beklemez. */
    private val still = ImageView(c).apply { scaleType = ImageView.ScaleType.FIT_XY }
    private val shot = java.io.File(c.applicationContext.cacheDir, "sahne.jpg")

    init {
        if (cover) { still.setBackgroundResource(R.drawable.splash); car.interactive = false } else {
            val b = android.graphics.BitmapFactory.decodeFile(shot.path)
            if (b != null) still.setImageBitmap(b) else still.setBackgroundResource(R.drawable.splash)
            reveal { postDelayed({ App.instance.unit() }, 350); ZLink.note("Arayüz hazır: ${SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()} ms") }
        }
        addView(still, LayoutParams(-1, -1))
        car.onFirst = { Glide(still).run(260, { removeView(still); still.setImageDrawable(null) }) { still.alpha = 1 - it }; if (!cover) postDelayed(::keepShot, 7000) }
        addView(ui)
    }
    /** Sistem, altındaki 3D sahne yüzünden boş sandığı kenarları çizmiyor; açılan paneller kenarda eksik kalıyordu. */
    override fun gatherTransparentRegion(region: android.graphics.Region?): Boolean { region?.setEmpty(); return false }

    /** 3D sahneyi ilk kare çizildikten sonra ekler: SurfaceView baştan olursa pencere onun ilk karesini bekler. [drawn]: ekran artık görünüyor. */
    fun reveal(drawn: () -> Unit) {
        viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean { viewTreeObserver.removeOnPreDrawListener(this); post { post { if (car.parent == null) addView(car, 0); drawn() } }; return true }
        })
        invalidate()
    }
    /** Örtü önceden, gizliyken hazırlanır. */
    fun prebuild(from: HomeView?) { refresh(); showStatus(); from?.let(::pose) }
    /** Örtünün ilk karesi ana ekrandaki aracın o anki görüntüsüyle başlar. */
    private fun pose(o: HomeView) {
        val k = o.car; if (!k.isAttachedToWindow || k.width == 0) return
        val b = android.graphics.Bitmap.createBitmap(k.width, k.height, android.graphics.Bitmap.Config.ARGB_8888)
        try { android.view.PixelCopy.request(k, b, { r -> if (r == 0 && still.parent != null) still.setImageBitmap(b) }, android.os.Handler(android.os.Looper.getMainLooper())) } catch (_: Exception) {}
    }

    private fun keepShot() {
        if (!on || !car.isAttachedToWindow || car.width == 0) return
        val b = android.graphics.Bitmap.createBitmap(car.width, car.height, android.graphics.Bitmap.Config.ARGB_8888)
        try { android.view.PixelCopy.request(car, b, { r -> if (r == 0) kotlin.concurrent.thread { try { shot.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) } } catch (_: Exception) {} } }, handler) } catch (_: Exception) {}
    }

    fun start() {
        if (on) return
        on = true
        context.registerReceiver(timeTick, IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        refresh(); showStatus(); showVolume()
        car.onResume(); car.run(apps?.shown != true); startGps()
    }
    fun stop() {
        if (!on) return
        on = false; context.unregisterReceiver(timeTick); stopGps(); car.run(false); car.onPause()
    }

    fun resume() {
        ui.animate().cancel(); ui.alpha = 1f
        readLocation(); refresh()
        if (App.woke) {
            App.woke = false; car.playIntro()
            ui.alpha = 0f; ui.animate().alpha(1f).setStartDelay(0).setDuration(350).withEndAction(null).start()
            if (Prefs.belt) { beltUntil = SystemClock.elapsedRealtime() + 10_000; showBelt(); ui.postDelayed(::showBelt, 10_100) }
        }
        showStatus(); showMusic(); showVolume()
    }

    /** Launcher'daki görünümün kaldığı yerden sürer: aracın açısı, kemer uyarısı. */
    fun continueFrom(o: HomeView) { car.continueFrom(o.car); pose(o); beltUntil = o.beltUntil; showBelt() }

    fun closePanel() { if (night != null) { panel.close(); apps?.close() } }
    fun appsChanged() { apps?.fill() }

    fun fadeOut(then: () -> Unit) { ui.animate().alpha(0f).setStartDelay(0).setDuration(350).withEndAction(then).start() }

    private fun go(i: Intent) {
        if (cover) ZLink.leave()
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Örtüde boş bir yere dokunmak ZLink'i gösterir: geri görüş kamerası altta kalırsa hemen açılabilsin. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        if (!cover) return super.onTouchEvent(e)
        if (e.actionMasked == 0) { ZLink.note("Örtü elle kaldırıldı"); ZLink.leave() }
        return true
    }

    private fun showBelt() { belt.visibility = if (SystemClock.elapsedRealtime() < beltUntil) View.VISIBLE else View.GONE }

    // GPS hızı: yalnızca bu ekran açıkken dinlenir.
    private val gps = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            car.removeCallbacks(lost); car.postDelayed(lost, 4000)
            if (plausible(l) && kotlin.math.abs(l.longitude - Prefs.lon) > .2) keep(l)
            if (l.hasSpeed()) showSpeed(l.speed * 3.6f)
        }
        override fun onProviderDisabled(p: String) = showSpeed(null)
        override fun onProviderEnabled(p: String) {}
        @Deprecated("") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
    }
    private val lost = Runnable { showSpeed(null) }
    private fun startGps() {
        showSpeedLater()
        if (!Prefs.speed || context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != 0) return
        val lm = context.getSystemService(LocationManager::class.java)
        if (LocationManager.GPS_PROVIDER in lm.allProviders) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, gps)
    }
    private fun stopGps() { context.getSystemService(LocationManager::class.java).removeUpdates(gps); car.removeCallbacks(lost) }
    private fun showSpeedLater() { if (night != null) showSpeed(null) }
    private fun showSpeed(v: Float?) {
        car.kmh = v ?: 0f
        if (night == null) return
        val k = v?.roundToInt() ?: 0
        speed.visibility = if (v == null) View.INVISIBLE else View.VISIBLE
        speed.set(k.toFloat())
    }

    /** Teypten yeni ses, parlaklık veya voltaj geldi. */
    fun unitChanged() {
        showVolume()
        if (night == null) return
        val v = Tw.volts
        voltBox.visibility = if (v == null) View.GONE else View.VISIBLE
        if (v != null) { volt.text = String.format(tr, "%.1f V", v); volt.setTextColor(Palette(night!!).let { if (v < 11.8f) it.alert else it.text }) }
    }

    /** Üst bölgeden aşağı kaydırma hızlı ayarları açar. */
    private var x0 = 0f
    private var y0 = 0f
    override fun onInterceptTouchEvent(e: android.view.MotionEvent): Boolean {
        if (night == null || panel.shown || apps?.shown == true) return false
        if (e.actionMasked == 0) { x0 = e.x; y0 = e.y }
        if (e.actionMasked == 2 && y0 < context.dp(150) && e.y - y0 > context.dp(34) && e.y - y0 > 1.4f * kotlin.math.abs(e.x - x0)) { panel.open(); return true }
        return false
    }

    private fun readLocation() {
        if (context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != 0) return
        val lm = context.getSystemService(LocationManager::class.java)
        lm.getProviders(true).mapNotNull { try { lm.getLastKnownLocation(it) } catch (_: SecurityException) { null } }
            .filter(::plausible).maxByOrNull { it.elapsedRealtimeNanos }?.let(::keep)
    }
    /** Bayat ya da hatalı konum gece/gündüzü şaşırtmasın: boylam teybin saat dilimine uymalı. */
    private fun plausible(l: Location) = kotlin.math.abs(l.longitude - TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 240_000.0) < 40
    private fun keep(l: Location) { Prefs.lat = l.latitude.toFloat(); Prefs.lon = l.longitude.toFloat() }

    private fun refresh() {
        val n = Prefs.isNight(); car.setSky(n, Prefs.sky()); car.setPlate(Prefs.plate)
        if (n != night || accent != Prefs.accent) {
            night = n; accent = Prefs.accent; build(Palette(n)); showStatus(); showMusic(); showBelt(); showSpeed(null)
        }
        val d = Date()
        clock.text = SimpleDateFormat("HH:mm", tr).format(d)
        date.text = SimpleDateFormat("d MMMM EEEE", tr).format(d)
        val hello = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> "Günaydın"; in 12..17 -> "İyi günler"; in 18..22 -> "İyi akşamlar"; else -> "İyi geceler" }
        greet.text = if (Prefs.name.isBlank()) hello else "$hello, ${Prefs.name}"
    }

    private fun icon(res: Int, color: Int) = ImageView(context).apply { setImageResource(res); setColorFilter(color) }
    private fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0) = LinearLayout.LayoutParams(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h).apply { leftMargin = context.dp(l); topMargin = context.dp(t) }
    private fun at(w: Int, h: Int, g: Int, x: Int, y: Int) = FrameLayout.LayoutParams(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h, g).apply {
        leftMargin = context.dp(x); rightMargin = context.dp(x); if (g and Gravity.BOTTOM == Gravity.BOTTOM) bottomMargin = context.dp(y) else topMargin = context.dp(y) }

    private fun build(p: Palette) {
        ui.removeAllViews()
        // Sol üst: karşılama, saat, tarih
        ui.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            greet = context.label(25f, p.dim, 500)
            clock = context.label(118f, p.text, 700).apply { ellipsize = null; isSingleLine = true; letterSpacing = -.03f }
            date = context.label(25f, p.text, 600)
            // Ayarlar gizli: saate uzun bas
            setOnLongClickListener { go(Intent(context, SettingsActivity::class.java)); true }
            addView(greet, lp(-2, -2, 5)); addView(clock, lp(-2, -2, 0, 2)); addView(date, lp(-2, -2, 5, 2))
        }, at(-2, -2, Gravity.TOP or Gravity.START, 48, 40))

        music = musicCard(p); ui.addView(music, at(372, -2, Gravity.TOP or Gravity.START, 40, 262))
        coverBox = coverCard(p); ui.addView(coverBox, at(372, 220, Gravity.TOP or Gravity.START, 40, 262))
        volumeBox = volumeBar(p); ui.addView(volumeBox, at(372, 58, Gravity.TOP or Gravity.START, 40, 494))
        stages = StagePanel(context, p); ui.addView(stages, at(372, -2, Gravity.TOP or Gravity.START, 40, 276))
        ui.addView(dock(p), at(-1, 124, Gravity.BOTTOM, 32, 28))

        // Sağ üst: hız, kemer
        belt = LinearLayout(context).apply {
            gravity = Gravity.CENTER; background = p.glass(context, 34); setPadding(context.dp(20), 0, context.dp(22), 0)
            addView(icon(R.drawable.ic_belt, p.alert), lp(30, 30)); addView(context.label(22f, p.text, 600, "Kemerini tak"), lp(-2, -2, 12))
        }
        voltBox = LinearLayout(context).apply {
            gravity = Gravity.CENTER; background = p.glass(context, 27); setPadding(context.dp(18), 0, context.dp(20), 0)
            addView(icon(R.drawable.ic_battery, p.text), lp(26, 26)); volt = context.label(21f, p.text, 600); addView(volt, lp(-2, -2, 10))
        }
        ui.addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(belt, lp(-2, 54)); addView(voltBox, lp(-2, 54, 12)) }, at(-2, -2, Gravity.TOP or Gravity.END, 32, 30))
        speed = SpeedView(context, p); ui.addView(speed, at(184, 184, Gravity.TOP or Gravity.END, 32, 98))

        // Hızlı ayarların tutamağı
        ui.addView(FrameLayout(context).apply {
            contentDescription = "Hızlı ayarlar"; addView(View(context).apply { background = p.tile(context, 3, p.text); alpha = .45f }, LayoutParams(context.dp(72), context.dp(6), Gravity.CENTER))
            setOnClickListener { panel.open() }
        }, at(240, 44, Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, 0))
        if (!cover) { apps = AppsPanel(context, p) { car.run(!it && on) }; ui.addView(apps, LayoutParams(-1, -1)) }
        val was = panelOpen
        panel = QuickPanel(context, p, ::go) { panelOpen = true; refresh(); panelOpen = false }
        ui.addView(panel, LayoutParams(-1, -1)); if (was) panel.open()
        unitChanged()
    }

    /** CarPlay'de şarkı adı verilmiyor: solda büyük kapak, sağda düğmeler. */
    private fun coverCard(p: Palette) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; background = p.glass(context, 32); setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(16))
        bigArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, context.dp(22).toFloat()) }
        }
        addView(bigArt, lp(188, 188))
        fun b(res: Int, d: String, pad: Int, main: Boolean, f: () -> Unit) = icon(res, if (main) p.solid[1] else p.text).apply {
            contentDescription = d; val q = context.dp(pad); setPadding(q, q, q, q); background = if (main) p.tile(context, 44, p.text) else p.tile(context, 30, 0); tap(f) }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            bigPlay = b(R.drawable.ic_play, "Çal veya duraklat", 26, true) { MediaService.send(if (MediaService.playing(MediaService.controller)) 127 else 126) }
            addView(bigPlay, lp(88, 88))
            addView(LinearLayout(context).apply {
                addView(b(R.drawable.ic_prev, "Önceki", 17, false) { MediaService.send(88) }, lp(64, 64)); addView(b(R.drawable.ic_next, "Sonraki", 17, false) { MediaService.send(87) }, lp(64, 64, 8))
            }, lp(-2, -2, 0, 14))
        }, LinearLayout.LayoutParams(0, -1, 1f))
    }
    private lateinit var bigArt: ImageView
    private lateinit var bigPlay: ImageView
    private lateinit var coverBox: View

    private fun musicCard(p: Palette) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; background = p.glass(context, 32); setPadding(context.dp(18), context.dp(18), context.dp(18), context.dp(14))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            art = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true
                outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, context.dp(18).toFloat()) }
            }
            addView(art, lp(84, 84))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                title = context.label(25f, p.text, 700); artist = context.label(20f, p.dim, 500)
                addView(title); addView(artist, lp(-1, -2, 0, 7))
            }, lp(-1, -2, 18))
        })
        bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progressTintList = ColorStateList.valueOf(p.text); progressBackgroundTintList = ColorStateList.valueOf(p.dim)
            progressDrawable = context.getDrawable(R.drawable.bar)
        }
        addView(bar, lp(-1, 5, 0, 16))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER
            fun b(res: Int, d: String, main: Boolean, f: () -> Unit) = icon(res, if (main) p.solid[1] else p.text).apply {
                contentDescription = d; val q = context.dp(if (main) 21 else 18); setPadding(q, q, q, q)
                background = if (main) p.tile(context, 36, p.text) else p.tile(context, 32, 0)
                tap(f)
            }
            addView(b(R.drawable.ic_prev, "Önceki", false) { MediaService.send(88) }, lp(68, 68))
            play = b(R.drawable.ic_play, "Çal veya duraklat", true) {
                MediaService.send(if (MediaService.playing(MediaService.controller)) 127 else 126) }
            addView(play, lp(72, 72, 26))
            addView(b(R.drawable.ic_next, "Sonraki", false) { MediaService.send(87) }, lp(68, 68, 26))
        }, lp(-1, -2, 0, 12))
    }

    private fun dock(p: Palette) = LinearLayout(context).apply {
        background = p.glass(context, 40); setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
        // CarPlay: durumunu kendi üstünde taşır
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; background = p.accent(context, 30); setPadding(context.dp(24), 0, context.dp(14), 0)
            addView(icon(R.drawable.ic_carplay, p.onAccent), lp(44, 44))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(context.label(28f, p.onAccent, 700, "CarPlay"))
                status = context.label(19f, p.onAccent, 600); addView(status, lp(-2, -2, 0, 5))
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = context.dp(18) })
            wait = ProgressBar(context).apply { indeterminateTintList = ColorStateList.valueOf(p.onAccent) }
            addView(wait, lp(38, 38).apply { rightMargin = context.dp(12) })
            retry = icon(R.drawable.ic_retry, p.onAccent).apply {
                contentDescription = "Tekrar dene"; setPadding(context.dp(20), context.dp(20), context.dp(20), context.dp(20)); background = p.tile(context, 34, 0x1F000000); tap { ZLink.retry() } }
            addView(retry, lp(70, 70))
            tap { if (cover) ZLink.leave() else if (!ZLink.openByUser()) pick("zlink") }
            setOnLongClickListener { pick("zlink"); true }
        }, LinearLayout.LayoutParams(context.dp(372), -1))
        fun item(res: Int, t: String, f: () -> Unit, long: (() -> Unit)? = null, key: String? = null) = addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = p.tile(context, 30, 0); contentDescription = t
            // Chrome ve YouTube kendi çizimimiz; yerine başka uygulama seçildiyse onun simgesi
            val pkg = key?.takeIf { it == "chrome" || it == "youtube" }?.let { Prefs.app(it) }
            val own = when (pkg) { null -> null; "com.android.chrome" -> context.getDrawable(R.drawable.ic_c_chrome); "com.google.android.youtube" -> context.getDrawable(R.drawable.ic_c_youtube)
                else -> try { context.packageManager.getApplicationIcon(pkg) } catch (_: Exception) { null } }
            addView(if (own != null) ImageView(context).apply { setImageDrawable(own) } else icon(res, p.text), lp(42, 42)); addView(context.label(20f, p.text, 600, t), lp(-2, -2, 0, 8))
            tap(f); long?.let { l -> setOnLongClickListener { l(); true } }
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = context.dp(6) })
        fun app(res: Int, t: String, key: String) = item(res, t, {
            val i = Prefs.app(key)?.let { context.packageManager.getLaunchIntentForPackage(it) }
            if (i != null) go(i) else pick(key)
        }, { pick(key) }, key)
        app(R.drawable.ic_web, "Chrome", "chrome")
        app(R.drawable.ic_video, "YouTube", "youtube")
        app(R.drawable.ic_map, "Harita", "map")
        app(R.drawable.ic_phone, "Telefon", "phone")
        item(R.drawable.ic_apps, "Uygulamalar", { apps?.open() ?: go(Intent(context, AppsActivity::class.java)) })
    }

    /** Teybin kendi sesi ([Tw]). Simgeye dokununca sessize alır. */
    private fun volumeBar(p: Palette) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; background = p.glass(context, 29); setPadding(context.dp(6), 0, context.dp(12), 0)
        volumeIcon = icon(R.drawable.ic_volume, p.text).apply { contentDescription = "Sessiz"; val q = context.dp(14); setPadding(q, q, q, q); tap { Tw.toggleMute() } }
        addView(volumeIcon, lp(56, 56))
        volume = SeekBar(context).apply {
            contentDescription = "Ses"; splitTrack = false
            progressTintList = ColorStateList.valueOf(p.text); thumbTintList = ColorStateList.valueOf(p.text); progressBackgroundTintList = ColorStateList.valueOf(p.dim)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { if (user) Tw.set(v) }
                override fun onStartTrackingTouch(s: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(s: SeekBar) { postDelayed({ dragging = false; showVolume() }, 500) }
            })
        }
        addView(volume, LinearLayout.LayoutParams(0, -1, 1f))
        volumeText = context.label(20f, p.text, 600).apply { gravity = Gravity.CENTER }
        addView(volumeText, lp(36, -2))
    }
    private lateinit var volumeIcon: ImageView
    private lateinit var volumeText: TextView
    private var dragging = false
    fun showVolume() {
        if (night == null) return
        volumeBox.visibility = if (ZLink.busy || !Tw.ready) View.GONE else View.VISIBLE
        if (!Tw.ready) return
        volumeText.text = Tw.volume.toString(); volumeIcon.alpha = if (Tw.mute) .35f else 1f
        if (!dragging) { volume.max = Tw.max; volume.progress = Tw.volume }
    }

    private fun pick(what: String) = go(Intent(context, AppsActivity::class.java).putExtra("pick", what))

    fun showStatus() {
        if (night == null) return
        val st = ZLink.state
        status.text = when (st) {
            ZLink.State.NOT_SET -> "ZLink'i seçmek için dokun"
            ZLink.State.IDLE -> "Hazır"
            ZLink.State.CONNECTING -> "iPhone bağlanıyor"
            ZLink.State.CONNECTED -> if (ZLink.busy) "Görüntü bekleniyor" else "iPhone bağlı"
            ZLink.State.FAILED -> "iPhone bağlanmadı"
        }
        car.flashing = ZLink.busy; stages.show(ZLink.stage); showMusic()
        wait.visibility = if (ZLink.busy) View.VISIBLE else View.GONE
        retry.visibility = if (st == ZLink.State.FAILED) View.VISIBLE else View.GONE
    }

    private val android.media.session.MediaController.playing get() = MediaService.playing(this)

    fun showMusic() {
        if (night == null) return
        val c = MediaService.controller; val md = c?.metadata
        val t = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        // Bağlanırken aynı yerde aşamalar durur
        stages.visibility = if (ZLink.busy) View.VISIBLE else View.GONE
        val cp = MediaService.carplay
        music.visibility = if (t.isNullOrBlank() || ZLink.busy) View.GONE else View.VISIBLE
        coverBox.visibility = if (t.isNullOrBlank() && cp && !ZLink.busy) View.VISIBLE else View.GONE
        volumeBox.visibility = if (ZLink.busy || !Tw.ready) View.GONE else View.VISIBLE
        title.text = t; artist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
        bigPlay.setImageResource(if (MediaService.playing(c)) R.drawable.ic_pause else R.drawable.ic_play)
        play.setImageResource(if (MediaService.playing(c)) R.drawable.ic_pause else R.drawable.ic_play)
        val b = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: if (cp) ZLink.cover else null
        val p = Palette(night!!)
        if (b != null) { art.background = null; art.clearColorFilter(); art.setPadding(0, 0, 0, 0); art.setImageBitmap(b) }
        else { art.background = p.accent(context, 18); art.setPadding(context.dp(22), context.dp(22), context.dp(22), context.dp(22)); art.setImageResource(R.drawable.ic_music); art.setColorFilter(p.onAccent) }
        if (b != null) { bigArt.background = null; bigArt.clearColorFilter(); bigArt.setPadding(0, 0, 0, 0); bigArt.setImageBitmap(b) }
        else { bigArt.background = p.accent(context, 22); val q = context.dp(58); bigArt.setPadding(q, q, q, q); bigArt.setImageResource(R.drawable.ic_music); bigArt.setColorFilter(p.onAccent) }
        progress()
    }
    private val step = Runnable { progress() }
    /** Şarkının neresinde olduğumuz; süre bilinmiyorsa çubuk gizli. */
    private fun progress() {
        bar.removeCallbacks(step)
        val c = MediaService.controller; val st = c?.playbackState
        val d = c?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        bar.visibility = if (d > 0 && st != null) View.VISIBLE else View.INVISIBLE
        if (d <= 0 || st == null) return
        val run = c.playing
        val pos = st.position + if (run) ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong() else 0
        bar.progress = (pos * 1000 / d).toInt().coerceIn(0, 1000)
        if (run && isAttachedToWindow && ZLink.homeVisible) bar.postDelayed(step, 1000)
    }
}
