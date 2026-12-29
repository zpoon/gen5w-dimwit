package com.hkmc.pgs;
public class PgsManager {
    public static PgsStatusListener listener;
    public static boolean reverse, down;   // down: the service isn't there
    public PgsManager(android.content.Context c) { if (down) throw new RuntimeException("no service"); }
    public void registerPgsStatusListener(PgsStatusListener l) { listener = l; l.onRearViewStatusChanged(false); }
    public boolean requestReverseStatus() { if (down) throw new RuntimeException("no service"); return reverse; }
}
