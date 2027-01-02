package com.i20.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*

/** Uygulama alanında açılan ayarlar: solda bölümler, sağda o bölümün satırları. */
@SuppressLint("ViewConstructor")
class SettingsPanel(c: Context, p: Palette, private val a: Activity, private val go: (String) -> Unit, private val cover: (Boolean) -> Unit) : Pane(c, p, R.drawable.ic_settings, 0xFF5D6470.toInt(), "Ayarlar") {
    private val tabs = listOf("Görünüm" to R.drawable.ic_look, "Düğmeler" to R.drawable.ic_apps, "CarPlay" to R.drawable.ic_carplay, "Sürüş" to R.drawable.ic_speed, "Sistem" to R.drawable.ic_settings, "Rapor" to R.drawable.ic_search, "adb" to R.drawable.ic_web)
    private var tab = 0
    private val nav = LinearLayout(c).apply { orientation = VERTICAL; setPadding(c.dp(12), c.dp(12), c.dp(8), 0) }
    private val list = LinearLayout(c).apply { orientation = VERTICAL; setPadding(c.dp(8), c.dp(12), c.dp(16), c.dp(20)) }
    private val scroll = ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(list) }
    /** Renk ya da far değişince ekran yeniden kurulur; aynı bölüm ve satırda açılabilsin. */
    fun state() = tab to scroll.scrollY
    init { addView(LinearLayout(c).apply { addView(nav, LayoutParams(c.dp(214), -1)); addView(scroll, LayoutParams(0, -1, 1f)) }, LayoutParams(-1, 0, 1f)) }
    override fun moved(open: Boolean) = cover(open)
    fun open(at: Pair<Int, Int>? = null) { tab = at?.first ?: 0; build(); if (at != null) scroll.post { scroll.scrollTo(0, at.second) } else scroll.scrollTo(0, 0); appear(at != null) }
    /** İzin ekranından dönünce durumlar yenilensin. */
    fun resumed() { if (shown) build() }

    private fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0) = LayoutParams(if (w > 0) context.dp(w) else w, if (h > 0) context.dp(h) else h).apply { leftMargin = context.dp(l); topMargin = context.dp(t) }
    /** Satır. [below]: geniş içerik başlığın altına konur. */
    private fun row(t: String, sub: String, end: View?, below: View? = null, f: (() -> Unit)? = null) = list.addView(LinearLayout(context).apply {
        orientation = VERTICAL; setPadding(context.dp(20), context.dp(14), context.dp(16), context.dp(14)); background = p.box(context, 14, p.row); minimumHeight = context.dp(68); gravity = Gravity.CENTER_VERTICAL
        addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply { orientation = VERTICAL; addView(context.label(20f, p.text, 600, t)); if (sub.isNotEmpty()) addView(context.label(15f, p.dim, 500, sub).apply { maxLines = 4; setLineSpacing(0f, 1.12f) }, lp(-1, -2, 0, 5)) }, LayoutParams(0, -2, 1f))
            end?.let { addView(it, lp(-2, -2, 16)) } })
        below?.let { addView(it, lp(-1, -2, 0, 12)) }; f?.let { g -> setOnClickListener { g() } }
    }, lp(-1, -2).apply { bottomMargin = context.dp(8) })
    private fun value(t: String) = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(context.label(18f, p.dim, 600, t).apply { maxWidth = context.dp(200) }); addView(ImageView(context).apply { setImageResource(R.drawable.ic_right); setColorFilter(p.dim) }, lp(18, 18, 8)) }
    private fun plain(t: String) = context.label(18f, p.dim, 600, t).apply { maxWidth = context.dp(220) }
    private fun action(t: String) = context.label(17f, p.onAccent, 700, t).apply { gravity = Gravity.CENTER; setPadding(context.dp(18), context.dp(11), context.dp(18), context.dp(11)); background = p.accent(context, 11) }
    private fun toggle(t: String, sub: String, on: Boolean, set: (Boolean) -> Unit) = row(t, sub, Toggle(context, p, on)) { set(!on); build() }
    private fun choice(t: String, sub: String, all: List<String>, now: Int, set: (Int) -> Unit) = row(t, sub, null, LinearLayout(context).apply {
        background = p.tile(context, 12); val q = context.dp(4); setPadding(q, q, q, q)
        all.forEachIndexed { i, n -> addView(context.label(17f, if (i == now) p.onAccent else p.text, if (i == now) 700 else 600, n).apply { gravity = Gravity.CENTER; background = if (i == now) p.accent(context, 9) else p.tile(context, 9, 0); setOnClickListener { set(i); build() } }, LayoutParams(0, context.dp(44), 1f)) } })
    private fun title(t: String, sub: String = "") { list.addView(context.label(20f, p.text, 700, t), lp(-2, -2, 6, 14)); if (sub.isNotEmpty()) list.addView(context.label(15f, p.dim, 500, sub).apply { maxLines = 3 }, lp(-1, -2, 6, 5)); list.addView(View(context), lp(1, 10)) }
    private fun log(t: String) = list.addView(TextView(context).apply { text = t; textSize = 13f; setTextColor(p.dim); typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true); val q = context.dp(18); setPadding(q, q, q, q); background = p.box(context, 14, p.row) }, lp(-1, -2))

    private fun start(i: Intent) = try { a.startActivity(i) } catch (_: Exception) { Toast.makeText(a, "Bu teypte bu ayar ekranı yok", Toast.LENGTH_LONG).show() }
    private fun has(s: String) = context.checkSelfPermission(s) == android.content.pm.PackageManager.PERMISSION_GRANTED
    private fun permit(t: String, sub: String, code: Int, vararg s: String) { val ok = has(s.last()); row(t, sub, if (ok) plain("Verildi") else action("İzin ver")) { if (!ok) a.requestPermissions(s, code) } }
    private fun ask(t: String, now: String, set: (String) -> Unit) {
        val e = EditText(context).apply { setText(now); isSingleLine = true; textSize = 24f; setSelection(now.length) }
        android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle(t).setView(e)
            .setPositiveButton("Kaydet") { _, _ -> set(e.text.toString().trim()); Look.check(); ZLink.home?.lookChanged(); build(); a.immersive() }.setNegativeButton("Vazgeç", null).show()
    }

    fun build() {
        nav.removeAllViews(); list.removeAllViews()
        tabs.forEachIndexed { i, (t, res) -> val on = i == tab; val fg = if (on) p.onAccent else p.text
            nav.addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(context.dp(16), 0, context.dp(12), 0); background = if (on) p.accent(context, 12) else p.tile(context, 12, 0)
                addView(ImageView(context).apply { setImageResource(res); setColorFilter(fg) }, lp(26, 26)); addView(context.label(19f, fg, if (on) 700 else 600, t), lp(-2, -2, 14)); setOnClickListener { tab = i; build(); scroll.scrollTo(0, 0) } }, lp(-1, 56, 0, if (i > 0) 4 else 0)) }
        when (tab) { 0 -> looks(); 1 -> buttons(); 2 -> carplay(); 3 -> driving(); 4 -> system(); 5 -> report(); else -> adb() }
    }

    private fun looks() {
        row("Vurgu rengi", Palette.accents[Prefs.accent.coerceIn(Palette.accents.indices)].first, null, LinearLayout(context).apply {
            Palette.accents.forEachIndexed { i, (n, x, y) -> addView(View(context).apply { contentDescription = n
                val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0); if (i == Prefs.accent) setStroke(context.dp(3), p.text) }
                val dot = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(x.toInt(), y.toInt())).apply { shape = GradientDrawable.OVAL }
                background = LayerDrawable(arrayOf(ring, dot)).apply { val q = context.dp(6); setLayerInset(1, q, q, q, q) }
                setOnClickListener { Prefs.accent = i; Look.check() } }, lp(50, 50, if (i > 0) 5 else 0)) } })
        row("Far bilgisi", "Farı yakınca ekrandaki aracın farları da yanar. Yakıp söndür, buradaki yazı değişmeli.", plain(when (Prefs.lights) { 1 -> "Yanıyor"; 0 -> "Sönük"; else -> "Gelmiyor" })) { build() }
        toggle("Far yanınca parlaklığı koru", "Teybin parlaklık kipini Gündüz yapar. Kapatınca Otomatik'e döner, teyp farla ekranı kısar.", Prefs.sameLight) { Tw.keepLight(it) }
        choice("Uygulama alanı", "Haritadaki ve müzikteki büyütme düğmesi de aynı işi yapar", listOf("Harita ve müzik", "Harita", "Müzik"), Prefs.pane) { Prefs.pane = it; Look.check() }
        row("Plaka", "Aracın üstünde görünür", if (Prefs.plate.isBlank()) action("Ekle") else value(Prefs.plate)) { ask("Plaka", Prefs.plate) { Prefs.plate = it.uppercase(java.util.Locale("tr", "TR")).take(12) } }
        row("İsmin", "Hızlı ayarlardaki karşılamada görünür", if (Prefs.name.isBlank()) action("Ekle") else value(Prefs.name)) { ask("İsmin", Prefs.name) { Prefs.name = it.take(20) } }
    }
    private fun buttons() {
        title("Düğmeler neyi açsın?", "CarPlay bağlıyken alt sıradakiler, Uygulamalar dışında, CarPlay'e geçer. Buradaki seçimler bağlı değilken geçerli. Düğmeye uzun basarak da değiştirebilirsin.")
        fun name(k: String) = Prefs.app(k)?.let { try { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(it, 0)).toString() } catch (_: Exception) { "Yüklü değil" } }
        for ((k, t) in listOf("map" to "Harita", "phone" to "Telefon", "youtube" to "YouTube", "chrome" to "Chrome")) row(t, "", name(k)?.let(::value) ?: action("Seç")) { go("pick:$k") }
    }
    private fun carplay() {
        row("CarPlay uygulaması", Prefs.zlink ?: "ZLink'i yüklü uygulamalardan seç", if (Prefs.zlink == null) action("Seç") else value("Değiştir")) { go("pick:zlink") }
        toggle("CarPlay'i kendiliğinden bağla", "Kapalıysa CarPlay düğmesine basınca bağlanır. Kablosuz CarPlay açılınca iPhone, teybin Bluetooth'undan ayrılır.", Prefs.autoConnect) { Prefs.autoConnect = it }
        toggle("Wi-Fi ağını erken aç", "Bağlanmayı 1-2 saniye kısaltabilir ama ilk bağlantının kopmasına yol açabilir. Sorun yaşarsan kapalı tut.", Prefs.earlyWifi) { Prefs.earlyWifi = it }
        if (Prefs.earlyWifi && !Hotspot.allowed(context)) row("Sistem ayarlarını değiştirme izni", "Yalnızca Wi-Fi ağını erken açmak için gerekli", action("İzin ver")) { start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))) }
        toggle("Bağlanınca CarPlay'e geç", "Yalnızca ana ekran açıkken geçer", Prefs.autoSwitch) { Prefs.autoSwitch = it }
        toggle("ZLink'in bekleme ekranını ört", "CarPlay gelene kadar bu ekran görünür, aşamalar alt sıradaki CarPlay düğmesinin yanında yazar. Üstte gösterme izni ister.", Prefs.cover) { Prefs.cover = it }
        if (Prefs.cover && !Settings.canDrawOverlays(context)) row("Üstte gösterme izni", "Bekleme ekranını örtmek ve ses penceresi için gerekli", action("İzin ver")) { start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
        row("ZLink ekranını izle", "Tam CarPlay gelince geçer. Düğme soluksa: Uygulama bilgisi, sağ üst menü, Kısıtlanmış ayarlara izin ver.", if (WatchService.instance != null) plain("Açık") else action("Aç")) { start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        val waits = listOf(4, 6, 8, 12, 16); choice("Bekleme süresi", "İzleme kapalıysa kullanılır, saniye", waits.map { "$it" }, waits.indexOf(Prefs.wait).coerceAtLeast(0)) { Prefs.wait = waits[it] }
        title("ZLink tanı kaydı"); log(ZLink.report() + "\n\n" + ZLink.log.joinToString("\n"))
    }
    private fun driving() {
        toggle("GPS hızı", "Konum izni ve GPS anteni ister, internet istemez", Prefs.speed) { Prefs.speed = it }
        row("GPS durumu", Gps.status() + ". Sinyal 35'in altındaysa konumu bulmak dakikalar sürer: anteni cama yakın, metalden uzak bir yere al.", action("Yenile")) { build() }
        val limits = listOf(0, 50, 82, 90, 110, 120, 130); choice("Hız uyarısı", "Ana ekran açıkken, km/sa", limits.map { if (it == 0) "Kapalı" else "$it" }, limits.indexOf(Prefs.limit).coerceAtLeast(0)) { Prefs.limit = limits[it] }
        toggle("Kemer hatırlatması", "Açılışta 10 saniye. Kemerin takılı olduğunu bilmez.", Prefs.belt) { Prefs.belt = it }
        toggle("Mola hatırlatması", "Teyp 2 saat açık kalınca", Prefs.rest) { Prefs.rest = it }
    }
    private fun system() {
        toggle("Kontak açıkken ekranı açık tut", "Marşta ekran sönerse geri açar. Kontak kapanınca karışmaz.", Prefs.stayOn) { Prefs.stayOn = it }
        if (Spare.here) { val ok = Spare.on(); row("Marşta launcher kapanmasın", "Teyp kontak düşünce uygulamaları zorla kapatır. Launcher, teybin kapatılmayacaklar listesine yazılır.", if (ok) plain("Açık") else action("Aç")) { if (!ok) { if (!Spare.add()) a.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 3); build() } } }
        permit("Konum izni", "Harita ve hız için", 1, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= 31) permit("Yakındaki cihazlar izni", "\"iPhone bulundu\" aşamasını gösterebilmek için", 2, Manifest.permission.BLUETOOTH_CONNECT)
        val media = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty().contains(context.packageName)
        row("Müzik bilgisi izni", "Çalan şarkıyı göstermek için bildirim erişimi ister", if (media) plain("Verildi") else action("İzin ver")) { start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        if (android.os.Build.VERSION.SDK_INT <= 32) permit("Kapak resmi izni", "CarPlay'de çalan şarkının kapağı için depolama okuma izni", 3, Manifest.permission.READ_EXTERNAL_STORAGE)
        row("Varsayılan ana ekran", "Eski ana ekranına buradan geri dönebilirsin", value("Değiştir")) { start(Intent(Settings.ACTION_HOME_SETTINGS)) }
        row("Android ayarları", "", value("Aç")) { start(Intent(Settings.ACTION_SETTINGS)) }
        list.addView(context.label(14f, p.dim, 500, "Harita: © OpenStreetMap katkıcıları, ODbL (openstreetmap.org/copyright). Araç görselleri yapay zekâyla üretildi. Yazı tipi: Inter, OFL.").apply { maxLines = 5 }, lp(-1, -2, 6, 8))
    }
    private fun report() {
        row("Raporu kopyala", "Cihaz, ZLink ve uygulama bilgileri. Sorun bildirirken işe yarar.", action("Kopyala")) {
            context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("rapor", ZLink.fullReport())); Toast.makeText(a, "Rapor kopyalandı", Toast.LENGTH_SHORT).show() }
        title("Kontak, ekran ve far kaydı"); log(ZLink.diary(40))
        val g = Bloat.scan(context)
        for (k in Bloat.Kind.values()) { val l = g[k].orEmpty(); title("${k.title} (${l.size})", k.note)
            if (k != Bloat.Kind.KEEP) l.forEach { b -> row(b.name, b.pkg, value(if (b.off) "Kapalı" else "${b.mb} MB")) { start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${b.pkg}"))) } } }
    }
    private fun adb() {
        val on = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1; val port = Adb.port()
        row("İzin penceresini sabitle", "Titreyip kapanan adb izin penceresinin ekranda kalmasını dener. Teyp yeniden başlayınca silinir.", if (port.isNotEmpty() && port != "0") plain("Hazır: $port") else action("Dene")) {
            val ok = Adb.prepare(); build()
            android.app.AlertDialog.Builder(a).setTitle(if (ok) "Oldu" else "Sistem izin vermedi").setMessage(if (ok) "Şimdi Mac'ten bağlanmayı dene. İzin penceresi ekranda kalmalı." else "Hiçbir şey değişmedi. Ayrıntılar CarPlay bölümündeki kayıtta.").setPositiveButton("Tamam", null).show() }
        // Android 11 öncesinde kablosuz hata ayıklama ekranı yok
        if (android.os.Build.VERSION.SDK_INT >= 30) row("Kablosuz hata ayıklama", "Teybin gizlediği Android ekranını açar. Aç, sonra \"Eşleme koduyla cihaz eşle\"ye bas.", action("Aç")) {
            val i = Intent("android.service.quicksettings.action.QS_TILE_PREFERENCES").setPackage("com.android.settings").putExtra(Intent.EXTRA_COMPONENT_NAME, android.content.ComponentName("com.android.settings", "com.android.settings.development.qstile.DevelopmentTiles\$WirelessDebugging"))
            try { a.startActivity(i); ZLink.note("Kablosuz hata ayıklama ekranı istendi") } catch (e: Exception) { ZLink.note("Kablosuz hata ayıklama açılmadı: ${e.message}"); Toast.makeText(a, "Açılmadı. Önce geliştirici seçeneklerini aç.", Toast.LENGTH_LONG).show() } }
        row("Geliştirici seçenekleri", "USB hata ayıklamayı buradan açıp kapatırsın", value("Aç")) { start(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
        row("USB hata ayıklama", "İş bitince geliştirici seçeneklerinden kapat", plain(if (on) "Açık" else "Kapalı"))
        list.addView(context.label(15f, p.dim, 500, "Mac ve teyp aynı Wi-Fi ağında olmalı. Kablosuz CarPlay bağlanınca Wi-Fi ve adb kopabilir.").apply { maxLines = 3 }, lp(-1, -2, 6, 8))
    }
}
