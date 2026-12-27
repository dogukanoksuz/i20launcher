package com.i20.launcher

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Yalnızca ZLink'in bekleme yazısını okur. Diğer uygulamalardan sadece "öne geçti" bilgisini kullanır. */
class WatchService : AccessibilityService() {
    companion object { var instance: WatchService? = null; private set
        private val WAIT = Regex("bekleyin|bağlanıyor|baglaniyor|connecting|please wait|正在连接|请稍", RegexOption.IGNORE_CASE) }
    override fun onServiceConnected() { instance = this; ZLink.note("ZLink izleme açık") }
    override fun onUnbind(i: android.content.Intent?): Boolean { instance = null; return super.onUnbind(i) }
    override fun onInterrupt() {}
    override fun onAccessibilityEvent(e: AccessibilityEvent) { e.packageName?.let { ZLink.windowOpened(it.toString()) } }

    /** Bekleme yazısı var mı? null: ZLink penceresi görünmüyor. */
    fun waiting(pkg: String): Boolean? {
        val root = windows.firstNotNullOfOrNull { w -> w.root?.takeIf { it.packageName == pkg } } ?: return null
        return find(root, 0)
    }
    private fun find(n: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (n == null || depth > 25 || !n.refresh()) return false // refresh: önbellekteki eski yazıya aldanma
        if (n.isVisibleToUser && (n.text?.contains(WAIT) == true || n.contentDescription?.contains(WAIT) == true)) return true
        return (0 until n.childCount).any { find(n.getChild(it), depth + 1) }
    }
}
