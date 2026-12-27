package com.i20.launcher

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.*

/** Solda bölümler, sağda o bölümün ayarları. */
class SettingsActivity : Activity() {
    private var tab = 0
    private val tabs = listOf("CarPlay" to R.drawable.ic_carplay, "Görünüm" to R.drawable.ic_look, "Sürüş" to R.drawable.ic_speed, "Sistem" to R.drawable.ic_settings, "Rapor" to R.drawable.ic_apps, "adb" to R.drawable.ic_web)
    override fun attachBaseContext(b: Context) = super.attachBaseContext(designContext(b))
    override fun onCreate(s: Bundle?) { super.onCreate(s); tab = s?.getInt("tab") ?: 0 }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("tab", tab) }
    override fun onResume() { super.onResume(); build(); immersive() }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { ZLink.loadCover(); build() }

    private lateinit var p: Palette
    private lateinit var list: LinearLayout

    private fun row(t: String, sub: String, end: View, f: () -> Unit) = list.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(28), dp(16), dp(24), dp(16)); minimumHeight = dp(96); background = p.glass(context, 28)
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL
            addView(label(25f, p.text, 600, t))
            if (sub.isNotEmpty()) addView(label(18f, p.dim, 500, sub).apply { maxLines = 2 }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(end, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(20) })
        setOnClickListener { f() }
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

    private fun value(t: String) = label(22f, p.text, 600, t).apply { maxWidth = dp(260) }
    private fun action(t: String) = label(21f, p.onAccent, 700, t).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(14), dp(24), dp(14)); background = p.accent(context, 26) }
    private fun toggle(t: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
        val sw = Switch(this).apply {
            isChecked = on; isClickable = false; scaleX = 1.5f; scaleY = 1.5f; setPadding(0, 0, dp(12), 0)
            val st = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(st, intArrayOf(p.accent[1], p.dim)); trackTintList = ColorStateList(st, intArrayOf(p.accent[1], p.dim))
        }
        row(t, sub, sw) { set(!on); build() }
    }
    private fun choice(t: String, sub: String, all: List<String>, now: Int, set: (Int) -> Unit) {
        val seg = LinearLayout(this).apply { background = p.tile(context, 26); setPadding(dp(5), dp(5), dp(5), dp(5)) }
        all.forEachIndexed { i, n -> seg.addView(label(20f, if (i == now) p.onAccent else p.text, if (i == now) 700 else 600, n).apply {
            gravity = Gravity.CENTER; setPadding(dp(18), 0, dp(18), 0); background = if (i == now) p.accent(context, 22) else p.tile(context, 22, 0)
            setOnClickListener { set(i); build() } }, LinearLayout.LayoutParams(-2, dp(56))) }
        row(t, sub, seg) {}
    }

    private fun build() {
        p = Palette(Prefs.isNight())
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(32), dp(32)) }
        fun name(pkg: String?) = pkg?.let { try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString() } catch (_: Exception) { it } }
        fun pick(w: String) = startActivity(Intent(this, AppsActivity::class.java).putExtra("pick", w))
        fun go(i: Intent) = try { startActivity(i) } catch (_: Exception) { Toast.makeText(this, "Bu teypte bu ayar ekranı yok", Toast.LENGTH_LONG).show() }
        fun app(t: String, sub: String, pkg: String?, k: String) = row(t, sub, name(pkg)?.let { value(it) } ?: action("Seç")) { pick(k) }

        when (tab) {
            0 -> {
                app("CarPlay uygulaması", Prefs.zlink ?: "ZLink'i yüklü uygulamalardan seç", Prefs.zlink, "zlink")
                toggle("CarPlay'i kendiliğinden bağla", "Kapalıysa CarPlay butonuna basınca bağlanır. Kablosuz CarPlay açılınca iPhone, teybin Bluetooth'undan ayrılır.", Prefs.autoConnect) { Prefs.autoConnect = it }
                toggle("Wi-Fi ağını erken aç", "Teyp uyanınca CarPlay'in ağı telefonu beklemeden açılır. Teyp başka bir Wi-Fi'ye bağlıysa o kopar.", Prefs.earlyWifi) { Prefs.earlyWifi = it }
                if (Prefs.earlyWifi && !Hotspot.allowed(this)) row("Sistem ayarlarını değiştirme izni", "Yalnızca Wi-Fi ağını erken açmak için gerekli", action("İzin ver")) {
                    go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
                toggle("Bağlanınca CarPlay'e geç", "Yalnızca ana ekran açıkken geçer", Prefs.autoSwitch) { Prefs.autoSwitch = it }
                toggle("ZLink'in bekleme ekranını ört", "CarPlay gelene kadar araç ve aşamalar görünür. Üstte gösterme izni ister.", Prefs.cover) { Prefs.cover = it }
                if (Prefs.cover && !Settings.canDrawOverlays(this)) row("Üstte gösterme izni", "Yeşil bekleme ekranını kapatmak için gerekli", action("İzin ver")) {
                    go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
                row("ZLink ekranını izle", "Tam CarPlay gelince geçer. Buton soluksa: Uygulama bilgisi, sağ üst menü, Kısıtlanmış ayarlara izin ver.",
                    if (WatchService.instance != null) value("Açık") else action("Aç")) { go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                val waits = listOf(4, 6, 8, 12, 16)
                choice("Bekleme süresi", "İzleme kapalıysa kullanılır, saniye", waits.map { "$it" }, waits.indexOf(Prefs.wait).coerceAtLeast(0)) { Prefs.wait = waits[it] }
                list.addView(label(25f, p.text, 600, "ZLink tanı kaydı"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(20); bottomMargin = dp(12); leftMargin = dp(8) })
                list.addView(TextView(this).apply { text = ZLink.report() + "\n\n" + ZLink.log.joinToString("\n"); textSize = 16f; setTextColor(p.dim)
                    typeface = android.graphics.Typeface.MONOSPACE; setTextIsSelectable(true); setPadding(dp(28), dp(22), dp(28), dp(22)); background = p.glass(context, 28) })
            }
            1 -> {
                fun ask(t: String, now: String, set: (String) -> Unit) {
                    val e = EditText(this).apply { setText(now); isSingleLine = true; textSize = 24f }
                    android.app.AlertDialog.Builder(this).setTitle(t).setView(e)
                        .setPositiveButton("Kaydet") { _, _ -> set(e.text.toString().trim()); build(); immersive() }
                        .setNegativeButton("Vazgeç", null).show()
                }
                row("İsmin", "Karşılama yazısında görünür", if (Prefs.name.isBlank()) action("Ekle") else value(Prefs.name)) { ask("İsmin", Prefs.name) { Prefs.name = it.take(20) } }
                row("Plaka", "Araç modelinin üstünde görünür", if (Prefs.plate.isBlank()) action("Ekle") else value(Prefs.plate)) {
                    ask("Plaka", Prefs.plate) { Prefs.plate = it.uppercase(java.util.Locale("tr", "TR")).take(12) } }
                choice("Gökyüzü", "Otomatikte gerçek güneşe göre değişir", listOf("Otomatik", "Gündüz", "Gece"), Prefs.theme) { Prefs.theme = it }
                choice("Renk", "", Palette.accents.map { it.first }, Prefs.accent) { Prefs.accent = it }
                choice("Grafik kalitesi", "Otomatik, teyp zorlanırsa düşürür", listOf("Otomatik", "Yüksek", "Orta", "Düşük"), Prefs.quality) { Prefs.quality = it; Prefs.autoQuality = 2 }
                app("Chrome butonu", "Ana ekranda uzun basarak da değiştirebilirsin", Prefs.app("chrome"), "chrome")
                app("YouTube butonu", "", Prefs.app("youtube"), "youtube")
                app("Harita butonu", "", Prefs.app("map"), "map")
                app("Telefon butonu", "", Prefs.app("phone"), "phone")
            }
            2 -> {
                toggle("GPS hızı", "Konum izni ve GPS anteni ister, internet istemez", Prefs.speed) { Prefs.speed = it }
                val limits = listOf(0, 50, 82, 90, 110, 120, 130)
                choice("Hız uyarısı", "Ana ekran açıkken", limits.map { if (it == 0) "Kapalı" else "$it" }, limits.indexOf(Prefs.limit).coerceAtLeast(0)) { Prefs.limit = limits[it] }
                toggle("Kemer hatırlatması", "Açılışta 10 saniye. Kemerin takılı olduğunu bilmez.", Prefs.belt) { Prefs.belt = it }
                toggle("Mola hatırlatması", "Teyp 2 saat açık kalınca", Prefs.rest) { Prefs.rest = it }
            }
            3 -> {
                val loc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == 0
                row("Konum izni", "Hız göstergesi ve gün batımı için", if (loc) value("Verildi") else action("İzin ver")) {
                    if (!loc) requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 1) }
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    val bt = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == 0
                    row("Yakındaki cihazlar izni", "\"iPhone bulundu\" aşamasını gösterebilmek için", if (bt) value("Verildi") else action("İzin ver")) {
                        if (!bt) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 2) }
                }
                val media = Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty().contains(packageName)
                row("Müzik bilgisi izni", "Çalan şarkıyı göstermek için bildirim erişimi ister", if (media) value("Verildi") else action("İzin ver")) { go(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                if (android.os.Build.VERSION.SDK_INT <= 32) {
                    val art = checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == 0
                    row("Kapak resmi izni", "CarPlay'de çalan şarkının kapağı için depolama okuma izni", if (art) value("Verildi") else action("İzin ver")) {
                        if (!art) requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 3) }
                }
                row("Varsayılan ana ekran", "Eski ana ekranına buradan geri dönebilirsin", value("Değiştir")) { go(Intent(Settings.ACTION_HOME_SETTINGS)) }
                row("Android ayarları", "", value("Aç")) { go(Intent(Settings.ACTION_SETTINGS)) }
                list.addView(label(16f, p.dim, 500, "Araç modeli: \"Hyundai Elite i20 2017\", zapkolenko07 (sketchfab.com), CC BY 4.0. Sadeleştirildi ve renklendirildi. Yazı tipi: Inter, OFL.").apply { maxLines = 3 },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14); leftMargin = dp(8) })
            }
            4 -> {
                row("Raporu kopyala", "Cihaz, ZLink ve uygulama bilgileri. Sorun bildirirken işe yarar.", action("Kopyala")) {
                    getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("rapor", ZLink.fullReport()))
                    Toast.makeText(this, "Rapor kopyalandı", Toast.LENGTH_SHORT).show()
                }
                fun head(t: String, sub: String) { list.addView(label(25f, p.text, 700, t), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(20); leftMargin = dp(8) })
                    list.addView(label(18f, p.dim, 500, sub).apply { maxLines = 3 }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(12); leftMargin = dp(8) }) }
                val g = Bloat.scan(this)
                for (k in Bloat.Kind.values()) { val l = g[k].orEmpty(); head("${k.title} (${l.size})", k.note)
                    if (k != Bloat.Kind.KEEP) l.forEach { a -> row(a.name, a.pkg, value(if (a.off) "Kapalı" else "${a.mb} MB")) {
                        go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))) } } }
            }
            else -> {
                val on = Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
                val port = Adb.port()
                row("İzin penceresini sabitle", "Titreyip kapanan adb izin penceresinin ekranda kalmasını dener. Teyp yeniden başlayınca silinir.", if (port.isNotEmpty() && port != "0") value("Hazır: $port") else action("Dene")) {
                    val ok = Adb.prepare(); build()
                    android.app.AlertDialog.Builder(this).setTitle(if (ok) "Oldu" else "Sistem izin vermedi")
                        .setMessage(if (ok) "Şimdi Mac'ten bağlanmayı dene. İzin penceresi ekranda kalmalı." else "Hiçbir şey değişmedi. Ayrıntılar Rapor sekmesindeki kayıtta.").setPositiveButton("Tamam", null).show()
                }
                // Android 11 öncesinde kablosuz hata ayıklama ekranı yok
                if (android.os.Build.VERSION.SDK_INT >= 30) row("Kablosuz hata ayıklama", "Teybin gizlediği Android ekranını açar. Aç, sonra \"Eşleme koduyla cihaz eşle\"ye bas.", action("Aç")) {
                    val i = Intent("android.service.quicksettings.action.QS_TILE_PREFERENCES").setPackage("com.android.settings")
                        .putExtra(Intent.EXTRA_COMPONENT_NAME, android.content.ComponentName("com.android.settings", "com.android.settings.development.qstile.DevelopmentTiles\$WirelessDebugging"))
                    try { startActivity(i); ZLink.note("Kablosuz hata ayıklama ekranı istendi") }
                    catch (e: Exception) { ZLink.note("Kablosuz hata ayıklama açılmadı: ${e.message}"); Toast.makeText(this, "Açılmadı. Önce geliştirici seçeneklerini aç.", Toast.LENGTH_LONG).show() }
                }
                row("Geliştirici seçenekleri", "USB hata ayıklamayı buradan açıp kapatırsın", action("Aç")) { go(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                row("USB hata ayıklama", "İş bitince geliştirici seçeneklerinden kapat", value(if (on) "Açık" else "Kapalı")) {}
                list.addView(label(18f, p.dim, 500, "Mac ve teyp aynı Wi-Fi ağında olmalı. Kablosuz CarPlay bağlanınca Wi-Fi ve adb kopabilir.").apply { maxLines = 3 }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); leftMargin = dp(8) })
            }
        }

        val y = window.decorView.findViewWithTag<ScrollView>("s$tab")?.scrollY ?: 0
        val sv = ScrollView(this).apply { tag = "s$tab"; isVerticalScrollBarEnabled = false; addView(list) }
        val rail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(32), 0, dp(12), 0) }
        tabs.forEachIndexed { i, (t, ic) -> rail.addView(LinearLayout(this).apply {
            val on = i == tab; val fg = if (on) p.onAccent else p.text
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(24), 0, dp(20), 0); background = if (on) p.accent(context, 26) else p.tile(context, 26, 0)
            addView(ImageView(context).apply { setImageResource(ic); setColorFilter(fg) }, LinearLayout.LayoutParams(dp(32), dp(32)))
            addView(label(24f, fg, if (on) 700 else 600, t), LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(18) })
            setOnClickListener { tab = i; build() }
        }, LinearLayout.LayoutParams(dp(230), dp(76)).apply { bottomMargin = dp(6) }) }
        setContentView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = p.page()
            addView(header(p, "Ayarlar"))
            addView(LinearLayout(context).apply { addView(rail); addView(sv, LinearLayout.LayoutParams(0, -1, 1f)) }, LinearLayout.LayoutParams(-1, 0, 1f)) })
        sv.post { sv.scrollTo(0, y) }
    }
}
