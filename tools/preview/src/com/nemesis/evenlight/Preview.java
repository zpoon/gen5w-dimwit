package com.nemesis.evenlight;

import android.graphics.Audit;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import com.nemesis.evenlight.core.Curve;
import com.nemesis.evenlight.core.Light;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;

/** Draws the screen off-car, checks it (text size, contrast, overlaps, targets) and tries real taps and drags. */
public class Preview {
    static File out; static int bad;
    static Panel v;
    static void fail(String s) { System.out.println("AUDIT " + s); bad++; }
    static void check(boolean ok, String s) { if (ok) System.out.println("ok   " + s); else fail(s); }

    static Keeper.State state(double light, int level, double target, int dims) {
        Keeper.State s = new Keeper.State();
        s.running = s.on = true; s.light = light; s.level = level; s.target = target; s.dimsIn = dims; s.park = true;
        s.scale = new Light("3,1023"); s.wanted = v.shown().level(light);
        for (int i = 0; i < s.been.length; i++) s.been[i] = (float) (60 * Math.exp(-Math.pow((i - 38) / 5.0, 2)) + 22 * Math.exp(-Math.pow((i - 9) / 3.0, 2)));
        return s;
    }

    static void shot(String name) throws Exception {
        BufferedImage img = new BufferedImage(v.width, v.height, BufferedImage.TYPE_INT_ARGB);
        Audit.start();
        v.onDraw(new Canvas(img));
        for (String x : (List<String>) Audit.check(v.width, v.height)) fail(name + ": " + x);
        List<float[]> t = v.targets();
        for (int i = 0; i < t.size(); i++) {
            float[] a = t.get(i);
            if (a[2] - a[0] < 72 || a[3] - a[1] < 72) fail(name + ": small target");
            for (int j = 0; j < i; j++) { float[] b = t.get(j); if (a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]) fail(name + ": targets overlap"); }
        }
        javax.imageio.ImageIO.write(img, "png", new File(out, name + ".png"));
    }

    static void touch(int a, float x, float y) { v.onTouchEvent(new MotionEvent(x, y, a)); }
    static void tap(float x, float y) { touch(0, x, y); touch(1, x, y); }
    static void drag(float x, float y, float tx, float ty) { touch(0, x, y); for (int i = 1; i <= 10; i++) touch(2, x + (tx - x) * i / 10, y + (ty - y) * i / 10); touch(1, tx, ty); }

    public static void main(String[] a) throws Exception {
        out = new File(a[0]); out.mkdirs();
        v = new Panel(new android.content.Context());
        Keeper.state = state(600, 97, 97, -1); shot("1-day");
        Keeper.state = state(9, 97, 97, 42); shot("2-under-a-bridge");
        Keeper.state = state(2, 71, 32, -1); shot("3-dimming");
        Keeper.state = state(1, 32, 32, -1); shot("4-night");
        Keeper.State s = state(600, 55, 55, -1); s.held = true; Keeper.state = s; shot("5-set-by-hand");
        s = state(600, 97, 97, -1); s.park = false; Keeper.state = s; shot("6-driving");
        String was = v.shown().toString();
        drag(700, 300, 700, 500); tap(700, 300);
        check(v.shown().toString().equals(was), "driving: the curve can't be changed");
        s = state(600, -1, Double.NaN, -1); s.on = false; Keeper.state = s; shot("7-off");
        s.carAuto = true; shot("8-off-by-the-car");
        s = state(600, 97, 97, -1); s.trouble = "Something else keeps setting the screen"; Keeper.state = s; shot("9-something-else");
        s = new Keeper.State(); s.running = s.on = true; s.trouble = "Waiting for the light sensor"; Keeper.state = s; shot("10-waiting");
        s = new Keeper.State(); s.running = true; s.supported = false; Keeper.state = s; shot("11-not-supported");
        v.height = 625; Keeper.state = state(600, 97, 97, -1); shot("12-with-top-bar"); v.height = 720;

        // drags and taps, on the real thing: the third point of the first curve
        Keeper.state = state(600, 97, 97, -1); shot("1-day");
        float x = (float) (120 + Keeper.state.scale.at(46) * (1300 - 120)), y = 584 - 0.62f * 456;
        touch(0, x + 12, y + 9); for (int i = 1; i <= 10; i++) touch(2, x + 12 + 5 * i, y + 9 - 5 * i); shot("13-dragging"); touch(1, x + 62, y - 41);
        double[] q = v.shown().points.get(2);
        check(Math.abs(q[1] - (62 + 50 / 4.56)) < 0.6 && q[0] > 46, "a point follows the finger, without a jump as it's taken hold of (" + Math.round(q[1]) + " %)");
        check(Keeper.curve(v.getContext(), 0).toString().equals(v.shown().toString()) && !v.shown().toString().equals(was), "and is saved");
        tap(900, 500); check(v.picked < 0 && v.shown().points.size() == 5, "a tap beside it lets go");
        tap(1180, 500); check(v.shown().points.size() == 6 && v.picked == 4, "a tap on the graph adds a point"); shot("14-added");
        tap(1200, 60); check(v.shown().points.size() == 5, "Remove point takes it away"); shot("15-changed");
        tap(1200, 60); check(v.shown().toString().equals(was), "Reset curve brings the first one back"); shot("1-day");
        tap(440, 60); check(v.which == 1 && v.shown().toString().equals(Curve.first(1).toString()), "another curve"); shot("16-brighter");
        tap(1824, 358); check(Keeper.prefs(v.getContext()).getInt("dim", 0) == 90, "longer before dimming");
        tap(1700, 60); check(Keeper.prefs(v.getContext()).getBoolean("on", true) == false, "the switch");
        System.out.println(bad == 0 ? "screens ok" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
