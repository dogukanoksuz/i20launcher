package com.i20.launcher

import android.annotation.SuppressLint
import android.content.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executors

/** Uygulama listesi bellekte hazır tutulur; ikonlar gösterileceği boyutta bir kez çizilir. */
object Apps {
    class Item(val label: String, val pkg: String, val cls: String, val icon: Bitmap)
    @Volatile var items = emptyList<Item>(); private set
    var onChange: (() -> Unit)? = null
    private val io = Executors.newSingleThreadExecutor()
    private var watching = false

    fun load() {
        val app = App.instance
        if (!watching) {
            watching = true
            app.registerReceiver(object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = load() },
                IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_CHANGED); addDataScheme("package") })
        }
        io.execute {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            val pm = app.packageManager; val col = Collator.getInstance(Locale("tr", "TR")); val px = designContext(app).dp(68)
            val l = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != app.packageName }.map {
                val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                try { it.loadIcon(pm).apply { setBounds(0, 0, px, px); draw(Canvas(b)) } } catch (_: Exception) {}
                b.prepareToDraw()
                Item(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name, b)
            }.sortedWith { a, b -> col.compare(a.label, b.label) }
            items = l; Handler(Looper.getMainLooper()).post { onChange?.invoke() }
        }
    }

    fun open(c: Context, a: Item): Boolean = try {
        c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg, a.cls)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); true
    } catch (e: Exception) { Toast.makeText(c, "${a.label} açılamadı", Toast.LENGTH_SHORT).show(); false }

    class Grid(private val c: Context, val l: List<Item>, private val p: Palette, private val showPkg: Boolean) : BaseAdapter() {
        override fun getCount() = l.size
        override fun getItem(i: Int) = l[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val v = old as? LinearLayout ?: LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(c.dp(6), c.dp(14), c.dp(6), c.dp(14))
                addView(ImageView(c), LinearLayout.LayoutParams(c.dp(68), c.dp(68)))
                addView(c.label(18f, p.text, 600).apply { gravity = Gravity.CENTER; setPadding(0, c.dp(10), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
                if (showPkg) addView(c.label(13f, p.dim, 500).apply { gravity = Gravity.CENTER; setPadding(0, c.dp(4), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
            }
            (v.getChildAt(0) as ImageView).setImageBitmap(l[i].icon)
            (v.getChildAt(1) as TextView).text = l[i].label
            if (showPkg) (v.getChildAt(2) as TextView).text = l[i].pkg
            return v
        }
    }
}

/** Uygulama alanında açılan panel: üstte simge, başlık ve kapatma düğmesi. Sürüş paneli ve alt sıra yerinde kalır. */
@SuppressLint("ViewConstructor")
abstract class Pane(c: Context, protected val p: Palette, res: Int, color: Int, name: String) : LinearLayout(c) {
    private val glide = Glide(this)
    protected val head = c.label(22f, p.text, 700, name)
    protected val bar = LinearLayout(c)
    init {
        orientation = VERTICAL; background = p.box(c, 20, p.pane, true); visibility = INVISIBLE; isClickable = true; clipToOutline = true
        bar.apply { gravity = Gravity.CENTER_VERTICAL; setPadding(c.dp(24), 0, c.dp(12), 0)
            addView(ImageView(c).apply { setImageResource(res); setColorFilter(-1); val q = c.dp(8); setPadding(q, q, q, q); background = p.badge(c, color) }, LayoutParams(c.dp(40), c.dp(40)))
            addView(head, LayoutParams(0, -2, 1f).apply { leftMargin = c.dp(18) }); key(R.drawable.ic_close, "Kapat") { close() } }
        addView(bar, LayoutParams(-1, c.dp(70))); addView(View(c).apply { setBackgroundColor(p.text); alpha = .12f }, LayoutParams(-1, c.dp(1)))
    }
    protected fun key(res: Int, d: String, at: Int = -1, f: () -> Unit) = bar.addView(ImageView(context).apply { setImageResource(res); setColorFilter(p.text); contentDescription = d; val q = context.dp(13); setPadding(q, q, q, q); background = p.tile(context, 14, 0); tap(f) }, at, LayoutParams(context.dp(50), context.dp(50)))
    /** Panel açılınca true, kapanmaya başlayınca false. */
    protected abstract fun moved(open: Boolean)
    protected var warming = false
    val shown get() = visibility == VISIBLE && !warming
    protected fun appear(now: Boolean) {
        warming = false; if (shown) return
        visibility = VISIBLE; if (now) { glide.run(1) {}; alpha = 1f; translationY = 0f; moved(true); return }
        setLayerType(LAYER_TYPE_HARDWARE, null); val d = context.dp(50); glide.run(200, { setLayerType(LAYER_TYPE_NONE, null); moved(true) }) { alpha = it; translationY = d * (1 - it) }
    }
    open fun close(now: Boolean = false) {
        if (!shown) return
        moved(false); fun end() { visibility = INVISIBLE; setLayerType(LAYER_TYPE_NONE, null) }
        if (now) { glide.run(1) {}; return end() }
        setLayerType(LAYER_TYPE_HARDWARE, null); val d = context.dp(50); glide.run(150, ::end) { alpha = 1 - it; translationY = d * it }
    }
}

/** Uygulama çekmecesi. [open]'a düğme adı verilirse o düğmenin açacağı uygulamayı seçtirir. Önceden hazır bekler, hemen açılır. */
@SuppressLint("ViewConstructor")
class AppsPanel(c: Context, p: Palette, private val go: (String) -> Unit, private val cover: (Boolean) -> Unit) : Pane(c, p, R.drawable.ic_f_apps, 0xFF5D6470.toInt(), "Uygulamalar") {
    private val grid = GridView(c).apply { numColumns = 6; verticalSpacing = c.dp(4); selector = p.tile(c, 16, 0); isVerticalScrollBarEnabled = false; setPadding(c.dp(16), c.dp(10), c.dp(16), c.dp(16)); clipToPadding = false }
    var pick: String? = null; private set
    val picking get() = shown && pick != null
    init {
        addView(grid, LayoutParams(-1, 0, 1f)); key(R.drawable.ic_settings, "Ayarlar", 2) { go("settings") }
        grid.setOnItemClickListener { _, _, i, _ -> (grid.adapter as Apps.Grid).l.getOrNull(i)?.let(::choose) }; fill()
    }
    override fun moved(open: Boolean) = cover(open)
    fun open(what: String?, now: Boolean = false) {
        pick = what; head.text = when (what) { null -> "Uygulamalar"; "zlink" -> "ZLink uygulamasını seç"; else -> mapOf("chrome" to "Chrome", "youtube" to "YouTube", "map" to "Harita", "phone" to "Telefon")[what] + " düğmesi neyi açsın?" }
        fill(); grid.setSelection(0); appear(now)
    }
    fun fill() {
        // ZLink seçerken adında ZLink geçenler önde
        val l = if (pick == "zlink") Apps.items.sortedBy { if ("zlink" in (it.label + it.pkg).lowercase(Locale.ROOT)) 0 else 1 } else Apps.items
        val was = grid.adapter as? Apps.Grid; if (was == null || was.l != l || shownPkg != (pick != null)) { shownPkg = pick != null; grid.adapter = Apps.Grid(context, l, p, shownPkg) }
    }
    private var shownPkg = false
    private fun choose(a: Apps.Item) {
        when (val w = pick) { null -> { Apps.open(context, a); return }
            "zlink" -> { Prefs.zlink = a.pkg; ZLink.note("ZLink seçildi: ${a.pkg}"); ZLink.retry() }
            else -> Prefs.setApp(w, a.pkg) }
        close()
    }
    /** Boştayken bir kez, gözle görülmeyecek saydamlıkta çizilir: yazılar ve simgeler ekran kartına yüklenir, ilk açılış takılmaz. */
    private fun warm() { if (shown || !isAttachedToWindow || grid.childCount == 0) return
        warming = true; alpha = .005f; visibility = VISIBLE; postDelayed({ if (warming) { warming = false; visibility = INVISIBLE } }, 60) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); postDelayed(::warm, 3500) }
}
