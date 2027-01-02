package com.i20.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle

class MainActivity : Activity() {
    private lateinit var home: HomeView

    override fun attachBaseContext(b: Context) = super.attachBaseContext(designContext(b))

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        home = HomeView(this, false)
        setContentView(home)
        immersive()
        ZLink.home = home
        ZLink.onReady = { home.fadeOut { if (ZLink.homeVisible) ZLink.open() } }
        MediaService.onChange = home::showMusic
        Apps.onChange = home::appsChanged
        asked = intent?.getStringExtra("open")
    }
    /** Örtüden istenen panel; ekran öne gelince açılır. */
    private var asked: String? = null
    /** Ana ekran tuşu: açık panelleri kapatır. */
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); asked = i.getStringExtra("open"); if (asked == null) home.closePanel() }
    override fun startActivity(i: Intent, o: Bundle?) { ZLink.ownLaunch = android.os.SystemClock.elapsedRealtime(); super.startActivity(i, o) }
    override fun onStart() { super.onStart(); home.start() }
    override fun onStop() { super.onStop(); home.stop() }
    override fun onResume() {
        super.onResume()
        val keep = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (Prefs.stayOn) window.addFlags(keep) else window.clearFlags(keep)
        ZLink.settle()
        ZLink.homeVisible = true
        home.resume(); asked?.let { asked = null; home.open(it) }
        if (ZLink.state == ZLink.State.IDLE || ZLink.state == ZLink.State.NOT_SET) ZLink.autoStart()
    }
    override fun onPause() { super.onPause(); home.leaving(); ZLink.homeVisible = false }
    override fun onDestroy() { super.onDestroy(); if (ZLink.home === home) ZLink.home = null }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) immersive() }
    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { if (r == 3) Spare.add(); ZLink.loadCover(); home.permissionsChanged() }
    @Deprecated("Ana ekranda geri tuşu yalnızca açık paneli kapatır") override fun onBackPressed() { home.back() }
}
