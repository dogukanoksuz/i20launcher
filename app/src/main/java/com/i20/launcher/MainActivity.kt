package com.i20.launcher

import android.app.Activity
import android.content.Context
import android.os.Bundle

class MainActivity : Activity() {
    private lateinit var home: HomeView

    override fun attachBaseContext(b: Context) = super.attachBaseContext(designContext(b))

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
       home = HomeView(this, false);
        setContentView(home)
        immersive()
        ZLink.home = home
        ZLink.onReady = { home.fadeOut { if (ZLink.homeVisible) ZLink.open() } }
        MediaService.onChange = home::showMusic
        Apps.onChange = home::appsChanged
    }
    override fun startActivity(i: android.content.Intent, o: Bundle?) { ZLink.ownLaunch = android.os.SystemClock.elapsedRealtime(); super.startActivity(i, o) }
    override fun onStart() { super.onStart(); home.start() }
    override fun onStop() { super.onStop(); home.stop() }
    override fun onResume() {
        super.onResume()
        ZLink.homeVisible = true
        home.resume()
        if (ZLink.state == ZLink.State.IDLE || ZLink.state == ZLink.State.NOT_SET) ZLink.autoStart()
    }
    override fun onPause() { super.onPause(); home.closePanel(); ZLink.homeVisible = false }
    override fun onDestroy() { super.onDestroy(); if (ZLink.home === home) ZLink.home = null }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) immersive() }
    @Deprecated("Ana ekranda geri tuşu bir şey yapmaz") override fun onBackPressed() { home.closePanel() }
}
