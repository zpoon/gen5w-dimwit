package com.nemesis.evenlight.core;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Decides when the screen really should change. The car follows every shadow; this waits.
 *
 * Darker: only when it has been darker for four fifths of the wait (a minute), so a bridge, a line of trees or a short
 * tunnel does nothing, and a passing lamp doesn't stop the evening. Brighter: after a few seconds without a break, so
 * the screen can be read again soon and a flash of light does nothing. After brightening the wait starts over, so it
 * can't go up and straight down again. Levels closer than BAND are the same level.
 *
 * Told the time in ms by a clock that never jumps. No Android here.
 */
public final class Steady {
    public static final double BAND = 4;
    /** in Park a dark place is a garage, not a bridge */
    public static final long PARKED_MS = 10000;
    static final long START_MS = 3000;
    /** % a second: down slowly (the owner's choice, FADES), up quickly */
    public static final double UP = 25;
    public static final double[] FADES = { 1.5, 3, 8 };

    public long dimMs = 60000, brightMs = 3000;
    public double fade = FADES[1];

    private final ArrayDeque<double[]> seen = new ArrayDeque<double[]>();   // {ms, wanted level}, since the last brightening
    private double target = Double.NaN, out = Double.NaN;
    private long last, brightSince = -1, started = -1;
    private double brightLeast;
    private double heldAt = Double.NaN;   // what the curve wanted when the owner set a level by hand

    public double target() { return target; }
    public double out() { return out; }
    public boolean held() { return !Double.isNaN(heldAt); }

    /** the owner set the level by hand: it stays until the light has really changed */
    public void hold(double level, double wanted) {
        target = out = level;
        heldAt = wanted;
        seen.clear(); brightSince = -1;
    }

    /** go by the curve again, now: it was changed, or the owner asked */
    public void release(double wanted) {
        heldAt = Double.NaN;
        seen.clear(); brightSince = -1;
        if (!Double.isNaN(target)) target = wanted;
    }

    /** the screen as it is when we begin, so the first change is a fade too */
    public void begin(double level) { if (Double.isNaN(out)) out = level; }

    /**
     * Once or more a second. wanted: the curve's level for the light now. Returns the level to show, NaN until there's
     * been light to go by for START_MS.
     */
    public double tick(long now, double wanted, boolean parked) {
        if (started < 0) { started = now; last = now; }
        double dt = Math.min(2, Math.max(0, (now - last) / 1000.0));
        last = now;
        long wait = parked ? Math.min(PARKED_MS, dimMs) : dimMs;
        seen.addLast(new double[] { now, wanted });
        while (seen.size() > 1 && seen.peekFirst()[0] < now - dimMs) seen.removeFirst();
        if (Double.isNaN(target)) {
            if (now - started < START_MS) return Double.NaN;
            target = share(now, START_MS, 0.5);
            if (Double.isNaN(out)) out = target;
        }

        double from = held() ? heldAt : target, step = held() ? 15 : BAND;
        if (wanted > from + step) {
            if (brightSince < 0) { brightSince = now; brightLeast = wanted; }
            brightLeast = Math.min(brightLeast, wanted);
            if (now - brightSince >= brightMs) { target = brightLeast; done(); }
        } else brightSince = -1;

        if (!seen.isEmpty() && now - seen.peekFirst()[0] >= wait - 1500) {   // the readings go back far enough
            double dark = share(now, wait, 0.8);
            if (dark < from - step) { target = dark; if (held()) done(); }
        }

        if (out < target) out = Math.min(target, out + UP * dt);
        else if (out > target) out = Math.max(target, out - fade * dt);
        return out;
    }

    private void done() { heldAt = Double.NaN; seen.clear(); brightSince = -1; }

    /** seconds until it dims if it stays as dark as now; -1: it isn't about to */
    public int dimsIn(long now, boolean parked) {
        if (Double.isNaN(target) || seen.isEmpty()) return -1;
        double from = held() ? heldAt : target, step = held() ? 15 : BAND;
        if (!(seen.peekLast()[1] < from - step)) return -1;
        long wait = parked ? Math.min(PARKED_MS, dimMs) : dimMs, lit = 0, dark = 0, first = (long) seen.peekFirst()[0];
        for (double[] s : seen) if (s[0] >= now - wait) { if (s[1] < from - step) dark++; else lit++; }
        if (dark + lit == 0) return -1;
        // dark for four fifths of the wait: what's still missing of that
        long been = (long) ((now - Math.max(first, now - wait)) * dark / (double) (dark + lit));
        long left = Math.max(wait - (now - first), lit == 0 ? 0 : (long) (wait * 0.8) - been);
        return (int) Math.max(1, (left + 999) / 1000);
    }

    /** the level that this share of the last ms were at or under */
    private double share(long now, long ms, double part) {
        double[] v = new double[seen.size()];
        int n = 0;
        for (double[] s : seen) if (s[0] >= now - ms) v[n++] = s[1];
        if (n == 0) return seen.peekLast()[1];
        Arrays.sort(v, 0, n);
        return v[Math.min(n - 1, (int) Math.ceil(n * part) - 1)];
    }
}
