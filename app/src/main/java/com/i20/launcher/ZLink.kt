package com.i20.launcher

import android.annotation.SuppressLint
import android.content.*
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import java.text.SimpleDateFormat
import java.util.*

/**
 * ZLink'e dokunmadan, dışarıdan yönetir. Paket adı kullanıcının teypte seçtiği uygulamadan gelir.
 * Sinyaller teypteki ZLink 6.2.12'nin kaydından: ACTION_ZJ_PHONEFOUND (telefon bulundu, ZLink hemen ardından
 * kendini öne atar), MAIN_PAGE_SHOW/HIDDEN, CONNECTED, MAIN_AUDIO_START, REFRESH_JEPG (kapak resmi).
 */
@SuppressLint("StaticFieldLeak")
object ZLink {
    enum class State { NOT_SET, IDLE, CONNECTING, CONNECTED, FAILED }

    private val START = listOf(
        "zjinnova.intent.action.START_ZLINK_SERVICE",
        "zjinnova.android.intent.action.START_DAEMON_SERVICE",
    )
    private const val STATUS_ACTION = "com.zjinnova.zlink"
    private const val TIMEOUT = 45_000L

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    var curtain: HomeView? = null; private set
    /** Launcher'daki ana ekran. */
    var home: HomeView? = null
    /** Tamamlanan aşama: 1 ZLink başladı, 2 iPhone bulundu, 3 bağlandı, 4 görüntü hazır */
    var stage = 0; private set
    /** Bağlandı ama CarPlay görüntüsü henüz gelmedi. */
    private var waiting = false
    private var clear = 0
    private var homeLeft = 0L
    private var userOpened = false
    val busy get() = state == State.CONNECTING || waiting
    private var startedAt = 0L
    val log = ArrayDeque<String>()

    var state = State.IDLE; private set
    var connectedAt = 0L; private set
    /** Emülatör denemesi: bağlantı durumunu taklit eder. */
    fun demo(s: Int, step: Int) { state = State.values()[s]; stage = step; changed() }
    /** Ana ekran önde mi? Değilse asla kendiliğimizden ekran değiştirmeyiz (ör. geri görüş kamerası). */
    var homeVisible = false
        set(v) { if (field && !v) { homeLeft = SystemClock.elapsedRealtime(); pushedAway() }; field = v
            spare?.visibility = if (v) android.view.View.VISIBLE else android.view.View.INVISIBLE // başka uygulamanın üstünde durmasın
            if (v) { if (returning) { returning = false; main.postDelayed({ if (homeVisible && !waiting) dropCurtain() }, 250) }
                userOpened = false; if (pending) { pending = false; if (state == State.CONNECTED && Prefs.autoSwitch) main.post { enter(true) } } } }
    private var wokeAt = 0L
    val justWoke get() = SystemClock.elapsedRealtime() - wokeAt < 30_000
    /** Launcher'dan bir uygulama açıldı: öne gelen ZLink değil, örtme. */
    var ownLaunch = -10_000L
    /** Teyp uyanınca son açık uygulamayı (ZLink) haber vermeden öne alıyor. ZLink "açıldım" diyene kadar beyaz ekranı görünürdü;
     * bu yüzden ana ekran arkaya itildiği an örtülür. Gelen ZLink değilse örtü hemen kalkar. */
    private fun pushedAway() {
        val now = SystemClock.elapsedRealtime()
        if (Car.zlinkWasFront && state != State.CONNECTED && Car.interactive && !userOpened && now - wokeAt < 20_000 && now - ownLaunch > 1500) {
            Car.zlinkWasFront = false
            note("Teyp kapanmadan önceki ZLink'i öne aldı, ana ekrana dönülüyor")
            if (curtain == null && Prefs.cover && Settings.canDrawOverlays(app)) raiseCurtain()
            return goHome()
        }
        if (state != State.CONNECTING || !Car.interactive || curtain != null || userOpened || !Prefs.cover || now - wokeAt > 20_000 || now - ownLaunch < 1500 || !Settings.canDrawOverlays(app)) return
        // Teyp bazen bizim ana ekranımızı yeniden açıyor: hemen geri geldiyse örtüyü harcama
        main.postDelayed({ if (!homeVisible && curtain == null && state == State.CONNECTING) coverPushed() }, 80)
    }
    /** Launcher'ı öne alır; örtü varsa ana ekran gerçekten gelince kalkar. ZLink arkada bağlanmayı sürdürür. */
    private var returning = false
    private fun goHome() {
        returning = true
        main.postDelayed({
            // Arka plandan ekran açmak "üstte gösterme" izniyle serbesttir
            if (!homeVisible) try { app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } catch (e: Exception) { note("Ana ekrana dönülemedi: ${e.message}") }
        }, 120)
        main.postDelayed({ if (returning) { returning = false; if (!waiting) dropCurtain() } }, 5000)
    }
    /** ZLink gerçekten önde mi? "Gizlendim" haberi gelmeyebilir, ana ekran öndeyse önde değildir. */
    val front get() = page && !homeVisible
    private fun coverPushed() {
        note("Uyanışta ana ekran arkaya itildi, örtülüyor"); raiseCurtain()
        main.postDelayed({ if (curtain != null && !page && state == State.CONNECTING) { note("Öne gelen ZLink değil, örtü kaldırıldı"); dropCurtain(); main.postDelayed(::prepare, 500) } }, 1200)
    }
    /** Teyp açılırken ana ekran gelmeden bağlantı fark edildi: ana ekran gelince CarPlay'e geç. */
    private var pending = false
    private fun changed() { PhoneSong.check(); home?.showStatus(); curtain?.showStatus() }
    /** Ana ekran geçiş animasyonunu yapıp [open] çağırır. */
    var onReady: (() -> Unit)? = null

    fun init(c: Context) {
        app = c.applicationContext; wokeAt = SystemClock.elapsedRealtime()
        listen(IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }, screen, false)
        listen(IntentFilter(STATUS_ACTION), status, true)
        listen(IntentFilter("com.zjinnova.zlink.action.BACKCAR_START"), reverse, true)
        Hotspot.init(app)
        listen(IntentFilter(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED), phone, true)
    }

    private fun listen(f: IntentFilter, r: BroadcastReceiver, exported: Boolean) {
        if (Build.VERSION.SDK_INT >= 33)
            app.registerReceiver(r, f, if (exported) Context.RECEIVER_EXPORTED else Context.RECEIVER_NOT_EXPORTED)
        else app.registerReceiver(r, f)
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            mark(if (i.action == Intent.ACTION_SCREEN_ON) "Ekran açıldı" else "Ekran kapandı")
            if (i.action == Intent.ACTION_SCREEN_ON) { Car.screenOn(); settle(); autoStart() } else { darkAt = SystemClock.elapsedRealtime(); Car.screenOff() }
        }
    }
    /** Ekran kapanınca hiçbir şey sıfırlanmaz; açılınca ne kadar kapalı kaldığına bakılır. Kısaysa marştır, durum korunur.
     * Ana ekran bazen sistemin "ekran açıldı" haberinden önce gelir, o yüzden ikisi de çağırır. */
    private var darkAt = 0L
    fun settle() {
        if (darkAt == 0L || !Car.interactive) return
        val gap = SystemClock.elapsedRealtime() - darkAt; darkAt = 0L; wokeAt = SystemClock.elapsedRealtime()
        if (gap < Car.BLIP) return mark("Kısa kesinti (${gap / 1000.0} sn), durum korundu")
        App.instance.wake(); reset(); set(State.IDLE)
    }
    /** Kontak gidip geldi. Teyp bu sırada ZLink'i kapatır; ekran sıfırlanmadan yeniden başlatılır. */
    fun ignition(gap: Long) {
        settle(); if (gap >= Car.BLIP) return
        mark("Kontak ${gap / 1000.0} sn sonra geri geldi"); wokeAt = SystemClock.elapsedRealtime()
        // Teyp ZLink'i kapattı; "koptu" haberi gelmeden ölmüş olabilir
        if (state == State.CONNECTED) { reset(); set(State.IDLE) }
        if (state == State.CONNECTING) Prefs.zlink?.let(::launch) else autoStart()
    }
    /** Far, renk ya da yerleşim değişti. */
    fun lookChanged() { home?.lookChanged(); curtain?.lookChanged(); spare?.lookChanged(); VolumePopup.prepare() }

    /** Geri vites: kamera örtünün altında kalmasın. */
    private val reverse = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { note("Geri vites"); if (curtain != null) { waiting = false; dropCurtain() } } }
    private val phone = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { note("Bluetooth cihazı bağlandı"); if (state == State.CONNECTING) step(2) }
    }
    private fun step(n: Int) { if (n > stage) stage = n; changed() }

    private val status = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            @Suppress("DEPRECATION")
            val extras = i.extras?.keySet()?.joinToString { "$it=${i.extras?.get(it)}" } ?: "-"
            note("Yayın: ${i.action} [$extras]")
            when (i.getStringExtra("status")?.uppercase(Locale.ROOT)) {
                "ACTION_ZJ_PHONEFOUND" -> found()
                "MAIN_PAGE_SHOW" -> { page = true; again(); if (state == State.CONNECTING) cover() else if (waiting) soon(2300)
                    // Uyanışta teybin açtığı ZLink geç çizilirse örtü kaçabilir: kullanıcı açmadıysa ana ekrana dön
                    val now = SystemClock.elapsedRealtime()
                    if (!homeVisible && curtain == null && !userOpened && (state == State.CONNECTING || state == State.FAILED) && homeLeft - wokeAt in 0..20_000 && now - homeLeft < 15_000 && homeLeft - ownLaunch > 1500) { note("ZLink uyanışta önde kaldı, ana ekrana dönülüyor"); goHome() } }
                "MAIN_PAGE_HIDDEN" -> { page = false; if (curtain != null && homeVisible) dropCurtain() }
                "CONNECTED" -> { i.getStringExtra("phoneMode")?.let { Prefs.wireless = it.contains("wireless") }; connected() }
                "MAIN_AUDIO_START" -> { audio = true; alive("ses başladı"); changed() }
                "MAIN_AUDIO_STOP" -> { audio = false; changed() }
                "REFRESH_JEPG" -> { jpegAt = SystemClock.elapsedRealtime(); alive("kapak geldi"); main.postDelayed(::loadCover, 350)
                    if (waiting && clear >= 0) main.postDelayed({ if (clear >= 0) ready() }, 900) }
                "DISCONNECT", "DISCONNECTED" -> { lostAt = SystemClock.elapsedRealtime(); audio = null; cover = null; if (state == State.CONNECTED) lost() }
                // Diğer durumlar tanı kaydına düşer.
            }
        }
    }
    /** ZLink'in ekranı önde mi? */
    private var page = false
    private var retries = 0
    /** Bağlantı koptu. Ekranda ZLink'in boş bekleme ekranı kalmasın; hemen koptuysa bir kez daha bağlan. */
    private fun lost() {
        val lived = SystemClock.elapsedRealtime() - connectedAt; val under = front; val top = curtain
        if (lived > 60_000) retries = 0
        if (under && top != null) { main.removeCallbacksAndMessages(null); waiting = false; stage = 0 } else reset()
        set(State.FAILED); note("CarPlay ${lived / 1000} sn sonra koptu")
        if (under) { userOpened = false; if (curtain == null && Prefs.cover && Settings.canDrawOverlays(app)) raiseCurtain(); goHome() }
        // Kontak kapanırken de kopar: o zaman deneme, kontak dönünce zaten yeniden bağlanılır
        if (lived < 30_000 && retries < 3 && Prefs.autoConnect) main.postDelayed({
            if (state == State.FAILED && Car.power != 1 && Car.power != 4 && Car.interactive) { retries++; note("Hemen koptu, yeniden bağlanılıyor ($retries)"); start(true) }
        }, 2500)
    }
    private var lostAt = -60_000L
    /** Son kapak resmi yayını: müzik komutunun işe yaradığını da gösterir. */
    var jpegAt = 0L; private set

    /** CarPlay'de ses çalıyor mu? null: henüz bilinmiyor. */
    var audio: Boolean? = null; private set
    /** Çalan şarkının kapağı: ZLink bunu /sdcard/cp.jpg dosyasına yazar. */
    var cover: android.graphics.Bitmap? = null; private set
    private var beside = ""
    private fun abs(v: Long) = if (v < 0) -v else v
    fun loadCover() {
        try {
            val f = java.io.File(android.os.Environment.getExternalStorageDirectory(), "cp.jpg")
            if (System.currentTimeMillis() - f.lastModified() > SystemClock.elapsedRealtime()) return // önceki açılıştan
            // Kapakla birlikte yazılan başka dosya varsa rapora geçsin: şarkı adı orada olabilir
            f.parentFile?.listFiles()?.filter { it != f && it.isFile && abs(it.lastModified() - f.lastModified()) < 5000 }?.joinToString { "${it.name} (${it.length()} bayt)" }?.takeIf { it.isNotEmpty() && it != beside }?.let { beside = it; note("Kapakla birlikte yazılan: $it") }
            android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 3 })?.let { cover = it; changed() }
        } catch (e: Exception) { note("Kapak okunamadı: ${e.message}") }
    }
    fun unitChanged() { home?.unitChanged(); curtain?.unitChanged() }

    /** Bağlandı yayınını kaçırdıysak (teyp açılırken ZLink bizden önce bağlanır) diğer izlerden anla. */
    fun alive(why: String) {
        if (state == State.CONNECTED || Prefs.zlink == null || SystemClock.elapsedRealtime() - lostAt < 5000) return
        note("CarPlay zaten bağlı: $why"); connected(true)
    }

    /** ZLink telefonu buldu ve birazdan öne çıkacak: ondan önce örtüyü kur. */
    private fun found() {
        Hotspot.phoneFound()
        if (state == State.CONNECTED) return
        if (state != State.CONNECTING) { startedAt = SystemClock.elapsedRealtime(); state = State.CONNECTING }
        main.removeCallbacksAndMessages(null); step(2)
        main.postDelayed({ if (state == State.CONNECTING) { note("Telefon bulundu ama bağlanmadı"); failed() } }, 40_000)
        cover()
    }

    private fun cover() {
        if (curtain != null || !busy || userOpened || !Prefs.cover) return
        if (!homeVisible && SystemClock.elapsedRealtime() - homeLeft > 2500) return
        if (!Settings.canDrawOverlays(app)) return note("Örtülemedi: üstte gösterme izni yok")
        note("ZLink öne çıkıyor, örtülüyor"); raiseCurtain()
    }

    /** Kendiliğinden başlatma; ayardan kapatılabilir. */
    fun autoStart() { if (Prefs.autoConnect || Prefs.zlink == null) start() }

    /** [keep]: ana ekrana dönüş sürüyorsa onu yarıda kesme. */
    fun start(keep: Boolean = false) {
        val pkg = Prefs.zlink ?: return set(State.NOT_SET)
        if (state == State.CONNECTING || state == State.CONNECTED) return
        if (!keep || !returning) reset()
        startedAt = SystemClock.elapsedRealtime()
        set(State.CONNECTING)
        val found = launch(pkg)
        main.postDelayed(::fallback, if (found) TIMEOUT else 800); main.postDelayed(::prepare, 2000)
    }
    private fun launch(pkg: String): Boolean {
        val targets = START.flatMap { a ->
            app.packageManager.queryBroadcastReceivers(Intent(a).setPackage(pkg), 0)
                .filter { it.activityInfo.exported }
                .map { Intent(a).setClassName(pkg, it.activityInfo.name) }
        }
        note("Başlat: $pkg, uygun komut: ${targets.size}")
        targets.forEach {
            // Öncelikli kuyruk şart: sıradan yayın teyp açılırken BOOT_COMPLETED kuyruğunun arkasında 14 sn bekliyordu
            try { app.sendBroadcast(it.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)); step(1); note("Gönderildi: ${it.action}") }
            catch (e: SecurityException) { note("Reddedildi: ${it.action}: ${e.message}") }
        }
        return targets.isNotEmpty()
    }

    fun retry() { reset(); set(State.IDLE); start() }

    private fun fallback() { if (state == State.CONNECTING) { note("Bağlantı sinyali gelmedi"); failed() } }
    /** Bağlanamadı: örtünün altında ZLink'in bekleme ekranı kaldıysa onu göstermeden ana ekrana dön. */
    private fun failed() {
        val under = curtain != null && !homeVisible
        if (!under) reset() else { main.removeCallbacksAndMessages(null); waiting = false; stage = 0 }
        set(State.FAILED); if (under) goHome()
    }

    private fun connected(late: Boolean = false) {
        if (state == State.CONNECTED) return
        if (startedAt > 0) note("Bağlandı (${(SystemClock.elapsedRealtime() - startedAt) / 1000.0} sn)")
        main.removeCallbacksAndMessages(null)
        state = State.CONNECTED; connectedAt = SystemClock.elapsedRealtime(); MediaService.refresh(); if (late) loadCover()
        val switch = curtain != null || (Prefs.autoSwitch && homeVisible)
        if (!switch) { pending = late && SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() < 30_000; stage = 4; changed(); return }
        enter(late)
    }

    /** CarPlay'e geçiş. [late]: bağlantı bizden önce kurulmuş, görüntü büyük olasılıkla hazır. */
    private fun enter(late: Boolean) {
        stage = 0
        waiting = true; clear = 0; step(3)
        if (curtain == null && Prefs.cover && Settings.canDrawOverlays(app)) raiseCurtain()
        if (curtain != null && Prefs.autoSwitch && !front) openUnder()
        // Perde izni yoksa kendi ekranımızda bekleyip sonra geçeriz.
        main.postDelayed({ note("Süre doldu, geçiliyor"); ready() }, if (late) 4000 else Prefs.wait * 1000L)
        if (curtain != null) main.postDelayed(probe, 600)
        if (front) soon(1900)
    }
    /** ZLink bağlandı haberini ilk görüntü karesiyle birlikte veriyor, çizmesi teypte 0,8 ile 2,4 sn arasında ölçüldü. Erken kalkarsa ZLink'in beyaz ekranı görünür. */
    private fun soon(ms: Long) { main.postDelayed({ if (waiting && clear >= 0) { note("CarPlay görüntüsü hazır"); ready() } }, ms) }

    /** İzleme açıksa ZLink'in bekleme yazısı kaybolana kadar örter. */
    private val probe = object : Runnable {
        override fun run() {
            if (!waiting) return
            when (Prefs.zlink?.let { WatchService.instance?.waiting(it) }) {
                true -> if (clear >= 0) { clear = -1; note("ZLink bekleme ekranı görüldü")
                    main.removeCallbacksAndMessages(null); main.postDelayed({ note("Bekleme çok uzadı"); ready() }, 30_000) }
                false -> if (clear < 0) { clear = 1 } else if (clear > 0 && ++clear > 3) { note("CarPlay görüntüsü geldi"); ready(); return }
                // Yazıyı görmüştük, artık pencere okunamıyor: görüntü gelmiş say
                null -> if (clear < 0) clear = 1 else if (clear > 0 && ++clear > 3) { note("CarPlay görüntüsü geldi (pencere okunamıyor)"); ready(); return }
            }
            main.postDelayed(this, 300)
        }
    }

    private fun ready() {
        if (!waiting) return
        waiting = false; main.removeCallbacksAndMessages(null); step(4)
        if (curtain != null) main.postDelayed(::dropCurtain, 450)
        else if (homeVisible) onReady?.invoke()
    }

    /** İzleme servisinden: öne gelen uygulama. */
    fun windowOpened(pkg: String) {
        if (pkg == app.packageName || pkg == "com.android.systemui" || pkg == "android") return
        if (pkg == Prefs.zlink) {
            if (state == State.CONNECTING) cover()
        } else if (curtain != null) { note("$pkg öne geldi, perde kaldırıldı"); waiting = false; dropCurtain() }
    }

    /** Kullanıcı butona bastı: ZLink'i olduğu gibi göster. */
    // CarPlay'in kendi ekranları. ZLink'in direksiyon tuşları için kullandığı kodlar.
    const val MAP = 1504; const val PHONE = 1505; const val PLAYING = 1507; const val HOME = 1508
    private var want = 0; private var wantAt = 0L
    /** CarPlay bağlıysa onu istenen ekranda açar. Bağlı değilse false: çağıran teypteki uygulamayı açar. */
    fun show(code: Int): Boolean {
        if (state != State.CONNECTED || Prefs.zlink == null) return false
        if (curtain != null) leave()
        want = code; wantAt = SystemClock.elapsedRealtime(); ask(); return openByUser()
    }
    private fun ask() { note("CarPlay ekranı istendi: $want"); app.sendBroadcast(Intent(STATUS_ACTION).setPackage(Prefs.zlink).putExtra("command", "REQ_SPEC_FUNC_CMD").putExtra("specFuncCode", want)) }
    /** ZLink arkadayken gelen isteği kaçırabilir; öne gelince bir kez daha istenir. */
    private fun again() { if (want != 0 && SystemClock.elapsedRealtime() - wantAt < 4000) main.postDelayed({ if (want != 0) { ask(); want = 0 } }, 300) }
    fun openByUser(): Boolean { userOpened = true; return open() }

    fun open(): Boolean {
        val i = Prefs.zlink?.let { app.packageManager.getLaunchIntentForPackage(it) } ?: return false
        app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        return true
    }

    /** Kullanıcı örtüden çıktı. */
    fun leave() { userOpened = true; waiting = false; if (state == State.CONNECTED) stage = 4; dropCurtain(); changed() }

    /** Önceden kurulmuş, gizli bekleyen örtü. Haber gelince kurulsaydı teyp yeni açılmışken ZLink'in beyaz ekranı önce görünürdü. */
    private var spare: HomeView? = null
    /** Ses penceresinin altında kalması gereken en üst örtü. */
    val top get() = curtain ?: spare
    private fun prepare() {
        if (curtain != null || spare != null || !Prefs.cover || !Settings.canDrawOverlays(app)) return
        spare = build().apply { prebuild(home) }; VolumePopup.prepare(); note("Örtü hazır bekliyor")
    }
    /** Tamamen saydam ve dokunulmaz kurulur: yüzeyi hazırdır, göstermek yalnızca saydamlığı değiştirir. */
    private fun build(): HomeView {
        val v = HomeView(designContext(app), true)
        // İzleme açıksa sağda 1 piksel açık kalır: sistem ZLink'i "tamamen örtülü" sayarsa izleme servisi onu göremez. Kapalıysa gerek yok, orada beyaz çizgi görünür.
        val gap = if (WatchService.instance != null) 1 else 0
        val m = android.util.DisplayMetrics().also { @Suppress("DEPRECATION") app.getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(0).getRealMetrics(it) }
        val lp = WindowManager.LayoutParams(m.widthPixels - gap, m.heightPixels, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT; alpha = 0f; windowAnimations = 0; if (Build.VERSION.SDK_INT >= 30) { fitInsetsTypes = 0 }
                if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        app.getSystemService(WindowManager::class.java).addView(v, lp)
        return v
    }

    /** ZLink'in üstünde launcher'ın kendisini gösterir. */
    private fun raiseCurtain() {
        if (curtain != null) return
        val t = SystemClock.elapsedRealtime(); val ready = spare != null
        val v = spare ?: build(); spare = null; curtain = v; up = false
        v.visibility = android.view.View.VISIBLE
        val l = v.layoutParams as WindowManager.LayoutParams
        l.alpha = 1f; l.flags = l.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        app.getSystemService(WindowManager::class.java).updateViewLayout(v, l)
        v.prebuild(if (ready) null else home)
        // Önce ekrana gelsin; GPS, saat ve 3D sahne ondan sonra başlar
        v.reveal { if (curtain === v) { v.start(); home?.let(v::continueFrom); }; note("Örtü ekranda: ${SystemClock.elapsedRealtime() - t} ms, önceden hazır=$ready"); if (curtain === v) { up = true; onUp?.invoke(); onUp = null } }
        VolumePopup.prepare() // örtünün üstünde kalsın
    }
    private var up = false
    private var onUp: (() -> Unit)? = null
    /** Örtü gerçekten ekrana çizilince ZLink'i öne alır. */
    private fun openUnder() {
        if (up) return Unit.also { open() }
        var done = false; val go = { if (!done && waiting) { done = true; if (!front) open() } }
        onUp = go; main.postDelayed({ go() }, 1500)
    }

    private fun dropCurtain() {
        curtain?.let { it.stop(); app.getSystemService(WindowManager::class.java).removeView(it) }
        curtain = null; onUp = null; up = false
        // Bağlanırken örtü yeniden gerekebilir: hazırda beklemezse ZLink yaklaşık 1 sn görünüyor
        if (state == State.CONNECTING) main.postDelayed(::prepare, 300)
    }

    private fun reset() { main.removeCallbacksAndMessages(null); waiting = false; stage = 0; dropCurtain() }
    private fun set(s: State) { state = s; changed() }

    fun note(s: String) {
        android.util.Log.i("i20", s)
        synchronized(log) { log.addFirst(clock.format(Date()) + "  " + s); while (log.size > 600) log.removeLast() }
    }
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
    private val day = SimpleDateFormat("dd.MM HH:mm:ss", Locale.ROOT)
    private val disk = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val diary get() = java.io.File(App.instance.filesDir, "gunluk.txt")
    /** Kontak, ekran ve far olayları: launcher kapatılsa da kaybolmasın diye diske de yazılır. */
    fun mark(s: String) {
        note(s); val line = synchronized(log) { day.format(Date()) } + "  " + s + "\n"
        disk.execute { try { val f = diary; if (f.length() > 60_000) f.writeText(f.readText().takeLast(30_000).substringAfter('\n')); f.appendText(line) } catch (_: Exception) {} }
    }
    /** En yeni üstte. */
    fun diary(n: Int) = try { diary.readLines().takeLast(n).reversed().joinToString("\n") } catch (_: Exception) { "" }

    /** Mühendis, fabrika ve teyp üreticisinin dışarıya açık ekranları. Hiçbiri açılmaz: aralarında sıfırlama ekranı olabilir. */
    private fun hidden(): String {
        val r = Regex("engineer|factory|adb|debug|hidden|(^|\\.)tw(\\.|$)", RegexOption.IGNORE_CASE)
        @Suppress("DEPRECATION")
        return app.packageManager.getInstalledPackages(1 or 2 or 4).flatMap { p ->
            fun l(t: String, a: Array<out android.content.pm.ComponentInfo>?) = a.orEmpty().filter { it.exported && (r.containsMatchIn(p.packageName) || r.containsMatchIn(it.name)) }.map { "  $t ${p.packageName}/${it.name}" }
            l("ekran", p.activities) + l("alıcı", p.receivers) + l("servis", p.services)
        }.joinToString("\n")
    }

    /** Kopyalanabilen tam kayıt: cihaz, bellek, müzik, ses ve uygulama listesi. */
    fun fullReport(): String {
        val pm = app.packageManager; val mb = 1024 * 1024L
        val mem = android.app.ActivityManager.MemoryInfo().also { app.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(it) }
        val st = android.os.StatFs("/data"); val am = app.getSystemService(android.media.AudioManager::class.java)
        val c = MediaService.controller; val ps = c?.playbackState
        val own = pm.getPackageInfo(app.packageName, 0).versionName
        @Suppress("DEPRECATION")
        val apps = pm.getInstalledPackages(0).sortedBy { it.packageName }.joinToString("\n") { p ->
            val a = p.applicationInfo!!
            val kind = (if (a.flags and 1 != 0) "sistem" else "kullanıcı") + (if (a.flags and 128 != 0) ",güncel" else "") + (if (!a.enabled) ",KAPALI" else "") + (if (a.flags and 0x200000 != 0) ",durmuş" else "")
            "  ${p.packageName} | ${pm.getApplicationLabel(a)} | ${p.versionName} | $kind | ${java.io.File(a.sourceDir).length() / mb} MB | ${a.sourceDir.substringBeforeLast('/')}"
        }
        return """i20 Launcher $own
Cihaz: ${Build.MANUFACTURER} ${Build.MODEL} | ${Build.BOARD} ${Build.HARDWARE} | Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}
Yapı: ${Build.DISPLAY}
Bellek: boş ${mem.availMem / mb} / ${mem.totalMem / mb} MB | Depo: boş ${st.availableBytes / mb} / ${st.totalBytes / mb} MB | Açık kalma: ${SystemClock.elapsedRealtime() / 60000} dk
İzinler: üstte=${Settings.canDrawOverlays(app)} izleme=${WatchService.instance != null}
Ses: ${(0..5).joinToString { "$it=${am.getStreamVolume(it)}/${am.getStreamMaxVolume(it)}" }} sabit=${am.isVolumeFixed}
Şarkı bağlantısı: ${PhoneSong.status}, ad ${if (PhoneSong.known) "var" else "yok"}, süre ${PhoneSong.duration / 1000} sn
Müzik: ${c?.packageName} durum=${ps?.state} eylem=${ps?.actions} alanlar=${c?.metadata?.keySet()?.joinToString()}
ZLink durumu: $state aşama $stage
Teyp sesi: ${Tw.volume}/${Tw.max} sessiz=${Tw.mute} | parlaklık ${Tw.light} | akü ${Tw.volts} | far ${Prefs.lights} | kontak ${Car.power}

== Kontak, ekran ve far
${diary(200)}

== ZLink
${report()}

== Kayıt
${synchronized(log) { log.joinToString("\n") }}

== adb
${Adb.dump()}

== Gizli ekranlar (yalnızca liste)
${hidden()}

== Uygulamalar
$apps
"""
    }

    /** Teypte bir kez bakıp not almak için: ZLink'in dışarıya açık parçaları. */
    fun report(): String {
        val pkg = Prefs.zlink ?: return "ZLink seçilmedi"
        val pm = app.packageManager
        @Suppress("DEPRECATION")
        val i = try { pm.getPackageInfo(pkg, 1 or 2 or 4) } catch (e: PackageManagerNotFound) { return "$pkg bulunamadı" }
        fun list(t: String, a: Array<out android.content.pm.ComponentInfo>?) =
            a.orEmpty().filter { it.exported }.joinToString("\n") { "  $t ${it.name}" }
        return "$pkg  ${i.versionName}\n" + list("alıcı", i.receivers) + "\n" + list("servis", i.services) + "\n" + list("ekran", i.activities)
    }
}
typealias PackageManagerNotFound = android.content.pm.PackageManager.NameNotFoundException
