package com.nemesis.evenlight;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * The tint itself: one see-through window over everything, CarPlay and Android Auto too. The same kind the car's own
 * blue light filter uses (type 2049, the top layer, flags 0x318: no touches, no focus; anyone may, PhoneWindowManager of
 * 260903). Hidden at once when a camera comes, on the main thread; it only comes back after a moment.
 */
class Tint {
    private static final int TOP = 2049, FLAGS = 0x318, ACCELERATED = 0x01000000, BACK_MS = 1000;
    static volatile String error;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private View view;
    private volatile int color;
    private volatile boolean hidden = true;
    private volatile long backAt;

    Tint(Context c) { context = c.getApplicationContext(); }

    void color(int argb) { if (argb != color) { color = argb; main.post(draw); } }

    void hide(boolean h) {
        if (h == hidden) return;
        backAt = SystemClock.elapsedRealtime() + BACK_MS;
        hidden = h;
        main.removeCallbacks(draw);
        if (h) main.postAtFrontOfQueue(draw); else main.postDelayed(draw, BACK_MS);
    }

    /** what's on the screen now, for the app and the tests */
    int shown() { return hidden || SystemClock.elapsedRealtime() < backAt ? 0 : color; }

    private final Runnable draw = new Runnable() { @Override public void run() {
        int c = shown();
        try {
            if (c == 0) { if (view != null) view.setVisibility(View.GONE); return; }
            if (view == null) {
                View v = new View(context);
                v.setBackgroundColor(c);
                if (!add(v, TOP)) return;
                view = v;
            }
            view.setBackgroundColor(c);
            view.setVisibility(View.VISIBLE);
        } catch (Throwable t) { error = "tint: " + Screen.root(t); }
    } };

    private boolean add(View v, int type) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(1920, WindowManager.LayoutParams.MATCH_PARENT, type, FLAGS | ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.LEFT;
        p.setTitle("Evenlight");
        try { ((WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).addView(v, p); error = null; return true; }
        catch (RuntimeException e) { error = "tint: " + Screen.root(e); return false; }
    }

    /** on the main thread, as the service goes */
    void remove() {
        color = 0; hidden = true;
        main.removeCallbacks(draw);
        if (view != null) try { ((WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).removeView(view); } catch (RuntimeException e) { }
        view = null;
    }
}
