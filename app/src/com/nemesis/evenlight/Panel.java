package com.nemesis.evenlight;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;

import com.nemesis.evenlight.core.Curve;
import com.nemesis.evenlight.core.Light;
import com.nemesis.evenlight.core.Steady;

import java.util.ArrayList;
import java.util.List;

/**
 * The one screen: the curve on the left, dragged with a finger, and what the screen is doing on the right. Drawn at
 * 1920 x 720 and scaled to the view's height; extra width (the car's top bar takes height) goes to the graph.
 * Text is 24 px or more and 7:1 or better, targets 72 px or more. Curves are only changed in Park.
 */
final class Panel extends View {
    private static final int BG = 0xFF0E1014, INK = 0xFFF4F1EA, SOFT = 0xFFBDBBB4, LINE = 0xFF2C3038, KEY = 0xFF20242C, SUN = 0xFFFFC861, ON_SUN = 0xFF1B1405;
    private static final float L = 120, T = 128, B = 584;   // the graph
    private static final int[] DIMS = { 10, 20, 30, 45, 60, 90, 120, 180, 300 }, BRIGHTS = { 1, 2, 3, 5, 8, 12, 15 };
    private static final String[] FADES = { "Slow", "Normal", "Fast" };

    private interface Tap { void go(); }
    private static final class Hit { float l, t, r, b; Tap tap; }
    private final List<Hit> hits = new ArrayList<Hit>();
    List<float[]> targets() { List<float[]> x = new ArrayList<float[]>(); for (Hit h : hits) x.add(new float[] { h.l, h.t, h.r, h.b }); return x; }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path line = new Path(), fill = new Path();
    private final SharedPreferences prefs;
    private Shader sky; private float skyTo;
    private float k = 1, R = 1300, wide = 1920;

    int which, picked = -1;
    private Curve curve;
    private boolean dragging, moved;
    private float downX, downY;
    private Hit pressed;
    private String note; private long noteTo;
    Keeper.State s = new Keeper.State();

    Panel(Context c) {
        super(c);
        prefs = Keeper.prefs(c);
        which = Math.max(0, Math.min(2, prefs.getInt("which", 0)));
        curve = Keeper.curve(c, which);
    }

    // ---- drawing helpers ------------------------------------------------------------------------------

    private float text(Canvas c, String t, float x, float y, float size, int color, Paint.Align a, boolean strong) {
        p.setShader(null); p.setStyle(Paint.Style.FILL);
        p.setTextSize(size); p.setColor(color); p.setTextAlign(a);
        p.setTypeface(strong ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.create("sans-serif", Typeface.NORMAL));
        float w = p.measureText(t);
        c.drawText(t, x, y, p);
        return w;
    }

    private void round(Canvas c, float l, float t, float r, float b, float rad, int color) {
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color);
        box.set(l, t, r, b);
        c.drawRoundRect(box, rad, rad, p);
    }

    private void hit(float l, float t, float r, float b, Tap go) {
        Hit h = new Hit(); h.l = l; h.t = t; h.r = r; h.b = b; h.tap = go;
        hits.add(h);
    }

    private boolean down(float l, float t) { return pressed != null && pressed.l == l && pressed.t == t; }

    private void button(Canvas c, String t, float l, float top, float r, float b, boolean chosen, Tap go) {
        round(c, l, top, r, b, 14, chosen ? SUN : down(l, top) ? 0xFF343A46 : KEY);
        text(c, t, (l + r) / 2, (top + b) / 2 + 10, 28, chosen ? ON_SUN : go == null ? SOFT : INK, Paint.Align.CENTER, true);
        if (go != null) hit(l, top, r, b, go);
    }

    private float x(double light) { return (float) (L + s.scale.at(light) * (R - L)); }
    private float y(double level) { return (float) (B - level / 100 * (B - T)); }
    private double lightAt(float x) { return s.scale.from((x - L) / (R - L)); }

    /** Park, or a car that doesn't say */
    private boolean parked() { return s.park == null || s.park; }

    @Override protected void onDraw(Canvas c) {
        s = Keeper.state;
        int h = getHeight(), w = getWidth();
        if (h == 0) return;
        k = h / 720f; wide = Math.max(1600, w / k); R = wide - 620;
        c.drawColor(BG);
        c.save();
        c.scale(w / wide, k);
        hits.clear();
        if (!parked()) { picked = -1; if (dragging) { dragging = false; save(); } }
        top(c);
        graph(c);
        side(c);
        c.restore();
    }

    private void top(Canvas c) {
        float x = L;
        for (int i = 0; i < 3; i++) {
            final int n = i;
            button(c, Curve.NAMES[i], x, 24, x + 210, 96, i == which, i == which ? null : new Tap() { public void go() {
                which = n; picked = -1; curve = Keeper.curve(getContext(), n);
                prefs.edit().putInt("which", n).commit(); Keeper.changed();
            } });
            x += 222;
        }
        if (!parked()) { text(c, "Curves can be changed in Park", R, 70, 26, SOFT, Paint.Align.RIGHT, false); return; }
        if (picked >= 0 && curve.points.size() > Curve.FEWEST) button(c, "Remove point", R - 250, 24, R, 96, false, new Tap() { public void go() {
            if (curve.remove(picked)) { picked = -1; save(); }
        } });
        else if (!curve.toString().equals(Curve.first(which).toString())) button(c, "Reset curve", R - 250, 24, R, 96, false, new Tap() { public void go() {
            curve = Curve.first(which); picked = -1; save();
        } });
    }

    private void graph(Canvas c) {
        // levels
        for (int v = 0; v <= 100; v += 25) {
            p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(LINE);
            c.drawRect(L, y(v) - 1, R, y(v) + 1, p);
            text(c, v + "%", L - 16, y(v) + 9, 24, SOFT, Paint.Align.RIGHT, false);
        }
        // the light it has been, lately: how often, from the bottom
        float most = 0;
        for (float v : s.been) most = Math.max(most, v);
        if (most > 20) for (int i = 0; i < s.been.length; i++) {
            float n = s.been[i] / most;
            if (n < 0.02f) continue;
            float bw = (R - L) / s.been.length, t = B - 70 * (float) Math.sqrt(n);
            p.setColor(0xFF3A404C);
            c.drawRect(L + i * bw + 1, t, L + (i + 1) * bw - 1, B - 1, p);
        }
        // the car's own line between night and day
        float n0 = x(Light.NIGHT), d0 = x(Light.DAY);
        p.setColor(0xFF4A505C);
        for (float yy = T; yy < B; yy += 16) { c.drawRect(n0 - 1, yy, n0 + 1, yy + 8, p); c.drawRect(d0 - 1, yy, d0 + 1, yy + 8, p); }
        text(c, "Dark", L, 624, 24, SOFT, Paint.Align.LEFT, false);
        text(c, "Dusk", (n0 + d0) / 2, 624, 24, SOFT, Paint.Align.CENTER, false);
        text(c, "Daylight", (d0 + R) / 2, 624, 24, SOFT, Paint.Align.CENTER, false);
        text(c, "Brightest seen", R, 624, 24, SOFT, Paint.Align.RIGHT, false);

        // the curve, over a sky from night to noon
        line.reset(); fill.reset();
        fill.moveTo(L, B);
        for (int i = 0; i <= 150; i++) {
            float px = L + (R - L) * i / 150f, py = y(curve.level(lightAt(px)));
            if (i == 0) line.moveTo(px, py); else line.lineTo(px, py);
            fill.lineTo(px, py);
        }
        fill.lineTo(R, B); fill.close();
        if (sky == null || skyTo != R) {
            sky = new LinearGradient(L, 0, R, 0, new int[] { 0x553A4A8C, 0x55775A86, 0x55C98A5A, 0x55FFC861 }, new float[] { 0, 0.35f, 0.6f, 1 }, Shader.TileMode.CLAMP);
            skyTo = R;
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); p.setShader(sky);
        c.drawPath(fill, p);
        p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(SUN);
        c.drawPath(line, p);
        p.setStyle(Paint.Style.FILL);

        // now: a ring where the curve would have the screen for this light, a dot where it is
        if (!Double.isNaN(s.light)) {
            float nx = x(s.light), wy = y(s.wanted), sy = s.level > 0 ? y(s.level) : wy;
            p.setColor(INK);
            c.drawRect(nx - 1.5f, Math.min(wy, sy), nx + 1.5f, Math.max(wy, sy), p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); c.drawCircle(nx, wy, 12, p);
            p.setStyle(Paint.Style.FILL);
            if (s.level > 0) {
                c.drawCircle(nx, sy, 13, p);
                if (Math.abs(wy - sy) > 44) {
                    boolean left = nx > R - 200;
                    text(c, "Screen now", nx + (left ? -26 : 26), sy + 9, 24, INK, left ? Paint.Align.RIGHT : Paint.Align.LEFT, true);
                }
            }
        }
        if (!parked()) return;
        for (int i = 0; i < curve.points.size(); i++) {
            double[] q = curve.points.get(i);
            float px = Math.min(R, x(q[0])), py = y(curve.level(q[0]));
            p.setColor(BG); c.drawCircle(px, py, i == picked ? 24 : 19, p);
            p.setColor(SUN); c.drawCircle(px, py, i == picked ? 19 : 14, p);
            if (i == picked) {
                String t = Math.round(curve.level(q[0])) + "%";
                float bx = Math.max(L + 50, Math.min(R - 50, px)), by = py - 84 < T - 20 ? py + 36 : py - 84;
                round(c, bx - 50, by, bx + 50, by + 48, 12, SUN);
                text(c, t, bx, by + 35, 30, ON_SUN, Paint.Align.CENTER, true);
            }
        }
        text(c, note != null && android.os.SystemClock.elapsedRealtime() < noteTo ? note : "Drag a point. Tap the graph to add one. The bars show the light it's been lately.", L, 684, 26, SOFT, Paint.Align.LEFT, false);
    }

    private void side(Canvas c) {
        final float l = R + 80, r = wide - 60;
        final boolean on = s.on;
        // the switch: the whole row
        text(c, "Steady brightness", l, 71, 30, INK, Paint.Align.LEFT, true);
        round(c, r - 104, 34, r, 86, 26, on ? SUN : 0xFF4A505C);
        p.setColor(on ? ON_SUN : INK); c.drawCircle(on ? r - 26 : r - 78, 60, 19, p);
        hit(l, 24, r, 96, new Tap() { public void go() {
            prefs.edit().putBoolean("on", !on).putBoolean("carAuto", false).commit(); Keeper.changed();
        } });

        // what the screen is doing
        float w = text(c, on && s.level > 0 ? String.valueOf(s.level) : on ? "–" : "Off", l, 214, 104, INK, Paint.Align.LEFT, false);
        if (on && s.level > 0) text(c, "%", l + w + 10, 214, 44, SOFT, Paint.Align.LEFT, false);
        if (on && s.held) button(c, "Back to curve", r - 230, 140, r, 212, false, new Tap() { public void go() { Keeper.changed(); } });
        String[] says = says();
        for (int i = 0; i < says.length; i++) text(c, says[i], l, 262 + i * 36, 26, i == 0 && s.trouble != null && on ? SUN : SOFT, Paint.Align.LEFT, false);

        final int dim = prefs.getInt("dim", 60), bright = prefs.getInt("bright", 3), fade = Math.max(0, Math.min(2, prefs.getInt("fade", 1)));
        step(c, "Wait to dim", dim < 120 ? dim + " s" : dim / 60 + " min", l, r, 322, "dim", DIMS, dim);
        step(c, "Wait to brighten", bright + " s", l, r, 410, "bright", BRIGHTS, bright);
        text(c, "Fade", l, 543, 26, INK, Paint.Align.LEFT, false);
        float x = l + 100, bw = (r - x - 16) / 3;
        for (int i = 0; i < 3; i++) {
            final int n = i;
            button(c, FADES[i], x + i * (bw + 8), 498, x + i * (bw + 8) + bw, 570, i == fade, i == fade || !parked() ? null : new Tap() { public void go() { set("fade", n); } });
        }
        button(c, saving ? "Saving…" : "Save sensor log to USB", l, 620, r, 692, false, saving ? null : new Tap() { public void go() { export(); } });
    }

    private void step(Canvas c, String t, String v, float l, float r, float y, final String key, final int[] of, int now) {
        text(c, t, l, y + 45, 26, INK, Paint.Align.LEFT, false);
        int at = 0;
        for (int i = 0; i < of.length; i++) if (of[i] <= now) at = i;
        final int i = at;
        button(c, "–", r - 232, y, r - 160, y + 72, false, i == 0 || !parked() ? null : new Tap() { public void go() { set(key, of[i - 1]); } });
        text(c, v, r - 116, y + 46, 28, INK, Paint.Align.CENTER, true);
        button(c, "+", r - 72, y, r, y + 72, false, i == of.length - 1 || !parked() ? null : new Tap() { public void go() { set(key, of[i + 1]); } });
    }

    private String[] says() {
        if (!s.running) return new String[] { "Starting…" };
        if (!s.supported) return new String[] { "This head unit doesn't set its", "screen by the light sensor." };
        if (!s.on) return s.carAuto ? new String[] { "You turned the car's own", "automatic brightness on." } : new String[] { "The car sets the screen." };
        if (s.trouble != null) return s.trouble.startsWith("Something") ? new String[] { "Something else keeps setting", "the screen, so this has stopped." } : wrap(s.trouble);
        if (s.held) return new String[] { "You set this level. It stays until", "the light really changes." };
        if (s.dimsIn > 0 && s.level > s.wanted) return new String[] { "It got darker. Dims in " + s.dimsIn + " s", "if it stays that way." };
        if (!Double.isNaN(s.target) && Math.abs(s.target - s.level) > 1) return new String[] { s.target < s.level ? "Dimming" : "Brightening" };
        return new String[] { "Steady" };
    }

    private String[] wrap(String t) {
        if (t.length() > 68) t = t.substring(0, 66) + "…";
        int i = t.length() < 36 ? -1 : t.lastIndexOf(' ', 35);
        return i < 0 ? new String[] { t } : new String[] { t.substring(0, i), t.substring(i + 1) };
    }

    // ---- touch ---------------------------------------------------------------------------------------------

    @Override public boolean onTouchEvent(MotionEvent e) {
        float ex = e.getX() * wide / Math.max(1, getWidth()), ey = e.getY() / k;
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN: {
                downX = ex; downY = ey; moved = false; pressed = null;
                for (Hit h : hits) if (ex >= h.l && ex <= h.r && ey >= h.t && ey <= h.b) pressed = h;
                if (pressed != null || !parked()) break;
                // the nearest point within a fingertip; the picked one first when two are close
                double best = 62;
                int at = -1;
                for (int i = 0; i < curve.points.size(); i++) {
                    double[] q = curve.points.get(i);
                    double d = Math.hypot(Math.min(R, x(q[0])) - ex, y(curve.level(q[0])) - ey) - (i == picked ? 14 : 0);
                    if (d < best) { best = d; at = i; }
                }
                if (at >= 0) { picked = at; dragging = true; offX = Math.min(R, x(curve.points.get(at)[0])) - ex; offY = y(curve.level(curve.points.get(at)[0])) - ey; }
                break;
            }
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(ex - downX, ey - downY) > 10) moved = true;
                if (dragging && moved) {
                    // without this a finger's own width would throw the point down as it's taken hold of
                    curve.move(picked, lightAt(Math.max(L, Math.min(R, ex + offX))), (B - (ey + offY)) / (B - T) * 100);
                    Keeper.show(curve.level(curve.points.get(picked)[0]));
                }
                if (pressed != null && !in(pressed, ex, ey)) pressed = null;
                break;
            case MotionEvent.ACTION_UP:
                if (pressed != null) {
                    Hit h = pressed; pressed = null;
                    if (in(h, ex, ey)) { playSoundEffect(SoundEffectConstants.CLICK); h.tap.go(); }
                } else if (dragging) {
                    dragging = false;
                    if (moved) save();
                } else if (!moved && parked() && ex >= L && ex <= R && ey >= T - 20 && ey <= B + 10) {
                    if (picked >= 0) picked = -1;       // a tap beside it lets go of it first
                    else {
                        int i = curve.add(lightAt(ex));
                        if (i >= 0) { picked = i; playSoundEffect(SoundEffectConstants.CLICK); save(); }
                        else say(curve.points.size() >= Curve.MOST ? "That's all the points there's room for" : "Too close to another point");
                    }
                }
                break;
            default:
                if (dragging) { dragging = false; save(); }
                pressed = null;
        }
        invalidate();
        return true;
    }
    private float offX, offY;

    private static boolean in(Hit h, float x, float y) { return x >= h.l - 20 && x <= h.r + 20 && y >= h.t - 20 && y <= h.b + 20; }

    /** leaving the screen in the middle of a drag */
    void settle() { if (dragging) { dragging = false; save(); } }

    private void set(String key, int v) { prefs.edit().putInt(key, v).commit(); Keeper.changed(); }

    private void save() { prefs.edit().putString("curve" + which, curve.toString()).commit(); Keeper.changed(); }

    private void say(String t) { note = t; noteTo = android.os.SystemClock.elapsedRealtime() + 6000; }

    private boolean saving;
    private void export() {
        saving = true;
        new Thread() { @Override public void run() {
            final String t = Usb.save(getContext());
            post(new Runnable() { public void run() { saving = false; say(t); invalidate(); } });
        } }.start();
    }

    Curve shown() { return curve; }
}
