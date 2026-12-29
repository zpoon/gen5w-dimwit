package com.nemesis.dimwit.core;

import java.util.ArrayList;
import java.util.List;

/**
 * How bright the screen should be for each amount of light: 2 to 8 points, a smooth line through them that never goes
 * down as it gets lighter, so more light can't mean a darker screen. Levels are the car's own 1 to 100.
 *
 * The warmth curve is the same thing for how cool the picture is (100: untouched), so it can only get warmer as it darkens.
 */
public final class Curve {
    public static final int FEWEST = 2, MOST = 8;
    /** in daylight (the car's own rule) never under this: a black screen in the sun couldn't be put right on the screen */
    public static final int DAY_FLOOR = 30;

    public static final int WARM = 3;
    public final boolean warm;
    public Curve(boolean warm) { this.warm = warm; }

    public final List<double[]> points = new ArrayList<double[]>();   // {light, level}, darkest first

    public static final String[] NAMES = { "Everyday", "Brighter", "Dimmer" };
    private static final String[] FIRST = {
        "0:30 5:34 46:62 250:85 1000:100",
        "0:42 5:48 46:75 250:95 1000:100",
        "0:18 5:22 46:48 250:72 1000:92",
        "0:40 5:55 46:100",
    };

    public static Curve first(int i) { return parse(FIRST[i], null, i == WARM); }

    /** what was saved; anything that isn't a curve gives the other one */
    public static Curve parse(String s, Curve other) { return parse(s, other, other != null && other.warm); }

    public static Curve parse(String s, Curve other, boolean warm) {
        Curve c = new Curve(warm);
        try {
            double at = -1, up = 0;
            for (String p : s.trim().split(" ")) {
                String[] x = p.split(":");
                double l = Double.parseDouble(x[0]), v = Double.parseDouble(x[1]);
                if (!(l > at) || !(v >= up) || !(v >= c.least() && v <= 100) || l > 65535) return other;
                c.points.add(new double[] { l, v });
                at = l; up = v;
            }
        } catch (RuntimeException e) { return other; }
        return c.points.size() < FEWEST || c.points.size() > MOST ? other : c;
    }

    @Override public String toString() {
        StringBuilder b = new StringBuilder();
        for (double[] p : points) b.append(b.length() > 0 ? " " : "").append(Math.round(p[0] * 10) / 10.0).append(':').append(Math.round(p[1] * 10) / 10.0);
        return b.toString();
    }

    private int least() { return warm ? 0 : 1; }

    private static double x(double l) { return Math.log(1 + Math.max(0, l)); }

    /** the level for this much light: a monotone cubic (Fritsch and Carlson), flat before the first point and after the last */
    public double level(double l) {
        int n = points.size();
        double at = x(l), v;
        if (at <= x(points.get(0)[0])) v = points.get(0)[1];
        else if (at >= x(points.get(n - 1)[0])) v = points.get(n - 1)[1];
        else {
            int i = 0;
            while (at > x(points.get(i + 1)[0])) i++;
            double x0 = x(points.get(i)[0]), h = x(points.get(i + 1)[0]) - x0, y0 = points.get(i)[1], y1 = points.get(i + 1)[1];
            double d = (y1 - y0) / h, m0 = slope(i), m1 = slope(i + 1);
            if (d == 0) m0 = m1 = 0;
            else {   // kept within three times the straight line's slope, or it would swing past its points
                m0 = Math.min(m0, 3 * d); m1 = Math.min(m1, 3 * d);
            }
            double t = (at - x0) / h, t2 = t * t, t3 = t2 * t;
            v = (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * h * m0 + (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * h * m1;
        }
        if (!warm && l >= Light.DAY) v = Math.max(v, DAY_FLOOR);
        return Math.max(least(), Math.min(100, v));
    }

    private double part(int i) { return (points.get(i + 1)[1] - points.get(i)[1]) / (x(points.get(i + 1)[0]) - x(points.get(i)[0])); }

    private double slope(int i) {
        int n = points.size();
        if (i == 0) return part(0);
        if (i == n - 1) return part(n - 2);
        double a = part(i - 1), b = part(i);
        return a <= 0 || b <= 0 ? 0 : 2 * a * b / (a + b);
    }

    /**
     * Drags a point. It stays between its neighbours in light (at least a small step apart) and never crosses them in
     * level: they stop it, so one point can't move another.
     */
    public void move(int i, double l, double level) {
        double lo = i == 0 ? 0 : x(points.get(i - 1)[0]) + 0.1, hi = i == points.size() - 1 ? x(65535) : x(points.get(i + 1)[0]) - 0.1;
        double at = Math.max(lo, Math.min(hi, x(l)));
        double below = i == 0 ? least() : points.get(i - 1)[1], above = i == points.size() - 1 ? 100 : points.get(i + 1)[1];
        points.get(i)[0] = Math.exp(at) - 1;
        points.get(i)[1] = Math.max(below, Math.min(above, level));
    }

    /** a new point on the line; its place, or -1 when there's no room */
    public int add(double l) {
        if (points.size() >= MOST) return -1;
        double at = x(l);
        int i = 0;
        for (double[] p : points) {
            if (Math.abs(x(p[0]) - at) < 0.2) return -1;
            if (x(p[0]) < at) i++;
        }
        // on the line as drawn, daylight's floor left out, so its neighbours keep their order
        double below = i == 0 ? least() : points.get(i - 1)[1], above = i == points.size() ? 100 : points.get(i)[1];
        points.add(i, new double[] { l, Math.max(below, Math.min(above, level(l))) });
        return i;
    }

    /**
     * The owner set this level by hand in this light: the curve goes through it from now on. The line near it moves along,
     * less the further away, so one correction doesn't make a bump; points further out only move where they'd be in the way.
     */
    public void teach(double l, double v) {
        if (!warm && l >= Light.DAY) v = Math.max(v, DAY_FLOOR);
        v = Math.max(least(), Math.min(100, v));
        double at = x(l), by = v - level(l);
        for (double[] p : points) { double d = (x(p[0]) - at) / 0.9; p[1] = Math.max(least(), Math.min(100, p[1] + by * Math.exp(-d * d))); }
        int near = 0, i = 0;
        for (int k = 0; k < points.size(); k++) if (Math.abs(x(points.get(k)[0]) - at) < Math.abs(x(points.get(near)[0]) - at)) near = k;
        if (points.size() >= MOST || Math.abs(x(points.get(near)[0]) - at) < 0.35) { points.set(near, new double[] { l, v }); i = near; }
        else { while (i < points.size() && x(points.get(i)[0]) < at) i++; points.add(i, new double[] { l, v }); }
        for (int k = i - 1; k >= 0; k--) points.get(k)[1] = Math.min(points.get(k)[1], points.get(k + 1)[1]);
        for (int k = i + 1; k < points.size(); k++) points.get(k)[1] = Math.max(points.get(k)[1], points.get(k - 1)[1]);
    }

    public boolean remove(int i) {
        if (points.size() <= FEWEST || i < 0 || i >= points.size()) return false;
        points.remove(i);
        return true;
    }
}
