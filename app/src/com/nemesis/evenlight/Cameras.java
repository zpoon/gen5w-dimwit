package com.nemesis.evenlight;

import android.content.ComponentName;
import android.content.Context;
import android.view.ExtendedWindowManager;

import com.hkmc.pgs.AvmStatus;
import com.hkmc.pgs.PgsStatusListener;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Whether a camera is on the screen: nothing of ours may be over it then. From the car's parking camera service (rear
 * view, surround view, the rear view while driving) and the windows that come and go, as the car's own blue light filter
 * does; reverse gear is also asked for, as a second opinion. What can't be told counts as a camera (known()).
 */
final class Cameras {
    private final Context context;
    private final Runnable changed;
    private Object pgs;
    private boolean told;              // the camera service tells us
    private volatile boolean rear, around, view, driving, extended, reverse;
    private final Set<String> cameraWindows = new HashSet<String>(), phoneWindows = new HashSet<String>();
    private Object keep1, keep2;       // the listeners: the services hold them weakly on some units

    Cameras(Context c, Runnable changed) { context = c.getApplicationContext(); this.changed = changed; }

    /** again until it works: at the start of Android the services may not be up */
    boolean known() {
        if (told) return true;
        try {
            Class<?> k = Class.forName("com.hkmc.pgs.PgsManager");
            Object o = k.getConstructor(Context.class).newInstance(context);
            Listener l = new Listener();
            k.getMethod("registerPgsStatusListener", PgsStatusListener.class).invoke(o, l);
            k.getMethod("requestReverseStatus").invoke(o);
            pgs = o; keep1 = l; told = true;
        } catch (Throwable t) { Screen.error = "camera: " + Screen.root(t); return false; }
        try {   // the phone's window, and camera apps the service doesn't tell of. Without it the tint only can't be kept off CarPlay
            Object w = Class.forName("android.view.ExtendedWindowManager").getConstructor(Context.class).newInstance(context);
            Windows l = new Windows();
            w.getClass().getMethod("registerWindowVisibilityListener", ExtendedWindowManager.WindowVisibilityListener.class).invoke(w, l);
            keep2 = new Object[] { w, l };
        } catch (Throwable t) { Screen.error = "windows: " + Screen.root(t); }
        return true;
    }

    /** asks for reverse gear; a failure counts as a camera */
    void look() {
        boolean was = showing();
        try { reverse = (Boolean) pgs.getClass().getMethod("requestReverseStatus").invoke(pgs); }
        catch (Throwable t) { reverse = true; Screen.error = "reverse: " + Screen.root(t); }
        if (was != showing()) changed.run();
    }

    boolean showing() {
        synchronized (cameraWindows) { return rear || around || view || driving || extended || reverse || !cameraWindows.isEmpty(); }
    }

    /** CarPlay, Android Auto or another phone screen is up */
    boolean phone() { synchronized (cameraWindows) { return !phoneWindows.isEmpty(); } }

    private final class Listener extends PgsStatusListener {
        @Override public void onRearViewStatusChanged(boolean on) { rear = on; changed.run(); }
        // surround view: 0 none, 1 off, 30 ready, 31 not valid; anything else is a picture
        @Override public void onAvmStatus(AvmStatus s) { int m = s == null ? 0 : s.getmViewMode(); around = m > 1 && m != 30 && m != 31; changed.run(); }
        // the rear camera's page: 0 off, 15 not valid
        @Override public void onRVMViewStatusChanged(int v) { view = v != 0 && v != 15; changed.run(); }
        @Override public void onDRVMStatusChanged(boolean on) { driving = on; changed.run(); }
        @Override public void onExtendCameraOnOffStatusChanged(boolean on) { extended = on; changed.run(); }
    }

    private final class Windows extends ExtendedWindowManager.WindowVisibilityListener {
        @Override public void notifyWindowVisibility(ComponentName c, boolean visible) {
            if (c == null) return;
            String n = c.getClassName(), s = (c.getPackageName() + "/" + n).toLowerCase(Locale.US);
            Set<String> in = n.equals("com.daudio.app.dipo.ui.DipoActivity") || n.equals("com.google.android.projection.sink.ui.MainActivity")
                || n.equals("com.baidu.carlifevehicle.CarlifeActivity") || n.equals("com.daudio.app.mirrorlink.ui.MirrorLinkActivity") ? phoneWindows
                : s.contains("camera") || s.contains("dvrs") || s.contains("avm") || s.contains("svm") || s.contains(".pgs") ? cameraWindows : null;
            if (in == null) return;
            synchronized (cameraWindows) { if (visible) in.add(n); else in.remove(n); }
            changed.run();
        }
    }
}
