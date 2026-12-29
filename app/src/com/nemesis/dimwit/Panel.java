package com.nemesis.dimwit;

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

import com.nemesis.dimwit.core.Curve;
import com.nemesis.dimwit.core.Light;
import com.nemesis.dimwit.core.Shade;
import com.nemesis.dimwit.core.Steady;

import java.util.ArrayList;
import java.util.List;

/**
 * The screen: Brightness and Warmth, each a curve on the left, dragged with a finger, and what's going on on the right;
 * Dark road, the star key's mode; and Settings, the waits and the light or dark look. Drawn at
 * 1920 x 720 and scaled to the view's height; extra width (the car's top bar takes height) goes to the graph.
 * Text is 24 px or more and 7:1 or better, targets 72 px or more. Curves are only changed in Park.
 */
final class Panel extends View {
    private static final int BG = 0xFF0E1014, INK = 0xFFF4F1EA, SOFT = 0xFFBDBBB4, LINE = 0xFF2C3038, KEY = 0xFF20242C, SUN = 0xFFFFC861, EMBER = 0xFFFF9A5C, ON_SUN = 0xFF1B1405;
    private static final float L = 120, T = 128, B = 584;   // the graph
    private static final int[] DIMS = { 10, 20, 30, 45, 60, 90, 120, 180, 300 }, BRIGHTS = { 1, 2, 3, 5, 8, 12, 15 };
    private static final String[] PAGES = { "Brightness", "Warmth", "Dark road", "Settings" };
    private static final int[] LEVELS = { 5, 8, 10, 12, 16, 20, 30, 40 }, WARMS = { 0, 20, 40, 60, 80, 100 };
    private static final String[] FADES = { "Slow", "Normal", "Fast", "Off" };

    private interface Tap { void go(); }
    private static final class Hit { float l, t, r, b; Tap tap; }
    private final List<Hit> hits = new ArrayList<Hit>();
    List<float[]> targets() { List<float[]> x = new ArrayList<float[]>(); for (Hit h : hits) x.add(new float[] { h.l, h.t, h.r, h.b }); return x; }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Path line = new Path(), fill = new Path();
    private final SharedPreferences prefs;
    private Shader sky; private float skyTo; private boolean skyWarm;
    private float k = 1, R = 1300, wide = 1920;

    int page, which, picked = -1;      // which: the brightness curve in use
    private Curve curve;               // the open page's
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
    /** a curve's value as it's shown: the warmth curve holds how cool the picture is */
    private double seen(double v) { return curve.warm ? 100 - v : v; }
    private float yAt(double light) { return y(seen(curve.level(light))); }
    private int ink() { return curve.warm ? EMBER : SUN; }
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
        tabs(c);
        if (page != 1 && !dragging) {   // it may have learned something meanwhile
            Curve now = Keeper.curve(getContext(), which);
            if (page == 0 && !now.toString().equals(curve.toString())) { curve = now; picked = -1; }
        }
        if (page == 2) road(c); else if (page == 3) settings(c);
        else { if (s.pair) levels(c); else graph(c); if (page == 1) warmth(c); else if (s.pair) pair(c); else brightness(c); }
        c.restore();
    }

    private void tabs(Canvas c) {
        float x = L;
        for (int i = 0; i < 4; i++) {
            final int n = i;
            button(c, PAGES[i], x, 24, x + 210, 96, i == page, i == page ? null : new Tap() { public void go() { open(n); } });
            x += 222;
        }
        if (page > 1 || page == 0 && s.pair) return;
        if (!parked()) { text(c, s.pair ? "Change it in Park" : "Edit curves in Park", R, 70, 26, SOFT, Paint.Align.RIGHT, false); return; }
        if (s.pair) return;
        if (picked >= 0 && curve.points.size() > Curve.FEWEST) button(c, "Remove point", R - 250, 24, R, 96, false, new Tap() { public void go() {
            if (curve.remove(picked)) { picked = -1; save(); }
        } });
        else if (!curve.toString().equals(Curve.first(slot()).toString())) button(c, "Reset curve", R - 250, 24, R, 96, false, new Tap() { public void go() {
            curve = Curve.first(slot()); picked = -1; save();
        } });
    }

    private int slot() { return page == 1 ? Curve.WARM : which; }

    void open(int n) {
        settle();
        page = n; picked = -1;
        curve = Keeper.curve(getContext(), slot());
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
            float px = L + (R - L) * i / 150f, py = yAt(lightAt(px));
            if (i == 0) line.moveTo(px, py); else line.lineTo(px, py);
            fill.lineTo(px, py);
        }
        fill.lineTo(R, B); fill.close();
        if (sky == null || skyTo != R || skyWarm != curve.warm) {
            skyWarm = curve.warm;
            sky = new LinearGradient(L, 0, R, 0, curve.warm ? new int[] { 0x66FF9A5C, 0x55E08A60, 0x33B09080, 0x22A0B4D0 } : new int[] { 0x553A4A8C, 0x55775A86, 0x55C98A5A, 0x55FFC861 }, new float[] { 0, 0.35f, 0.6f, 1 }, Shader.TileMode.CLAMP);
            skyTo = R;
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF); p.setShader(sky);
        c.drawPath(fill, p);
        p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(ink());
        c.drawPath(line, p);
        p.setStyle(Paint.Style.FILL);

        double[] hint = page == 0 && s.on ? Keeper.hint(getContext()) : null;
        if (hint != null && (int) hint[0] == which) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setColor(EMBER);
            c.drawCircle(x(hint[1]), y(hint[2]), 20, p);
            p.setStyle(Paint.Style.FILL);
        }
        // now: a ring where the curve would have the screen for this light, a dot where it is
        if (!Double.isNaN(s.light)) {
            double now = curve.warm ? s.warmOn ? s.warmth : Double.NaN : s.level > 0 ? s.level : Double.NaN;
            boolean is = !Double.isNaN(now);
            float nx = x(s.light), wy = yAt(s.light), sy = is ? y(now) : wy;
            p.setColor(INK);
            c.drawRect(nx - 1.5f, Math.min(wy, sy), nx + 1.5f, Math.max(wy, sy), p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); c.drawCircle(nx, wy, 12, p);
            p.setStyle(Paint.Style.FILL);
            if (is) {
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
            float px = Math.min(R, x(q[0])), py = yAt(q[0]);
            p.setColor(BG); c.drawCircle(px, py, i == picked ? 24 : 19, p);
            p.setColor(ink()); c.drawCircle(px, py, i == picked ? 19 : 14, p);
            if (i == picked) {
                String t = Math.round(seen(curve.level(q[0]))) + "%";
                float bx = Math.max(L + 50, Math.min(R - 50, px)), by = py - 84 < T - 20 ? py + 36 : py - 84;
                round(c, bx - 50, by, bx + 50, by + 48, 12, ink());
                text(c, t, bx, by + 35, 30, ON_SUN, Paint.Align.CENTER, true);
            }
        }
        // the ring again, around a point that would hide it
        if (!Double.isNaN(s.light)) for (int i = 0; i < curve.points.size(); i++) if (i != picked) {
            double[] q = curve.points.get(i);
            float px = Math.min(R, x(q[0])), py = yAt(q[0]);
            if (Math.hypot(px - x(s.light), py - yAt(s.light)) > 22) continue;
            p.setColor(INK); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); c.drawCircle(px, py, 22, p); p.setStyle(Paint.Style.FILL);
        }
        text(c, note != null && android.os.SystemClock.elapsedRealtime() < noteTo ? note : "Drag a point. Tap the graph to add one. The bars show the light it's been lately.", L, 684, 26, SOFT, Paint.Align.LEFT, false);
    }

    private void toggle(Canvas c, String t, float l, float r, float y, final String key, final boolean on) {
        text(c, t, l, y + 47, 30, INK, Paint.Align.LEFT, true);
        round(c, r - 104, y + 10, r, y + 62, 26, on ? SUN : 0xFF4A505C);
        p.setColor(on ? ON_SUN : INK); c.drawCircle(on ? r - 26 : r - 78, y + 36, 19, p);
        hit(l, y, r, y + 72, new Tap() { public void go() {
            SharedPreferences.Editor e = prefs.edit().putBoolean(key, !on);
            if (key.equals("on")) e.putBoolean("carAuto", false);
            if (key.equals("theme")) e.putBoolean("themeOff", false);
            e.commit(); Keeper.changed();
        } });
    }

    private void figure(Canvas c, String v, boolean percent, String[] says, float l, boolean alarm) {
        float w = text(c, v, l, 214, 104, INK, Paint.Align.LEFT, false);
        if (percent) text(c, "%", l + w + 10, 214, 44, SOFT, Paint.Align.LEFT, false);
        for (int i = 0; i < says.length; i++) text(c, says[i], l, 262 + i * 36, 26, alarm ? SUN : SOFT, Paint.Align.LEFT, false);
    }

    private void brightness(Canvas c) {
        final float l = R + 80, r = wide - 60;
        toggle(c, "Steady brightness", l, r, 24, "on", s.on);
        final double[] hint = s.on ? Keeper.hint(getContext()) : null;
        boolean is = s.level > 0 && (s.on || s.road);
        figure(c, is ? String.valueOf(s.level) : s.on ? "–" : "Off", is,
            hint != null ? new String[] { "You chose " + Math.round(hint[2]) + "% in this much light." } : says(), l, s.trouble != null && s.on);
        if (hint != null) {
            if (!parked()) text(c, "Keep it on the curve? Ask me in Park.", l, 298, 26, SOFT, Paint.Align.LEFT, false);
            else {
                float half = (r - l - 8) / 2;
                button(c, "Keep it", l, 284, l + half, 356, true, new Tap() { public void go() { if ((int) hint[0] != which) { which = (int) hint[0]; prefs.edit().putInt("which", which).commit(); } Keeper.answer(getContext(), true); } });
                button(c, "No, thanks", l + half + 8, 284, r, 356, false, new Tap() { public void go() { Keeper.answer(getContext(), false); } });
            }
        }
        if (s.on && s.held) button(c, "Back to curve", r - 230, 140, r, 212, false, new Tap() { public void go() { Keeper.changed(); } });

        if (hint == null) text(c, "Curve", l, 370, 26, SOFT, Paint.Align.LEFT, false);
        float bw = (r - l - 16) / 3;
        for (int i = 0; i < 3; i++) {
            final int n = i;
            button(c, Curve.NAMES[i], l + i * (bw + 8), 388, l + i * (bw + 8) + bw, 460, i == which, i == which ? null : new Tap() { public void go() {
                which = n; picked = -1; curve = Keeper.curve(getContext(), n);
                prefs.edit().putInt("which", n).commit(); Keeper.changed();
            } });
        }
        int extra = prefs.getInt("extra", 0);
        step(c, "Extra dim", extra == 0 ? "Off" : extra + "%", l, r, 512, "extra", Shade.EXTRA, extra);
        text(c, "Darker than the car goes, only", l, 624, 26, SOFT, Paint.Align.LEFT, false);
        text(c, "when it's dark outside.", l, 660, 26, SOFT, Paint.Align.LEFT, false);
    }

    /** beside the picture, on a car whose light sensor only says day or night: the look is held, and the jump waits */
    private void pair(Canvas c) {
        final float l = R + 80, r = wide - 60;
        String now = s.road ? "Dark" : s.on ? s.night ? "Night" : "Day" : "Off";
        String say = s.road ? "Dark road mode is on." : !s.on ? s.carAuto ? "You picked a mode in the car's settings, so this went off." : "Stops the screen jumping to night under a bridge."
            : Double.isNaN(s.light) ? "Waiting for the car to say day or night." : s.turning ? "Going to night" : s.dimsIn > 0 && !s.night ? "It got darker. Night in " + s.dimsIn + " s if it stays that way." : "Steady";
        int dim = toDim(), extra = prefs.getInt("extra", 0);
        toggle(c, "Steady brightness", l, r, 24, "on", s.on);
        figure(c, now, false, wrap(say), l, s.on && s.dimsIn > 0 && !s.night);
        float y = 334;
        if (s.clusterMost > 0) { toggle(c, "Day and night levels", l, r, y, "cluster", s.clusterOn); y += 100; }
        step(c, "Wait to dim", waits(dim), l, r, y, "dim", DIMS, dim);
        step(c, "Extra dim", extra == 0 ? "Off" : extra + "%", l, r, y + 100, "extra", Shade.EXTRA, extra);
        text(c, "Darker than the car goes, at night.", l, y + 212, 26, SOFT, Paint.Align.LEFT, false);
    }
    private int toDim() { return prefs.getInt("dim", 60); }
    private static String waits(int dim) { return dim < 120 ? dim + " s" : dim / 60 + " min"; }

    // On a car that only says day or night, brightness (the car's own slider) and warmth are a level for each, dragged up or down
    // on a picture of a day, a night and the next day
    private static final float WAIT = 110;
    private int held = -1;             // the level while it's dragged
    private boolean heldDay;           // which
    private float heldOff;
    private int most() { return page == 1 ? 100 : s.clusterMost; }
    private boolean mine() { return page == 1 || s.clusterOn && s.clusterMost > 0; }     // there are levels to drag
    private int levelOf(boolean day) {
        return held >= 0 && heldDay == day ? held : page == 1 ? day ? Keeper.warmDay(getContext()) : Keeper.warmNight(getContext())
            : Math.min(s.clusterMost, prefs.getInt(day ? "clusterDay" : "clusterNight", s.clusterMost));
    }
    private float edge(boolean first) { return first ? L + (R - L) * 0.27f : R - (R - L) * 0.27f; }

    private void holdAt(float ey) {
        double v = (B - (ey + heldOff)) / (B - T) * most();
        held = page == 1 ? Math.max(0, Math.min(100, (int) Math.round(v / 5) * 5)) : Math.max(1, Math.min(s.clusterMost, (int) Math.round(v)));
        if (page == 1) Keeper.show(100 - held, true);
    }
    private void letGo() { if (held >= 0) { set(page == 1 ? heldDay ? "warmDay" : "warmNight" : heldDay ? "clusterDay" : "clusterNight", held); held = -1; } }

    private void levels(Canvas c) {
        boolean warm = page == 1, mine = mine(), on = warm ? s.warmOn : mine && s.on, waits = !warm && s.on;
        final float a = edge(true), b = edge(false), slope = 26, d1 = (L + a) / 2, d2 = (b + R) / 2;
        int v = mine ? levelOf(false) : 0, w = mine ? levelOf(true) : 0;
        float y = B - (mine ? v / (float) most() : 0.45f) * (B - T), z = B - (mine ? w / (float) most() : 0.8f) * (B - T);
        // where it goes to night: at the edge, or with Steady brightness once it has stayed dark for the wait
        float n0 = waits ? a + WAIT : a - slope, n1 = n0 + 2 * slope, n2 = b - slope, n3 = b + slope, m = warm ? (a + b) / 2 : (n1 + n2) / 2;
        int ink = !on ? SOFT : warm ? EMBER : SUN;
        round(c, L, T, a, B, 0, 0xFF171B22); round(c, b, T, R, B, 0, 0xFF171B22);
        for (int i = 0; i <= 4 && mine; i++) {
            float g = B - i * (B - T) / 4;
            p.setColor(LINE); c.drawRect(L - 8, g - 1, L, g + 1, p);
            text(c, warm ? i * 25 + "%" : String.valueOf(Math.round(i * most() / 4f)), L - 16, g + 9, 24, SOFT, Paint.Align.RIGHT, false);
        }
        fill.reset(); fill.moveTo(L, B); fill.lineTo(L, z); fill.lineTo(n0, z); fill.lineTo(n1, y); fill.lineTo(n2, y); fill.lineTo(n3, z); fill.lineTo(R, z); fill.lineTo(R, B); fill.close();
        p.setStyle(Paint.Style.FILL); p.setColor(ink & 0xFFFFFF | (on ? 0x44000000 : 0x26000000)); c.drawPath(fill, p);
        line.reset(); line.moveTo(L, z); line.lineTo(n0, z); line.lineTo(n1, y); line.lineTo(n2, y); line.lineTo(n3, z); line.lineTo(R, z);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5); p.setColor(ink); c.drawPath(line, p);
        p.setStyle(Paint.Style.FILL);
        if (z > T + 140) sun(c, d2, T + 80); else if (!mine) sun(c, d2, B - 80);
        if (waits) {
            boolean counts = s.dimsIn > 0 && !s.night;
            p.setColor(counts ? SUN : SOFT); c.drawRect(a, B - 62, a + 3, B - 6, p); c.drawRect(n0 - 3, B - 62, n0, B - 6, p);
            text(c, counts ? s.dimsIn + " s" : waits(toDim()), (a + n0) / 2, B - 24, 28, INK, Paint.Align.CENTER, counts);
        }
        if (mine) { handle(c, d1, z, warm && w == 0 ? "None" : warm ? w + "%" : String.valueOf(w), ink); handle(c, m, y, warm && v == 0 ? "None" : warm ? v + "%" : String.valueOf(v), ink); }
        boolean known = !Double.isNaN(s.light), dark = known && (waits ? s.night : s.light <= 12);
        text(c, known && !dark ? "Day, now" : "Day", d1, B + 48, 26, known && !dark ? INK : SOFT, Paint.Align.CENTER, known && !dark);
        text(c, dark ? "Night, now" : "Night", m, B + 48, 26, dark ? INK : SOFT, Paint.Align.CENTER, dark);
        text(c, "Next day", d2, B + 48, 26, SOFT, Paint.Align.CENTER, false);
        text(c, warm ? !parked() ? "Your car says only day or night, so there's one warmth for each." : on ? "Drag either up or down. The whole screen shows it while you do."
                : "Drag either up or down. Switch Warmth on to see it."
            : !mine ? s.clusterMost > 0 ? "One slider in the car sets both. Switch on Day and night levels for one each." : "The slider in the car's Display settings sets both."
            : !s.on ? "These wait for Steady brightness to be on." : "Drag either up or down, for this screen and the instrument cluster.", L, 684, 26, SOFT, Paint.Align.LEFT, false);
    }

    private void handle(Canvas c, float x, float y, String v, int ink) {
        p.setColor(BG); c.drawCircle(x, y, 27, p);
        p.setColor(ink); c.drawCircle(x, y, 21, p);
        text(c, v, x, y < T + 82 ? y + 74 : y - 44, 40, INK, Paint.Align.CENTER, true);
    }

    private void sun(Canvas c, float x, float y) {
        p.setColor(0xFF5A5F6B); c.drawCircle(x, y, 17, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(5);
        for (int i = 0; i < 8; i++) {
            float u = (float) Math.cos(i * Math.PI / 4), w = (float) Math.sin(i * Math.PI / 4);
            c.drawLine(x + u * 26, y + w * 26, x + u * 36, y + w * 36, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void warmth(Canvas c) {
        final float l = R + 80, r = wide - 60;
        boolean is = s.warmOn && !Double.isNaN(s.warmth);
        toggle(c, s.pair ? "Warmth" : "Night warmth", l, r, 24, "warm", s.warmOn);
        figure(c, is ? String.valueOf(Math.round(s.warmth)) : s.warmOn ? "–" : "Off", is, warmSays(), l, s.warmOn && !s.cameraKnown);
        boolean over = prefs.getBoolean("overPhone", true);
        if (s.warmOn && s.cameraKnown) button(c, "Try it for 30 s", l, 300, r, 372, false, new Tap() { public void go() {
            Keeper.show(s.pair ? 100 - Math.max(levelOf(false), levelOf(true)) : Math.min(40, curve.level(0)), true, 30000);   // at least 60 % warm, to see it in daylight, over CarPlay too
        } });
        toggle(c, "Over CarPlay and", l, r, 412, "overPhone", over);
        text(c, "Android Auto", l, 495, 30, INK, Paint.Align.LEFT, true);
        text(c, "Always off while a camera shows.", l, 560, 26, SOFT, Paint.Align.LEFT, false);
        if (s.ownFilter) {
            text(c, "The car's own Blue Light Filter is", l, 624, 26, SUN, Paint.Align.LEFT, false);
            text(c, "on too. Turn it off to use this one.", l, 660, 26, SUN, Paint.Align.LEFT, false);
        }
    }

    private String[] warmSays() {
        if (!s.running) return new String[] { "Starting…" };
        if (s.road) return new String[] { "Dark road mode is on." };
        if (!s.warmOn) return new String[] { s.pair ? "Less blue, by night or by day." : "Less blue as it gets dark." };
        if (!s.cameraKnown) return new String[] { "Off: the car doesn't say when", "a camera is showing." };
        if (Double.isNaN(s.light)) return s.pair ? new String[] { "Waiting for the car to say", "day or night." } : new String[] { "Waiting for the light sensor" };
        if (s.camera) return new String[] { "Hidden while the camera shows." };
        if (s.phone && !prefs.getBoolean("overPhone", true)) return new String[] { "Hidden over your phone's screen." };
        if (s.pair && s.light > 12) return new String[] { s.warmth < 1 ? "Untouched by day." : "Less blue, by day too." };
        if (s.warmth < 1) return new String[] { "Untouched until it gets dark." };
        return new String[] { "Less blue, for the dark." };
    }

    /** a list: a title and a line under it each, from the top; the controls go beside them */
    private void rows(Canvas c, float high, String[][] rows) {
        float r = wide - 60;
        for (int i = 0; i < rows.length; i++) {
            float y = 116 + i * high;
            if (rows[i][0] != null) text(c, rows[i][0], L, y + 40, 30, INK, Paint.Align.LEFT, true);
            text(c, rows[i][1], L, y + 77, 26, SOFT, Paint.Align.LEFT, false);
            if (i > 0) { p.setColor(LINE); c.drawRect(L, y - 7, r, y - 5, p); }
        }
    }

    private boolean noted() { return note != null && android.os.SystemClock.elapsedRealtime() < noteTo; }

    /** a very dim, warm screen for an unlit road, on the star key */
    private void road(Canvas c) {
        final float r = wide - 60;
        String keys = Keys.busy ? "Changing…" : Keys.said != null ? Keys.said
            : s.mod ? "Choose \"Dimwit: Dark road\" for a ★ key in the car's own button settings." : "A press switches it on or off. Held, the key opens Dimwit.";
        rows(c, 118, new String[][] {
            { "Dark road", noted() ? note : "A very dim, warm screen for a road without lights. It ends by itself when it gets light." },
            { "Brightness", s.pair ? "The car's night level. Use Extra dim to go lower." : "Of the screen, while it's on." },
            { "Warmth", "Less blue. Gone while a camera shows." },
            { "Extra dim", "Darker than the car goes." },
            { "★ key", keys },
        });
        final boolean on = s.road;
        round(c, r - 104, 126, r, 178, 26, on ? SUN : 0xFF4A505C);
        p.setColor(on ? ON_SUN : INK); c.drawCircle(on ? r - 26 : r - 78, 152, 19, p);
        hit(L, 116, r, 200, new Tap() { public void go() { String t = Keeper.road(getContext(), !on); if (!t.startsWith("Dark road o")) say(t); } });
        int level = prefs.getInt("roadLevel", 10), warm = prefs.getInt("roadWarm", 80), extra = prefs.getInt("roadExtra", 20);
        if (!s.pair) step(c, null, level + "%", L, r, 250, "roadLevel", LEVELS, level);
        step(c, null, warm == 0 ? "Off" : warm + "%", L, r, 368, "roadWarm", WARMS, warm);
        step(c, null, extra == 0 ? "Off" : extra + "%", L, r, 486, "roadExtra", Shade.EXTRA, extra);
        if (!s.mod) for (int i = 0; i < 2; i++) {
            final int k = i;
            final boolean ours = s.key[i];
            button(c, Keys.NAME[i], r - 520 + i * 264, 604, r - 264 + i * 264, 676, ours, Keys.busy || !parked() ? null : new Tap() { public void go() { Keys.set(getContext(), k, !ours); } });
        }
    }

    /** the waits, the light or dark look, learning and the log */
    private void settings(Canvas c) {
        final float r = wide - 60, x = r - 480;
        final int dim = prefs.getInt("dim", 60), bright = prefs.getInt("bright", 3), fade = Math.max(0, Math.min(s.pair ? 3 : 2, prefs.getInt("fade", s.pair ? 3 : 1)));
        rows(c, 98, new String[][] {
            { s.pair ? "Steady day and night look" : null, s.pair ? "Comes with Steady brightness on your car." : s.themeOff ? "Off: you picked a look in the car's settings." : "Comes on with Steady brightness. The light or dark look, on your phone's screen too, doesn't flip under a bridge." },
            { s.pair ? "Learn by itself" : null, s.pair ? "Not on your car: it has no curve to learn." : "Set the brightness in the car's settings and the curve moves to match, without asking first." },
            { "Wait to dim", "How long it has to stay dark first." },
            { "Wait to brighten", "Short, so the screen can be read again soon." },
            { "Fade", s.pair ? "Off: one clean change. With a fade there may be a short dark blink." : "How fast it gets darker or warmer." },
            { "Sensor log", noted() ? note + "." : "Light and brightness over time. Nothing about where you've been." + (s.pair || s.raw < 0 ? "" : " The sensor says " + s.raw + " now.") },
        });
        if (!s.pair) toggle(c, "Steady day and night look", L, r, 109, "theme", s.themeOn);
        if (!s.pair) toggle(c, "Learn by itself", L, r, 207, "learn", prefs.getBoolean("learn", false));
        step(c, null, dim < 120 ? dim + " s" : dim / 60 + " min", L, r, 319, "dim", DIMS, dim);
        step(c, null, bright + " s", L, r, 417, "bright", BRIGHTS, bright);
        final int fades = s.pair ? 4 : 3;
        float bw = (r - x - 8 * (fades - 1)) / fades;
        for (int i = 0; i < fades; i++) {
            final int n = i;
            button(c, FADES[i], x + i * (bw + 8), 515, x + i * (bw + 8) + bw, 587, i == fade, i == fade || !parked() ? null : new Tap() { public void go() { set("fade", n); } });
        }
        button(c, saving ? "Saving…" : "Save to USB", r - 260, 613, r, 685, false, saving ? null : new Tap() { public void go() { export(); } });
    }

    private void step(Canvas c, String t, String v, float l, float r, float y, final String key, final int[] of, int now) {
        if (t != null) text(c, t, l, y + 45, 26, INK, Paint.Align.LEFT, false);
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
        if (s.road) return new String[] { "Dark road mode is on." };
        if (!s.on) return s.carAuto ? new String[] { "You turned the car's own", "automatic brightness on." } : new String[] { "The car sets the screen." };
        if (s.trouble != null) return s.trouble.startsWith("Something") ? new String[] { "Something else keeps setting", "the screen, so this has stopped." } : wrap(s.trouble);
        if (s.held) return new String[] { "You set this level. It stays until", "the light really changes." };
        if (s.dimsIn > 0 && s.level > s.wanted) return new String[] { "It got darker. Dims in " + s.dimsIn + " s", "if it stays that way." };
        if (!Double.isNaN(s.target) && Math.abs(s.target - s.level) > 1) return new String[] { s.target < s.level ? "Dimming" : "Brightening" };
        return s.guess ? new String[] { "Steady. No light readings, so it goes", "by the car's own day and night." } : new String[] { "Steady" };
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
                if (pressed == null && s.pair && page < 2 && mine() && (parked() || page == 0)) {   // brightness as the car's own slider: at any time
                    if (ex < L || ex > R || ey < T - 30 || ey > B + 20) break;
                    heldDay = ex < edge(true) || ex > edge(false);
                    float at = B - levelOf(heldDay) / (float) most() * (B - T);
                    heldOff = Math.abs(ey - at) < 62 ? at - ey : 0;   // taken hold of, it stays where it is; a tap elsewhere brings it there
                    holdAt(ey);
                    break;
                }
                if (pressed != null || !parked() || page > 1 || s.pair) break;
                // the nearest point within a fingertip; the picked one first when two are close
                double best = 62;
                int at = -1;
                for (int i = 0; i < curve.points.size(); i++) {
                    double[] q = curve.points.get(i);
                    double d = Math.hypot(Math.min(R, x(q[0])) - ex, yAt(q[0]) - ey) - (i == picked ? 14 : 0);
                    if (d < best) { best = d; at = i; }
                }
                if (at >= 0) { picked = at; dragging = true; offX = Math.min(R, x(curve.points.get(at)[0])) - ex; offY = yAt(curve.points.get(at)[0]) - ey; }
                break;
            }
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(ex - downX, ey - downY) > 10) moved = true;
                if (held >= 0) holdAt(ey);
                if (dragging && moved) {
                    // without this a finger's own width would throw the point down as it's taken hold of
                    curve.move(picked, lightAt(Math.max(L, Math.min(R, ex + offX))), seen((B - (ey + offY)) / (B - T) * 100));
                    Keeper.show(curve.level(curve.points.get(picked)[0]), curve.warm);
                }
                if (pressed != null && !in(pressed, ex, ey)) pressed = null;
                break;
            case MotionEvent.ACTION_UP:
                if (pressed != null) {
                    Hit h = pressed; pressed = null;
                    if (in(h, ex, ey)) { playSoundEffect(SoundEffectConstants.CLICK); h.tap.go(); }
                } else if (held >= 0) {
                    letGo();
                } else if (dragging) {
                    dragging = false;
                    if (moved) save();
                } else if (!moved && parked() && page < 2 && !s.pair && ex >= L && ex <= R && ey >= T - 20 && ey <= B + 10) {
                    if (picked >= 0) picked = -1;       // a tap beside it lets go of it first
                    else {
                        int i = curve.add(lightAt(ex));
                        if (i >= 0) { picked = i; playSoundEffect(SoundEffectConstants.CLICK); save(); }
                        else say(curve.points.size() >= Curve.MOST ? "That's all the points there's room for" : "Too close to another point");
                    }
                }
                break;
            default:
                letGo();
                if (dragging) { dragging = false; save(); }
                pressed = null;
        }
        invalidate();
        return true;
    }
    private float offX, offY;

    private static boolean in(Hit h, float x, float y) { return x >= h.l - 20 && x <= h.r + 20 && y >= h.t - 20 && y <= h.b + 20; }

    /** leaving the screen in the middle of a drag */
    void settle() { letGo(); if (dragging) { dragging = false; save(); } }

    private void set(String key, int v) { prefs.edit().putInt(key, v).commit(); Keeper.changed(); }

    private void save() { prefs.edit().putString("curve" + slot(), curve.toString()).commit(); Keeper.changed(); }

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
