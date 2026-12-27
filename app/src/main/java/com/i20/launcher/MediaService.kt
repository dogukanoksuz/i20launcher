package com.i20.launcher

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.*
import android.service.notification.NotificationListenerService

/** Çalan müzik. Bildirim erişimi verilmediyse hiç çalışmaz, ana ekranda bölüm gizli kalır. */
class MediaService : NotificationListenerService() {
    companion object {
        var controller: MediaController? = null; private set
        var onChange: (() -> Unit)? = null
        private val main = android.os.Handler(android.os.Looper.getMainLooper())

        private var self: MediaService? = null
        fun refresh() { self?.choose() }
        val carplay get() = ZLink.state == ZLink.State.CONNECTED
        private val am get() = App.instance.getSystemService(android.media.AudioManager::class.java)

        /** Oturum durum bildirmiyorsa sesin gerçekten çalıp çalmadığına bakılır. */
        fun playing(c: MediaController?): Boolean = if (carplay) ZLink.audio ?: am.isMusicActive else when (c?.playbackState?.state ?: PlaybackState.STATE_NONE) {
            PlaybackState.STATE_PLAYING -> true
                        else -> false
        }

        /**
         * Çal/duraklat: tepki gelene kadar yollar sırayla denenir (tekrarı zararsız). Sonraki/önceki: her basışta tek yol,
         * yoksa birkaç şarkı birden atlar; tepki görülmezse bir sonraki basışta diğer yol denenir. Çalışan yol hatırlanır.
         */
        fun send(key: Int) {
            val c = controller; val app = App.instance; val pkg = (if (carplay) Prefs.zlink else c?.packageName) ?: return
            val sent = android.os.SystemClock.elapsedRealtime()
            fun mark() = controller.let { "${it?.playbackState?.state}|${it?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)}|${if (key > 100) "${ZLink.audio} ${am.isMusicActive}" else ""}" }
            val before = mark()
            fun worked() = mark() != before || (key < 100 && ZLink.jpegAt > sent)
            fun events() = listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP).map { android.view.KeyEvent(it, key) }
            val ways = listOf<Pair<String, () -> Unit>>(
                "oturum" to { c?.transportControls?.run { when (key) { 126 -> play(); 127 -> pause(); 87 -> skipToNext(); else -> skipToPrevious() } } },
                "oturum tuşu" to { events().forEach { c?.dispatchMediaButtonEvent(it) } },
                "sistem tuşu" to { events().forEach { am.dispatchMediaKeyEvent(it) } },
                "alıcı" to {
                    val i = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                    app.packageManager.queryBroadcastReceivers(i, 0).filter { it.activityInfo.exported }.forEach { r -> events().forEach { e ->
                        app.sendBroadcast(android.content.Intent(i).setClassName(pkg, r.activityInfo.name).putExtra(android.content.Intent.EXTRA_KEY_EVENT, e)) } } },
            )
            main.removeCallbacksAndMessages(null)
            val first = Prefs.way(pkg, if (pkg == Prefs.zlink) 3 else 0)
            val order = if (key > 100) listOf(first) + ways.indices.filter { it != first } else listOf(first)
            fun go(n: Int) {
                if (n == order.size) {
                    ZLink.note("Müzik komutu $key ($pkg): tepki görülmedi, $before")
                    if (key < 100 && !Prefs.wayKnown(pkg)) Prefs.setWay(pkg, (first + 1) % ways.size)
                    return
                }
                val w = order[n]
                try { ways[w].second() } catch (e: Exception) { ZLink.note("Müzik ${ways[w].first}: ${e.message}") }
                main.postDelayed({ if (worked()) { ZLink.note("Müzik komutu $key ($pkg): ${ways[w].first} çalıştı"); Prefs.setWay(pkg, w, true); onChange?.invoke() } else go(n + 1) }, if (key > 100) 900 else 2000)
            }
            go(0)
        }
    }
    private val msm by lazy { getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }
    private var all: List<MediaController> = emptyList()
    private val cb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(s: PlaybackState?) = choose()
        override fun onMetadataChanged(m: MediaMetadata?) = choose()
    }

    override fun onListenerConnected() {
        self = this
        val me = ComponentName(this, MediaService::class.java)
        msm.addOnActiveSessionsChangedListener(sessions, me)
        pick(msm.getActiveSessions(me))
    }
    override fun onListenerDisconnected() { self = null; msm.removeOnActiveSessionsChangedListener(sessions); pick(null) }

    private fun pick(l: List<MediaController>?) {
        all.forEach { it.unregisterCallback(cb) }
        all = l.orEmpty()
        all.forEach { it.registerCallback(cb) }
        if (all.isNotEmpty()) ZLink.note("Müzik oturumu: " + all.joinToString { it.packageName })
        if (all.any { it.packageName == Prefs.zlink }) ZLink.alive("müzik oturumu açık")
        choose()
    }
    private fun choose() {
        // CarPlay bağlıyken müzik oradan gelir; teybin Bluetooth oturumu açık kalsa da komut ona gitmemeli
        controller = if (carplay) all.firstOrNull { it.packageName == Prefs.zlink } else all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: all.firstOrNull { it.metadata != null }
        val now = controller?.let { "${it.packageName} ${it.metadata?.keySet()?.joinToString()} [${it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)}] durum=${it.playbackState?.state}" }
        if (now != null && now != last) { last = now; ZLink.note("Şarkı bilgisi: $now") }
        onChange?.invoke()
    }
    private var last: String? = null
}
