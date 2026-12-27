package com.i20.launcher;
/** libs/tether.jar bundan üretilir: javac --release 8 ile derlenip yalnızca bu sınıf paketlenir. */
public class TetherCallback extends android.net.ConnectivityManager.OnStartTetheringCallback {
    private final Runnable failed;
    public TetherCallback(Runnable failed) { this.failed = failed; }
    @Override public void onTetheringFailed() { failed.run(); }
}
