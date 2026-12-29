package com.nemesis.dimwit.core;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Whether a level set by hand says something about the curve: only if it was left alone for half a minute, in light that
 * stayed about the same around it. Set at a bridge or while the light was changing, it says nothing.
 */
public final class Lesson {
    static final long STAY = 30000, BEFORE = 10000;
    private static final double SAME = 0.8;   // of the eye's scale (ln): about twice the light
    private final ArrayDeque<double[]> seen = new ArrayDeque<double[]>();
    private long at = -1;
    private double level;

    public void light(long now, double l) {
        seen.addLast(new double[] { now, l });
        while (seen.peekFirst()[0] < now - STAY - BEFORE - 2000) seen.removeFirst();
    }

    public void set(long now, double level) { at = now; this.level = level; }
    public void drop() { at = -1; }

    /** {light, level} once, when there's something to learn; else null */
    public double[] tick(long now) {
        if (at < 0 || now - at < STAY) return null;
        double[] l = since(at - BEFORE);
        at = -1;
        int n = l.length;
        if (n < 10 || Math.log((1 + l[n * 9 / 10]) / (1 + l[n / 10])) > SAME) return null;
        return new double[] { l[n / 2], level };
    }

    /** the usual light of the last ms, NaN when there was none */
    public double lately(long now, long ms) { double[] l = since(now - ms); return l.length == 0 ? Double.NaN : l[l.length / 2]; }

    private double[] since(long from) {
        double[] v = new double[seen.size()];
        int n = 0;
        for (double[] s : seen) if (s[0] >= from) v[n++] = s[1];
        v = Arrays.copyOf(v, n);
        Arrays.sort(v);
        return v;
    }
}
