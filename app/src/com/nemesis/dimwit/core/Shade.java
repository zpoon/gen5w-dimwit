package com.nemesis.dimwit.core;

/**
 * The tint's colour. A window over the screen can only be blended in (out = picture x (1 - a) + colour x a), so blue is
 * taken away from everything and some of the red and green given back. That lifts black a little, as the car's own blue
 * light filter does; the colour is kept dark for that. At full warmth half the blue is left. No sleep claims: it's a look.
 */
public final class Shade {
    /** never more than half the light away: a screen that can't be read can't be put right on it */
    public static final int[] EXTRA = { 0, 10, 20, 30, 40, 50 };

    private Shade() { }

    /** warm and dim: 0 to 100 (dim: % less light, 50 at most); 0 when there's nothing to draw */
    public static int argb(double warm, double dim) {
        double w = Math.max(0, Math.min(100, warm)) / 100, d = Math.max(0, Math.min(50, dim)) / 100;
        double aw = 0.5 * w, a = 1 - (1 - aw) * (1 - d);
        if (a < 0.004) return 0;
        double k = aw * (1 - d) / a;   // both layers in one
        int r = (int) Math.round((90 + 40 * w) * k), g = (int) Math.round((36 + 9 * w) * k);
        return (int) Math.round(a * 255) << 24 | r << 16 | g << 8;
    }

    /** plain dark (0 to 1) over a tint, in one colour */
    public static int over(int argb, double veil) {
        double v = Math.max(0, Math.min(0.75, veil)), b = (argb >>> 24) / 255.0, a = 1 - (1 - b) * (1 - v);
        if (v < 0.004) return argb;
        double k = b * (1 - v) / a;
        return (int) Math.round(a * 255) << 24 | (int) Math.round((argb >> 16 & 255) * k) << 16 | (int) Math.round((argb >> 8 & 255) * k) << 8 | (int) Math.round((argb & 255) * k);
    }

    /** how much of the extra dimming for this light: all of it in the dark, none from dusk on */
    public static double dark(double l) {
        double x = (Math.log(1 + 12) - Math.log(1 + Math.max(0, l))) / (Math.log(1 + 12) - Math.log(1 + 2));
        return Math.max(0, Math.min(1, x));
    }
}
