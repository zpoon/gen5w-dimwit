package com.nemesis.dimwit;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import com.nemesis.dimwit.core.Shade;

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
    int shown() { return hidden || SystemClock.elapsedRealtime() < backAt ? 0 : Shade.over(color, veil()); }

    // the veil: plain dark that comes and goes smoothly, to hide a jump of the car's own (Keeper.turn)
    private double from, to;
    private long at, ms;

    synchronized double veil() {
        double x = ms <= 0 ? 1 : Math.max(0, Math.min(1, (SystemClock.elapsedRealtime() - at) / (double) ms));
        return from + (to - from) * x * x * (3 - 2 * x);
    }

    /** the window up beforehand, as good as clear: putting it up takes longer than the car takes to change its light */
    private volatile boolean ready;
    void ready(boolean r) { if (r != ready) { ready = r; main.post(draw); } }

    /**
     * At once, with the screen's own next frame; returns when that frame is being drawn, so that what the caller does next is
     * always as long before it is seen. False: the window wasn't up yet, and will take a good while longer. Not on the main thread
     */
    boolean veilWithFrame(final double goal) {
        final boolean up = ready;
        final java.util.concurrent.CountDownLatch drawn = new java.util.concurrent.CountDownLatch(1);
        main.postAtFrontOfQueue(new Runnable() { @Override public void run() {
            Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() { @Override public void doFrame(long t) {
                synchronized (Tint.this) { from = to = goal; ms = 0; at = SystemClock.elapsedRealtime(); }
                main.removeCallbacks(move);
                draw.run();
                drawn.countDown();
            } });
        } });
        try { drawn.await(120, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException e) { }
        return up;
    }

    void veil(double goal, long time) {
        synchronized (this) { from = time <= 0 ? goal : veil(); to = goal; ms = time; at = SystemClock.elapsedRealtime(); }
        main.removeCallbacks(move);
        main.post(move);
    }

    private final Runnable move = new Runnable() { @Override public void run() {
        draw.run();
        if (SystemClock.elapsedRealtime() < at + ms) main.postDelayed(this, 40);
    } };

    private final Runnable draw = new Runnable() { @Override public void run() {
        int c = shown();
        if (c == 0 && ready && !hidden && SystemClock.elapsedRealtime() >= backAt) c = 0x01000000;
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
        p.setTitle("Dimwit");
        try { ((WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).addView(v, p); error = null; return true; }
        catch (RuntimeException e) { error = "tint: " + Screen.root(e); return false; }
    }

    /** on the main thread, as the service goes */
    void remove() {
        color = 0; hidden = true; ready = false;
        main.removeCallbacks(draw); main.removeCallbacks(move);
        if (view != null) try { ((WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).removeView(view); } catch (RuntimeException e) { }
        view = null;
    }
}
