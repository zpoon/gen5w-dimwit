import com.nemesis.dimwit.core.*;
import java.util.Random;

/** Off-car tests: the sensor's scale, the curve, and drives through bridges, tunnels, trees and dusk. */
public class CoreTest {
    static int bad;
    static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }

    static final Curve C = Curve.first(0);

    /** a drive, a reading every half second */
    static class Drive {
        final Steady s = new Steady();
        long t = 1000;
        double least = 999, most = 0;
        int turns; double was = Double.NaN; int way;
        double go(double seconds, double light, boolean parked) {
            for (int i = 0; i < seconds * 2; i++) {
                double v = s.tick(t, C.level(light), parked);
                t += 500;
                if (Double.isNaN(v)) continue;
                least = Math.min(least, v); most = Math.max(most, v);
                if (!Double.isNaN(was) && Math.abs(v - was) > 0.01) { int w = v > was ? 1 : -1; if (way != 0 && w != way) turns++; way = w; }
                was = v;
            }
            return s.out();
        }
        void mark() { least = 999; most = 0; turns = 0; way = 0; }
    }

    static void light() {
        Light g = new Light(null); g.read(40); check(g.of(40) == 40 && g.of(0) == 0, "light: a garage's 40 is 40 from the first reading, not dark");
        Light a = new Light(null);
        for (int r : new int[] { 700, 300, 261, 258 }) a.read(r);
        check(a.of(261) == Light.NIGHT && a.of(296) == 40, "light: a sensor counted from 256");
        Light b = new Light("");
        for (int r : new int[] { 300, 46, 5, 5 }) b.read(r);
        check(b.of(5) == 5 && b.of(300) == 300, "light: a sensor counted from 0");
        Light ev6 = new Light(null); for (int r : new int[] { 0, 3, 3, 3, 337, 658, 0 }) ev6.read(r); check(ev6.of(658) == 658 && ev6.of(3) == 3, "light: a US EV6 (3 in a garage, 658 on a December afternoon)");
        Light none = new Light(null); for (int i = 0; i < 50; i++) none.read(0); check(none.of(300) == 44, "light: only zeros don't choose a scale");
        Light once = new Light(null);
        once.read(400); once.read(0); once.read(400);
        check(once.of(300) == 44, "light: one stray 0 doesn't change the scale");
        check(new Light(b.save()).of(300) == 300 && new Light("x,y").of(300) == 44, "light: the scale is kept, and rubbish is left out");
        b.read(9000);
        check(b.most >= 9000 && b.at(b.most) == 1 && b.at(0) == 0, "light: the picture grows with the sun");
        for (double x = 0; x <= 1; x += 0.1) if (Math.abs(b.at(b.from(x)) - x) > 1e-9) check(false, "light: there and back");
    }

    static void curve() {
        Random r = new Random(4);
        boolean up = true, through = true, order = true;
        for (int n = 0; n < 3000; n++) {
            Curve c = Curve.first(r.nextInt(4));
            for (int k = 0; k < 40; k++) {
                int i = r.nextInt(c.points.size());
                switch (r.nextInt(4)) {
                    case 0: c.add(Math.exp(r.nextDouble() * 9) - 1); break;
                    case 1: c.remove(i); break;
                    default: c.move(i, Math.exp(r.nextDouble() * 11) - 1, r.nextDouble() * 140 - 20);
                }
            }
            double was = 0;
            for (double x = 0; x < 11; x += 0.05) { double v = c.level(Math.exp(x) - 1); if (v < was - 1e-9 || v < (c.warm ? 0 : 1) || v > 100) up = false; was = v; }
            for (double[] p : c.points) if (Math.abs(c.level(p[0]) - (!c.warm && p[0] >= Light.DAY ? Math.max(p[1], Curve.DAY_FLOOR) : p[1])) > 1e-6) through = false;
            for (int i = 1; i < c.points.size(); i++) if (c.points.get(i)[0] <= c.points.get(i - 1)[0] || c.points.get(i)[1] < c.points.get(i - 1)[1]) order = false;
            if (c.points.size() < 2 || c.points.size() > 8) order = false;
            Curve back = Curve.parse(c.toString(), null, c.warm);
            if (back == null || back.points.size() != c.points.size()) { check(false, "curve: saved and read back: " + c); return; }
        }
        check(up, "curve: 3000 curves dragged about: never darker with more light, always 1 to 100");
        check(through, "curve: the line goes through its points");
        check(order, "curve: points keep their order");
        Curve d = Curve.parse("0:1 60000:1", null);
        check(d.level(0) == 1 && d.level(Light.DAY) == Curve.DAY_FLOOR, "curve: never black in daylight");
        for (String s : new String[] { "", "0:30", "0:30 0:40", "0:50 10:40", "0:0 10:40", "a:b c:d", "0:30 5:NaN", "0:1 1:2 2:3 3:4 4:5 5:6 6:7 7:8 8:9" }) if (Curve.parse(s, C) != C) check(false, "curve: not taken: " + s);
    }

    static void drives() {
        Drive d = new Drive();
        double day = d.go(20, 800, false);
        check(Math.abs(day - C.level(800)) < 0.1, "a sunny day: the curve's level (" + Math.round(day) + ")");
        d.mark(); d.go(4, 2, false); d.go(60, 800, false);
        check(d.least > day - 0.1 && d.turns == 0, "a bridge: nothing");
        d.mark(); for (int i = 0; i < 100; i++) { d.go(1.5, 10, false); d.go(1.5, 800, false); }
        check(d.least > day - 0.1 && d.turns == 0, "five minutes of trees: nothing");
        d.go(60, 800, false); d.mark(); d.go(40, 3, false); d.go(30, 800, false);
        check(d.least > day - 0.1, "a 40 s tunnel: nothing");
        d.mark(); double in = d.go(90, 3, false);
        check(in < C.level(3) + 1 && d.turns == 0, "a long tunnel: down once (" + Math.round(in) + ")");
        d.mark(); double back = d.go(8, 800, false);
        check(back > day - 3 && d.turns == 0, "out in the sun: readable again within 8 s (" + Math.round(back) + ")");
        d.mark(); d.go(3, 3, false); d.go(20, 800, false);
        check(d.turns == 0 && d.least >= back - 0.1, "a bridge right after it: nothing");

        d = new Drive(); d.go(30, 800, false); d.mark();
        for (double l = 800; l > 1; l *= 0.997) d.go(1, l, false);
        check(d.turns == 0 && d.go(90, 1, false) < C.level(1) + Steady.BAND + 0.1, "dusk over 40 min: down in one go, never up");
        d.mark(); for (int i = 0; i < 120; i++) { d.go(1, 60, false); d.go(4, 2, false); }
        check(d.turns == 0 && d.most < C.level(5) + 1, "ten minutes of street lamps: nothing");

        d = new Drive(); d.go(30, 800, false); d.mark();
        for (int i = 0; i < 60; i++) { d.go(1, 60, false); d.go(5, 2, false); }
        check(d.s.out() < C.level(5) + 1, "into the dark under street lamps: it still dims (" + Math.round(d.s.out()) + ")");

        d = new Drive(); d.go(30, 800, false);
        double g = d.go(35, 1, true);
        check(g < C.level(1) + 1, "parked in a garage: dim within 35 s, fade and all (" + Math.round(g) + ")");
        check(new Drive().go(2, 800, false) != new Drive().go(2, 800, false), "nothing for the first 3 s");

        // by hand
        d = new Drive(); d.go(30, 800, false); d.s.hold(50, C.level(800)); d.mark();
        for (int i = 0; i < 30; i++) { d.go(20, 800, false); d.go(10, 3, false); d.go(10, 500, false); }
        check(d.least == 50 && d.most == 50 && d.s.held(), "set by hand: stays for 20 min of bridges");
        d.go(100, 1, false);
        check(!d.s.held() && Math.abs(d.s.out() - C.level(1)) <= Steady.BAND, "set by hand: the curve's again once it's really dark");
        d.s.hold(20, C.level(1)); d.go(10, 800, false);
        check(!d.s.held() && d.s.out() > 80, "set by hand at night: bright again in the sun");
        d.s.hold(50, C.level(800)); d.s.release(C.level(800)); d.go(5, 800, false);
        check(d.s.out() > 80, "back to the curve when asked");

        // an evening's random drives: never up and down more often than the wait allows
        Random r = new Random(7);
        boolean calm = true, sane = true;
        for (int n = 0; n < 300; n++) {
            Drive x = new Drive(); x.s.dimMs = 20000 + r.nextInt(5) * 20000;
            x.go(10, 800, false); x.mark();
            double secs = 0;
            while (secs < 1800) { double s = 0.5 + r.nextDouble() * r.nextInt(40); x.go(s, Math.exp(r.nextDouble() * 7) - 1, false); secs += s; }
            if (x.turns > 2 * secs * 1000 / x.s.dimMs + 2) calm = false;
            if (x.least < 1 || x.most > 100) sane = false;
        }
        check(calm && sane, "300 random half hours: at most one dip per wait");
        Drive w = new Drive(); w.go(30, 800, false); w.go(20, 1, false);
        int left = w.s.dimsIn(w.t, false);
        check(left > 25 && left < 50, "says when it will dim (" + left + " s)");
        check(w.s.dimsIn(w.t, false) > 0 && new Steady().dimsIn(0, false) == -1, "and nothing before it knows");
    }

    static void lessons() {
        Random r = new Random(9);
        boolean through = true, order = true, back = true; double worst = 0;
        for (int n = 0; n < 5000; n++) {
            Curve c = Curve.first(r.nextInt(4));
            for (int k = 0; k < 12; k++) {
                double l = Math.exp(r.nextDouble() * 9) - 1, v = 1 + r.nextDouble() * 99;
                c.teach(l, v);
                if (!c.warm && l >= Light.DAY) v = Math.max(v, Curve.DAY_FLOOR);
                if (Math.abs(c.level(l) - v) > 0.01) through = false;
                for (int i = 1; i < c.points.size(); i++) if (c.points.get(i)[0] <= c.points.get(i - 1)[0] || c.points.get(i)[1] < c.points.get(i - 1)[1]) order = false;
                if (c.points.size() > Curve.MOST) order = false;
                if (Curve.parse(c.toString(), null, c.warm) == null) back = false;
            }
        }
        check(through, "learning: the curve goes through what was set");
        check(order && back, "learning: 60,000 lessons: still a curve, points in order, can be saved");
        Curve c = Curve.first(0); double far = c.level(800), dark = c.level(2);
        c.teach(2, 20);
        check(Math.abs(c.level(800) - far) < 1 && c.level(2) < dark - 5, "learning: a night level leaves the day alone");

        Lesson a = new Lesson(); double[] got = null;
        for (int t = 0; t < 90; t++) { a.light(t * 1000, 100 + t % 7); if (t == 20) a.set(20000, 44); double[] g = a.tick(t * 1000); if (g != null) got = g; }
        check(got != null && got[1] == 44 && Math.abs(got[0] - 103) < 4, "a level left alone in steady light: learned once");
        a = new Lesson(); got = null;
        for (int t = 0; t < 90; t++) { a.light(t * 1000, t < 30 ? 2 : 800); if (t == 20) a.set(20000, 44); double[] g = a.tick(t * 1000); if (g != null) got = g; }
        check(got == null, "set while the light changed: nothing");
        a = new Lesson(); got = null;
        for (int t = 0; t < 45; t++) { a.light(t * 1000, 100); if (t == 10 || t == 18 || t == 25) a.set(t * 1000, 40 + t); double[] g = a.tick(t * 1000); if (g != null) got = g; }
        check(got == null, "still being adjusted: not yet");
    }

    /** what a pixel becomes under the tint */
    static double under(int argb, int shift, double in) { double a = (argb >>> 24) / 255.0; return in * (1 - a) + (argb >> shift & 255) * a; }

    static void shade() {
        check(Shade.argb(0, 0) == 0, "tint: none, nothing drawn");
        boolean ok = true; double was = 256;
        for (int w = 0; w <= 100; w += 5) for (int d = 0; d <= 50; d += 10) {
            int c = Shade.argb(w, d);
            double r = under(c, 16, 255), g = under(c, 8, 255), b = under(c, 0, 255);
            if (r < g - 1.5 || g < b - 1.5 || b < 255 * 0.5 * (1 - d / 100.0) - 2 || under(c, 16, 0) > 70 || (c >>> 24) > 192) ok = false;
        }
        for (int w = 0; w <= 100; w += 5) { double b = under(Shade.argb(w, 0), 0, 255); if (b > was + 0.6) ok = false; was = b; }
        check(ok, "tint: red over green over blue, blue less the warmer, never more than three quarters of the light gone");
        int full = Shade.argb(100, 0);
        check(Math.abs(under(full, 0, 255) - 127.5) < 2, "tint: half the blue left at full warmth (white is " + Math.round(under(full, 16, 255)) + "," + Math.round(under(full, 8, 255)) + "," + Math.round(under(full, 0, 255)) + ")");
        int dim = Shade.argb(0, 50);
        check((dim & 0xFFFFFF) == 0 && Math.abs((dim >>> 24) - 128) < 2, "tint: extra dimming is plain black");
        check(Shade.over(full, 0) == full && Shade.over(0, 0.6) == 153 << 24 && Math.abs(under(Shade.over(full, 0.5), 0, 255) - under(full, 0, 255) / 2) < 2, "tint: the veil over it halves what's left");
        check(Shade.dark(0) == 1 && Shade.dark(2) == 1 && Shade.dark(12) < 1e-9 && Shade.dark(5) > 0.3 && Shade.dark(46) == 0, "extra dimming only in the dark");
    }

    public static void main(String[] a) {
        light(); curve(); lessons(); shade(); drives();
        System.out.println(bad == 0 ? "all passed" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
