package com.nemesis.dimwit;

import android.graphics.Audit;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import com.nemesis.dimwit.core.Curve;
import com.nemesis.dimwit.core.Light;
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
        s.warmOn = s.themeOn = true; s.warmth = 100 - Curve.first(Curve.WARM).level(light);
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
        Keeper.state = state(0, 30, 30, -1); Keeper.state.raw = 0; shot("3-darkest"); v.open(3); shot("3-settings-reading"); v.open(0);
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
        tap(1620, 424); check(v.which == 1 && v.shown().toString().equals(Curve.first(1).toString()), "another curve"); shot("16-brighter");
        android.content.SharedPreferences p = Keeper.prefs(v.getContext());
        tap(1824, 548); check(p.getInt("extra", 0) == 10, "extra dim"); shot("17-extra-dim");
        tap(1700, 60); check(!p.getBoolean("on", true), "the switch");

        tap(440, 60); check(v.page == 1, "Warmth"); Keeper.state = state(2, 32, 32, -1); shot("20-warmth-night");
        was = v.shown().toString();
        drag(120, 128 + 456 * 0.4f, 120, 128 + 456 * 0.2f); shot("21-warmer");
        check(Math.abs(v.shown().points.get(0)[1] - 20) < 1, "dragged up is warmer"); tap(1200, 60);
        check(v.shown().points.size() == 2, "Remove point"); shot("22-two-points"); tap(900, 500); tap(1200, 60); check(v.shown().toString().equals(was), "Reset curve"); shot("20-warmth-night");
        Keeper.state = state(600, 97, 97, -1); shot("23-warmth-day");
        s = state(2, 32, 32, -1); s.camera = true; s.ownFilter = true; Keeper.state = s; shot("24-camera");
        s = state(2, 32, 32, -1); s.warmth = Double.NaN; s.cameraKnown = false; Keeper.state = s; shot("25-no-camera-service");
        s = state(2, 32, 32, -1); s.warmOn = false; s.warmth = Double.NaN; Keeper.state = s; shot("26-warmth-off");
        tap(1700, 448); check(!p.getBoolean("overPhone", true), "not over CarPlay"); s = state(2, 32, 32, -1); s.phone = true; Keeper.state = s; shot("27-over-the-phone"); tap(1700, 448);

        tap(660, 60); check(v.page == 2, "Dark road"); Keeper.state = state(2, 32, 32, -1); shot("28-dark-road");
        s = state(2, 10, 32, -1); s.road = true; s.key[1] = true; Keeper.state = s; shot("29-dark-road-on");
        s = state(2, 10, 32, -1); s.mod = true; Keeper.state = s; shot("29b-as-mod");
        tap(1824, 286); check(p.getInt("roadLevel", 0) == 12, "dark road brighter");
        tap(882, 60); check(v.page == 3, "Settings"); shot("30-settings");
        s = state(600, 97, 97, -1); s.themeOn = false; s.themeOff = true; Keeper.state = s; shot("31-look-picked");
        tap(1000, 145); check(p.getBoolean("theme", false), "steady look");
        tap(1000, 243); check(p.getBoolean("learn", false), "learn by itself"); tap(1000, 243);
        tap(1824, 355); check(p.getInt("dim", 0) == 90, "longer before dimming");
        tap(1450, 551); check(p.getInt("fade", 1) == 0, "slower fade"); shot("32-settings");
        v.height = 625; shot("33-with-top-bar"); v.height = 720;
        tap(200, 60); check(v.page == 0 && !v.shown().warm, "and back to Brightness");
        p.edit().putInt("which", 0).putBoolean("on", true).commit(); v.which = 0; v.open(0);
        s = state(300, -1, Double.NaN, -1); s.pair = s.guess = true; s.both = 5 << 8 | 5; Keeper.state = s; shot("50-older-day");
        s = state(2, -1, Double.NaN, 42); s.pair = s.guess = true; s.both = 5 << 8 | 5; Keeper.state = s; shot("51-older-bridge"); v.open(2); shot("52-older-road"); v.open(3); shot("53-older-settings"); v.open(1); shot("54-older-warmth"); int was0 = Keeper.warmNight(v.getContext());
        touch(0, 710, 584 - was0 * 4.56f + 20); touch(1, 710, 584 - was0 * 4.56f + 20); check(Keeper.warmNight(v.getContext()) == was0, "taking hold of the night's warmth leaves it there");
        drag(710, 584 - was0 * 4.56f, 710, 584 - 95 * 4.56f); check(Keeper.warmNight(v.getContext()) == 95, "dragged up is warmer"); shot("55-older-warmth-most"); drag(280, 584, 280, 584 - 25 * 4.56f); check(Keeper.warmDay(v.getContext()) == 25 && Keeper.warmNight(v.getContext()) == 95, "the day has its own"); shot("58-older-warmth-day"); drag(1140, 584 - 25 * 4.56f, 1140, 584 - 90 * 4.56f); check(Keeper.warmDay(v.getContext()) == 90, "from either side"); shot("59-older-warmth-day-most"); tap(280, 584);
        s.park = false; drag(710, 200, 710, 500); check(Keeper.warmNight(v.getContext()) == 95, "not while driving"); shot("56-older-warmth-driving"); s.park = true;
        tap(710, 584); check(Keeper.warmNight(v.getContext()) == 0, "a tap sets it"); s.warmOn = false; s.light = 600; shot("57-older-warmth-off"); s.warmOn = true; s.light = 2; v.open(0);
        s.clusterMost = 20; shot("55-older-cluster-off"); s.clusterOn = true; p.edit().putInt("clusterNight", 8).commit(); s.day = true; shot("56-older-cluster");
        float d8 = 584 - 8 / 20f * 456;
        drag(740, d8, 740, 584 - 12 / 20f * 456); check(p.getInt("clusterNight", 0) == 12, "the night's level, dragged"); s.park = false; drag(280, 128, 280, 584 - 17 / 20f * 456); check(p.getInt("clusterDay", 0) == 17, "the day's, while driving too, as the car's slider"); s.park = true;
        s.night = true; s.dimsIn = -1; shot("58-older-night"); s.night = false; p.edit().putBoolean("cluster", true).commit(); tap(1800, 370); check(!p.getBoolean("cluster", true), "its switch"); int d = p.getInt("dim", 0); tap(1824, 470); check(p.getInt("dim", 0) > d, "a longer wait");
        s.clusterOn = false; drag(740, 400, 740, 200); check(p.getInt("clusterNight", 0) == 12, "nothing to drag without the switch"); s.clusterOn = true;
        s.on = false; shot("54-older-off");
        p.edit().putString("hint", "0:2:55").commit(); Keeper.state = state(2, 55, 55, -1); shot("40-learned");
        s = state(2, 55, 55, -1); s.park = false; Keeper.state = s; shot("41-learned-driving"); Keeper.state = state(2, 55, 55, -1); shot("40-learned");
        tap(1450, 314); shot("42-kept"); check(Math.abs(v.shown().level(2) - 55) < 0.6 && Keeper.hint(v.getContext()) == null, "Keep it: the curve on the screen moved too");
        System.out.println(bad == 0 ? "screens ok" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
