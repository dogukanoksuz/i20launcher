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
            val pm = app.packageManager; val col = Collator.getInstance(Locale("tr", "TR")); val px = designContext(app).dp(76)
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

    fun grid(c: Context, p: Palette) = GridView(c).apply {
        numColumns = 7; verticalSpacing = c.dp(10); horizontalSpacing = c.dp(6)
        selector = p.tile(c, 28, 0); isVerticalScrollBarEnabled = false; setPadding(c.dp(32), 0, c.dp(32), c.dp(32)); clipToPadding = false
    }

    class Grid(private val c: Context, val l: List<Item>, private val p: Palette, private val showPkg: Boolean) : BaseAdapter() {
        override fun getCount() = l.size
        override fun getItem(i: Int) = l[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, old: View?, parent: ViewGroup): View {
            val v = old as? LinearLayout ?: LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(c.dp(8), c.dp(18), c.dp(8), c.dp(18))
                addView(ImageView(c), LinearLayout.LayoutParams(c.dp(76), c.dp(76)))
                addView(c.label(19f, p.text, 600).apply { gravity = Gravity.CENTER; setPadding(0, c.dp(12), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
                if (showPkg) addView(c.label(14f, p.dim, 500).apply { gravity = Gravity.CENTER; maxLines = 2 }, LinearLayout.LayoutParams(-1, -2))
            }
            (v.getChildAt(0) as ImageView).setImageBitmap(l[i].icon)
            (v.getChildAt(1) as TextView).text = l[i].label
            if (showPkg) (v.getChildAt(2) as TextView).text = l[i].pkg
            return v
        }
    }
}

/** Ana ekranın üstünde açılan uygulama listesi. Önceden hazırlanıp görünmez bekler, bu yüzden hemen açılır. */
@SuppressLint("ViewConstructor")
class AppsPanel(c: Context, private val p: Palette, private val moved: (Boolean) -> Unit) : LinearLayout(c) {
    private val grid = Apps.grid(c, p)
    private val glide = Glide(this)
    init {
        orientation = VERTICAL; background = p.page(); visibility = INVISIBLE; isClickable = true
        addView(LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(c.dp(48), c.dp(32), c.dp(32), c.dp(22))
            addView(c.label(44f, p.text, 600, "Uygulamalar"), LayoutParams(0, -2, 1f))
            fun b(res: Int, d: String, f: () -> Unit) = addView(ImageView(c).apply { setImageResource(res); setColorFilter(p.text); contentDescription = d
                val q = c.dp(20); setPadding(q, q, q, q); background = p.glass(c, 34); tap(f) }, LayoutParams(c.dp(68), c.dp(68)).apply { leftMargin = c.dp(16) })
            b(R.drawable.ic_settings, "Launcher ayarları") { c.startActivity(Intent(c, SettingsActivity::class.java)) }
            b(R.drawable.ic_close, "Kapat") { close() }
        })
        addView(grid, LayoutParams(-1, 0, 1f))
        grid.setOnItemClickListener { _, _, i, _ -> (grid.adapter as Apps.Grid).l.getOrNull(i)?.let { Apps.open(c, it) } }
        fill()
    }
    fun fill() { if ((grid.adapter as? Apps.Grid)?.l !== Apps.items) grid.adapter = Apps.Grid(context, Apps.items, p, false) }

    /** Boştayken bir kez, gözle görülmeyecek saydamlıkta çizilir: yazılar ve ikonlar ekran kartına yüklenir, ilk açılış takılmaz. */
    private fun warm() {
        if (shown || !isAttachedToWindow || grid.childCount == 0) return
        alpha = .005f; super.setVisibility(VISIBLE); warming = true
        postDelayed({ if (warming) { warming = false; super.setVisibility(INVISIBLE) } }, 60)
    }
    private var warming = false
    override fun onAttachedToWindow() { super.onAttachedToWindow(); postDelayed(::warm, 3500) }

    /** Panel tam açıkken altındaki ana ekran boşuna çizilmez. Görünürlüğe dokunmaz: o sırada durum değişebilir. */
    private val hidden = ArrayList<Pair<View, Float>>()
    private fun behind(show: Boolean) {
        if (show) { hidden.forEach { (v, a) -> v.alpha = a }; hidden.clear(); return }
        val g = parent as? ViewGroup ?: return
        for (i in 0 until g.indexOfChild(this)) g.getChildAt(i).let { hidden += it to it.alpha; it.alpha = 0f }
    }

    val shown get() = visibility == VISIBLE && !warming
    fun open() {
        if (shown) return
        warming = false; moved(true); visibility = VISIBLE; setLayerType(LAYER_TYPE_HARDWARE, null)
        val d = context.dp(70)
        glide.run(200, { setLayerType(LAYER_TYPE_NONE, null); behind(false) }) { alpha = it; translationY = d * (1 - it) }
    }
    fun close(now: Boolean = false) {
        if (!shown) return
        moved(false); behind(true)
        fun end() { visibility = INVISIBLE; setLayerType(LAYER_TYPE_NONE, null); grid.setSelection(0) }
        if (now) { glide.run(1) {}; return end() }
        setLayerType(LAYER_TYPE_HARDWARE, null); val d = context.dp(70)
        glide.run(150, ::end) { alpha = 1 - it; translationY = d * it }
    }
}
