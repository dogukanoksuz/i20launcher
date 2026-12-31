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
        private var sample: MediaSession? = null
        /** Emülatör denemesi: çalan bir şarkıyı taklit eder. */
        fun demo(c: android.content.Context) {
            val s = MediaSession(c, "demo"); sample = s; s.setMetadata(android.media.MediaMetadata.Builder().putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Örnek Şarkı Adı").putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "Örnek Sanatçı").putLong(android.media.MediaMetadata.METADATA_KEY_DURATION, 214_000).build())
            s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO).setState(PlaybackState.STATE_PLAYING, 84_000, 1f).build()); s.isActive = true
            s.setCallback(object : android.media.session.MediaSession.Callback() { override fun onSeekTo(ms: Long) { s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_SEEK_TO).setState(PlaybackState.STATE_PLAYING, ms, 1f).build()) } })
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ controller = s.controller; ZLink.home?.showMusic() }, 300)
        }
        var onChange: (() -> Unit)? = null
        private val main = android.os.Handler(android.os.Looper.getMainLooper())

        private var self: MediaService? = null
        fun refresh() { self?.choose() }
        val carplay get() = ZLink.state == ZLink.State.CONNECTED
        private val am get() = App.instance.getSystemService(android.media.AudioManager::class.java)

        /** Oturum durum bildirmiyorsa sesin gerçekten çalıp çalmadığına bakılır. */
        fun playing(c: MediaController?): Boolean = if (carplay) PhoneSong.playing.takeIf { PhoneSong.known } ?: ZLink.audio ?: am.isMusicActive else when (c?.playbackState?.state ?: PlaybackState.STATE_NONE) {
            PlaybackState.STATE_PLAYING -> true
                        else -> false
        }

        /** CarPlay bağlandıktan sonra teybin başka bir oturumundan (Bluetooth) gelen şarkı bilgisi. */
        private var fresh: MediaMetadata? = null; private var freshAt = 0L
        /** Çalan şarkının adı ve sanatçısı; bilinmiyorsa ad boştur. */
        val song: Pair<String, String> get() = if (carplay && PhoneSong.known) PhoneSong.title to PhoneSong.artist else info.let { (it?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "") to (it?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "") }
        /** Gösterilecek şarkı bilgisi. ZLink kendi oturumuna ad yazmıyor; Bluetooth'tan yeni bilgi geliyorsa o kullanılır. */
        val info: MediaMetadata? get() { val m = controller?.metadata; return if (carplay && m?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank() && freshAt > ZLink.connectedAt) fresh ?: m else m }

        fun canSeek(c: MediaController?) = (c?.playbackState?.actions ?: 0) and PlaybackState.ACTION_SEEK_TO != 0L
        fun seek(ms: Long) { controller?.transportControls?.seekTo(ms) }
        /**
         * Önceki/sonraki düğmesi basılı tutulurken sarar. Oturum konum değiştirmeyi destekliyorsa 10'ar saniye atlar;
         * desteklemiyorsa (CarPlay) tuş basılı tutulmuş gibi gönderilir, sarmayı iPhone yapar.
         */
        private var held = 0
        private val jump = object : Runnable { override fun run() {
            val c = controller ?: return; val s = c.playbackState ?: return; val d = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 } ?: Long.MAX_VALUE
            seek((position(s, playing(c)) + if (held == 87) 10_000 else -10_000).coerceIn(0, d)); main.postDelayed(this, 500) } }
        fun position(s: PlaybackState, run: Boolean) = s.position + if (run) ((android.os.SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else 0
        fun hold(key: Int) { held = key; if (canSeek(controller)) jump.run() else press(key, true) }
        fun release() { if (held == 0) return; if (canSeek(controller)) main.removeCallbacks(jump) else press(held, false); held = 0 }
        private fun press(key: Int, down: Boolean) {
            val pkg = (if (carplay) Prefs.zlink else controller?.packageName) ?: return; val e = android.view.KeyEvent(if (down) 0 else 1, key); val app = App.instance
            try { when (Prefs.way(pkg, if (pkg == Prefs.zlink) 3 else 0)) {
                0, 1 -> controller?.dispatchMediaButtonEvent(e)
                2 -> am.dispatchMediaKeyEvent(e)
                else -> { val i = android.content.Intent(android.content.Intent.ACTION_MEDIA_BUTTON).setPackage(pkg)
                    app.packageManager.queryBroadcastReceivers(i, 0).filter { it.activityInfo.exported }.forEach { app.sendBroadcast(android.content.Intent(i).setClassName(pkg, it.activityInfo.name).putExtra(android.content.Intent.EXTRA_KEY_EVENT, e)) } }
            }; ZLink.note("Sarma tuşu $key ${if (down) "basıldı" else "bırakıldı"}") } catch (x: Exception) { ZLink.note("Sarma: ${x.message}") }
        }

        /**
         * Çal/duraklat: tepki gelene kadar yollar sırayla denenir (tekrarı zararsız). Sonraki/önceki: her basışta tek yol,
         * yoksa birkaç şarkı birden atlar; tepki görülmezse bir sonraki basışta diğer yol denenir. Çalışan yol hatırlanır.
         */
        fun send(key: Int) {
            val c = controller; val app = App.instance; val pkg = (if (carplay) Prefs.zlink else c?.packageName) ?: return
            val sent = android.os.SystemClock.elapsedRealtime()
            fun mark() = controller.let { "${it?.playbackState?.state}|${it?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)}${PhoneSong.title}|${if (key > 100) "${ZLink.audio} ${am.isMusicActive}" else ""}" }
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
    private inner class Watch(val c: MediaController) : MediaController.Callback() {
        private var name = c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        override fun onPlaybackStateChanged(s: PlaybackState?) = choose()
        override fun onMetadataChanged(m: MediaMetadata?) {
            val t = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
            if (c.packageName != Prefs.zlink && !t.isNullOrBlank() && t != name) { name = t; fresh = m; freshAt = android.os.SystemClock.elapsedRealtime(); if (carplay) ZLink.note("CarPlay açıkken şarkı adı ${c.packageName} üzerinden geldi") }
            choose()
        }
    }
    private var watches: List<Watch> = emptyList()
    /** ZLink bildiriminde şarkı bilgisi var mı? Yalnızca kayda geçer. */
    override fun onNotificationPosted(n: android.service.notification.StatusBarNotification?) {
        if (n == null || n.packageName != Prefs.zlink) return
        val e = n.notification.extras; val s = "ZLink bildirimi: " + e.keySet().filter { it.contains("ext") || it.contains("itle") }.joinToString { "$it=${e.getCharSequence(it)}" }
        if (s != noted) { noted = s; ZLink.note(s) }
    }
    private var noted = ""

    override fun onListenerConnected() {
        self = this
        val me = ComponentName(this, MediaService::class.java)
        msm.addOnActiveSessionsChangedListener(sessions, me)
        pick(msm.getActiveSessions(me))
    }
    override fun onListenerDisconnected() { self = null; msm.removeOnActiveSessionsChangedListener(sessions); pick(null) }

    private fun pick(l: List<MediaController>?) {
        watches.forEach { it.c.unregisterCallback(it) }
        all = l.orEmpty()
        watches = all.map { Watch(it).also { w -> it.registerCallback(w) } }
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
