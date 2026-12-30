package com.nemesis.dimwit;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.nemesis.dimwit.core.Curve;
import com.nemesis.dimwit.core.Lesson;
import com.nemesis.dimwit.core.Light;
import com.nemesis.dimwit.core.Shade;
import com.nemesis.dimwit.core.Steady;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.util.Locale;

/**
 * Keeps the screen's brightness: reads the light sensor, asks Steady, and sets the level. Everything runs on one thread
 * of its own. The screen is only taken once there's a reading, and what the car had is on storage before that
 * ("taken"), so it can always be put back (release, Restore).
 */
public final class Keeper extends Service {
    static final String TAG = "Dimwit", TAKEN = "taken", RELEASED = "released", LOG = "light.csv", LOG_OLD = "light.1.csv";
    static final String SENSOR = "com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT";
    /** the car's display settings (and ccNC) keep the owner's choices in these, one of each per driver profile */
    static final String[] AUTO_KEYS = { "setting_option_information", "setting_option_information_dr1", "setting_option_information_dr2" };
    static final String[] LEVEL_KEYS = { "manual_bright", "manual_bright_dr1", "manual_bright_dr2", "user_bright", "user_bright_dr1", "user_bright_dr2" };
    static final int BINS = 48;

    /** for the screen (Panel): what is going on */
    static final class State {
        boolean on, supported = true, running;
        int raw = -1, level = -1, least = 1, dimsIn = -1;
        double light = Double.NaN, wanted = Double.NaN, target = Double.NaN;
        boolean held, carAuto;    // carAuto: the owner turned the car's own back on
        boolean warmOn, themeOn, themeOff, night, camera, phone, ownFilter, cameraKnown = true;   // themeOff: the owner chose a look in the car's settings
        boolean turning, clusterOn; int clusterMost = -1;     // the instrument cluster's highest light level, -1: not for apps on this car
        String slider = "", brights = "";       // the car's brightness setting that moved last; all of them
        boolean pair, guess; int both = -1;     // pair: a car with only a day and a night brightness, both: those; guess: no light readings, its day or night instead
        boolean road, mod; boolean[] key = new boolean[2];     // road: dark road mode; key: which star keys are ours
        double warmth = Double.NaN, warmthWanted = Double.NaN; int tint;
        Boolean park, day;
        String trouble;
        Light scale = new Light(null);
        float[] been = new float[BINS];
    }
    static volatile State state = new State();
    static volatile Keeper running;
    static volatile boolean open;            // the app's screen is up: state twice a second

    static void open(boolean o) { open = o; Keeper k = running; if (o && k != null) k.soon(); }

    /** nothing is switched on: a look every few seconds. Off: the car is off and its screen too, so nothing at all is asked of it */
    private static final int IDLE_MS = 5000;
    private volatile boolean idle, dark;     // dark: the head unit's screen is off
    private boolean off;

    private void soon() { h.removeCallbacks(tick); h.post(tick); }

    private HandlerThread thread;
    private Handler h;
    private Screen screen;
    private final Slider slider = new Slider();
    private Light light;
    private Steady steady = new Steady();
    // the warmth (as how cool: 100 untouched), the extra dimming (100: none) and the light or dark look (100 day, 0 night) wait the same way
    private Steady cool = new Steady(), clear = new Steady(), look = new Steady();
    private Curve warm = Curve.first(Curve.WARM);
    private Tint tint;
    private Cameras cameras;
    private int[] had = { 0, -1, -1, -1 };        // what the car had, as in "taken" (Restore.was)
    private int lookSet = -1;
    private boolean night, ownFilter, cameraKnown = true;
    private long cameraTry, lookAt;
    private final Lesson lesson = new Lesson();
    private volatile boolean road;
    private volatile double lately = Double.NaN;
    private long lightSince = -1;
    private boolean pair;                     // a car with only a day and a night brightness (Screen.pair): held in one or the other
    private double light1 = Double.NaN;       // the light we go by now
    private long since = -1;
    private boolean lit;                      // the sensor has said something else than 0, ever
    private Curve curve = Curve.first(0);
    private static final int MISSED = 5;
    private int raw = -1, sent = -1, took, unanswered;
    private long askedAt = -10000;
    private long tookAt, tryUntil, lastLog, lastSlow, lastBin, sentAt;
    private double tryLevel;
    private boolean tryWarm;
    private Boolean park, day;
    private int[] autoKeys, levelKeys;
    private final float[] been = new float[BINS];
    private String logged = "";
    private boolean fighting, dead;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("settings", MODE_PRIVATE); }

    static void start(Context c) { c.startService(new Intent(c, Keeper.class)); }

    static Curve curve(Context c, int i) { return Curve.parse(prefs(c).getString("curve" + i, ""), Curve.first(i)); }

    public static final class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { start(c); }
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    private final BroadcastReceiver sensor = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (SENSOR.equals(i.getAction())) { int v = i.getIntExtra("VALUE", -1); if (Light.valid(v)) { raw = v; light.read(v); unanswered = 0; } }
            else if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) dark = true;
            else { dark = false; sent = -1; if (off) soon(); }   // the screen came on: say the level again
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        new File(getFilesDir(), RELEASED).delete();
        if (new File(getFilesDir(), TAKEN).exists()) had = Restore.was(line(new File(getFilesDir(), TAKEN)));
        tint = new Tint(this);
        cameras = new Cameras(this, new Runnable() { @Override public void run() { cover(); } });
        light = new Light(prefs(this).getString("scale", null));
        lit = prefs(this).getBoolean("lit", false);
        String[] b = prefs(this).getString("been", "").split(",");
        if (b.length == BINS) for (int i = 0; i < BINS; i++) try { been[i] = Float.parseFloat(b[i]); } catch (NumberFormatException e) { }
        thread = new HandlerThread("dimwit");
        thread.start();
        h = new Handler(thread.getLooper());
        IntentFilter f = new IntentFilter(SENSOR);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(sensor, f, null, h);
        h.post(new Runnable() { @Override public void run() {
            screen = new Screen(Keeper.this);
            Keys.who();
            if (!Keys.mod) Keys.keep();
            autoKeys = read(AUTO_KEYS); levelKeys = read(LEVEL_KEYS);
            settings();
            screen.ask();
            tick.run();
        } });
    }

    @Override public void onDestroy() {
        running = null; dead = true;
        try { unregisterReceiver(sensor); } catch (RuntimeException e) { }
        tint.remove();
        thread.quit();
        super.onDestroy();
    }

    // ---- what the owner set, in the app -------------------------------------------------------------

    /** something changed in the app: read it again and go by it now */
    static void changed() {
        final Keeper k = running;
        if (k != null) k.h.post(new Runnable() { @Override public void run() { k.settings(); k.steady.release(k.wanted());
            if (!Double.isNaN(k.light1)) {
                double l = k.light1;
                k.cool.release(k.coolness(l)); k.clear.release(k.clearness(l));
            }
            if (k.idle) k.soon();
        } });
    }

    /** shows a level for a moment, while a point is dragged */
    static void show(double level, boolean warm) { show(level, warm, 1500); }

    static void show(final double level, final boolean warm, final long ms) {
        final Keeper k = running;
        if (k != null) k.h.post(new Runnable() { @Override public void run() {
            if (!prefs(k).getBoolean(warm ? "warm" : "on", false)) return;
            k.tryWarm = warm; k.tryLevel = level; k.tryUntil = SystemClock.elapsedRealtime() + ms;
        } });
    }

    /** dark road mode on, off, or the other way (null); what to say about it */
    static String road(Context c, Boolean want) {
        final Keeper k = running;
        if (k == null) { start(c); return "Dimwit is starting. Press again in a moment."; }
        boolean on = want == null ? !k.road : want;
        if (on && Double.isNaN(k.lately)) return "Dimwit has no light reading yet";
        if (on && k.lately >= Light.DAY) return "Dark road is for when it's dark";
        k.road = on;
        k.h.removeCallbacks(k.tick); k.h.post(k.tick);
        return on ? "Dark road on" : "Dark road off";
    }

    /** what the owner's own level taught, waiting for a yes: {curve, light, level}; null none */
    static double[] hint(Context c) {
        try {
            String[] x = prefs(c).getString("hint", "").split(":");
            return new double[] { Integer.parseInt(x[0]), Double.parseDouble(x[1]), Double.parseDouble(x[2]) };
        } catch (RuntimeException e) { return null; }
    }

    static void answer(Context c, boolean yes) {
        double[] t = hint(c);
        SharedPreferences.Editor e = prefs(c).edit().remove("hint");
        if (yes && t != null) e.putString("curve" + (int) t[0], taught(c, t));
        e.commit();
        if (yes) changed();
    }

    private static String taught(Context c, double[] t) { Curve v = curve(c, (int) t[0]); v.teach(t[1], t[2]); return v.toString(); }

    private void learn(SharedPreferences p, long now) {
        if (!steady.held() || road) { lesson.drop(); return; }
        double[] t = lesson.tick(now);
        if (t == null || Math.abs(curve.level(t[0]) - t[1]) < 3) return;
        int w = Math.max(0, Math.min(2, p.getInt("which", 0)));
        p.edit().putString("hint", String.format(Locale.US, "%d:%.1f:%.0f", w, t[0], t[1])).commit();
        if (p.getBoolean("learn", false)) answer(this, true);
    }

    private void settings() {
        SharedPreferences p = prefs(this);
        curve = curve(this, Math.max(0, Math.min(2, p.getInt("which", 0))));
        warm = curve(this, Curve.WARM);
        pace(p, steady); pace(p, cool); pace(p, clear); pace(p, look);
        fighting = false; took = 0;
        if (!p.getBoolean("on", false)) { autoKeys = read(AUTO_KEYS); levelKeys = read(LEVEL_KEYS); }   // what it is before we begin isn't a change
    }

    /** the owner's waits and fade */
    private static Steady pace(SharedPreferences p, Steady s) {
        s.dimMs = Math.max(10, Math.min(300, p.getInt("dim", 60))) * 1000L;
        s.brightMs = Math.max(1, Math.min(15, p.getInt("bright", 3))) * 1000L;
        int fade = p.getInt("fade", 1);       // 3, off, is only for the older cars' change to night (off())
        s.fade = Steady.FADES[fade < 0 || fade > 2 ? 1 : fade];
        return s;
    }

    private double wanted() { return Double.isNaN(light1) ? Double.NaN : curve.level(light1); }

    // ---- once a second, four times while the screen changes ---------------------------------------------

    private final Runnable tick = new Runnable() { @Override public void run() {
        if (dead) return;
        long wait = 1000;
        try { wait = step(); } catch (Throwable t) { Log.w(TAG, "step", t); state.trouble = Screen.root(t); }
        h.postDelayed(this, wait);
    } };

    private long step() {
        long now = SystemClock.elapsedRealtime();
        // parked and switched off: the head unit stays up a few minutes, and nobody sees its screen. Not while it's only
        // the screen that is off: the instrument cluster can go by ours
        if (dark && !open && Boolean.FALSE.equals(Screen.ignition())) { off = true; return IDLE_MS; }
        if (off) {     // back: the light first, the last reading can be hours old
            off = false; lastSlow = 0; askedAt = now; screen.ask();
            return 300;
        }
        SharedPreferences p = prefs(this);
        boolean on = p.getBoolean("on", false);
        if (now - lastSlow >= 2000 || lastSlow == 0) {
            lastSlow = now;
            park = Screen.park(); day = screen.day();
            // The car tells its reading when asked, and hardly ever by itself: an EV6 that was asked once stayed at a garage's light, then at
            // the afternoon's, for a whole drive (its log, 2026-12-29). Often while something here goes by it, else now and then, for the star key and the log
            boolean used = !pair && (on || road || open || p.getBoolean("warm", false) || p.getInt("extra", 0) > 0 || p.getBoolean("theme", false));
            if (raw < 0 || used || now - askedAt >= 10000) { askedAt = now; if (unanswered < 1000) unanswered++; screen.ask(); }
            if (on || road) on = (pair || owner(p)) && on;
            if (!Keys.known) Keys.who();
            if (now / 10000 != (now - 2000) / 10000) ownFilter = screen.ownFilter();
        }
        boolean modern = screen.supported();
        int both = modern ? -1 : screen.pair();
        pair = both >= 0;
        boolean supported = modern || pair;
        if (since < 0) since = now;
        double l = Double.NaN, want = Double.NaN;
        // A car that never tells of its light sensor, or only ever said 0 (a US 2023 Ioniq 5 at night: dark, or nothing?): its own
        // day or night, as two amounts of light. A 0 is believed once there has been anything else, or it would be night all day
        if (raw > 0 && !lit) { lit = true; p.edit().putBoolean("lit", true).commit(); }
        boolean silent = raw >= 0 && unanswered > MISSED;       // an old reading is worse than none: by the car's own day or night then
        boolean real = !silent && (raw > 0 || raw == 0 && lit);
        boolean guess = !real && day != null && (pair || silent && lit || now - since > 60000);
        light1 = real ? light.of(raw) : guess ? day ? 300 : 2 : Double.NaN;
        if (!Double.isNaN(light1)) {
            l = light1;
            lesson.light(now, l);
            lately = lesson.lately(now, 10000);
            if (l < Light.DAY) lightSince = -1; else if (lightSince < 0) lightSince = now;
            if (road && lightSince >= 0 && now - lightSince >= 8000) { road = false; Keys.toast(this, "Dark road off: it's light"); }
            want = curve.level(l);
            if (now - lastBin >= 1000) {
                lastBin = now;
                int bin = (int) Math.min(BINS - 1, light.at(l) * BINS);
                for (int i = 0; i < BINS; i++) been[i] *= 0.9998f;   // about the last hour and a half
                been[bin] += 1;
            }
        }
        long next = 1000;
        String trouble = null;
        if (on && !pair) learn(p, now);
        boolean ours = on || road;
        if (!ours || !supported || pair) {   // pair: extras() holds the look, and the brightness with it
            if (had[0] != 0) release();
            steady = new Steady(); settings();
            if (!supported) trouble = Screen.error != null ? Screen.error : "This head unit doesn't set its screen by the light sensor";
        } else if (new File(getFilesDir(), RELEASED).exists()) {
            trouble = "Being removed";
        } else if (Double.isNaN(l)) {
            trouble = "Waiting for the light sensor";
        } else {
            if (Double.isNaN(steady.out())) steady.begin(beginAt(want));
            double out = steady.tick(now, want, Boolean.TRUE.equals(park));
            boolean trying = now < tryUntil && !tryWarm;
            if (road) out = Math.max(5, Math.min(40, p.getInt("roadLevel", 10)));
            if (trying) out = tryLevel;
            if (!Double.isNaN(out) && take(now)) {
                int v = Math.max(screen.least(), Math.min(100, (int) Math.round(out)));
                if (v != sent && screen.level(v)) { sent = v; sentAt = now; }
                if (trying || !road && Math.abs(steady.out() - steady.target()) > 0.5) next = 250;
            }
            if (fighting) trouble = "Something else keeps setting the screen";
            else if (sent < 0 && Screen.error != null && !Double.isNaN(out)) trouble = Screen.error;
        }
        State s = new State();
        if (extras(p, now, l, s)) next = 250;
        log(now, l, want, ours, s);
        s.running = true; s.on = on; s.supported = supported; s.pair = pair; s.guess = guess; s.both = both; s.raw = raw; s.light = l; s.wanted = want;
        s.level = ours ? sent : -1; s.road = road; s.mod = Keys.mod; s.key = new boolean[] { Keys.ours(0), Keys.ours(1) }; s.least = screen.least(); s.target = steady.target(); s.held = steady.held();
        s.dimsIn = on ? (pair ? look : steady).dimsIn(now, Boolean.TRUE.equals(park)) : -1;
        s.carAuto = p.getBoolean("carAuto", false); s.park = park; s.day = day;  s.trouble = trouble;
        if (open) openAt = now;
        if (pair && openAt >= 0 && now - openAt < 600000) watch(now);
        s.slider = slider.moved(); s.brights = slider.all();
        s.scale = new Light(light.save()); s.been = been.clone();
        state = s;
        idle = !on && !road && !s.warmOn && extra == 0 && !s.themeOn && s.tint == 0 && had[0] == 0 && had[2] < 0 && had[3] < 1 && next == 1000;
        return open ? Math.min(next, 500) : idle ? IDLE_MS : next;
    }

    static final String SLIDER = "slider.csv";

    private long openAt = -1;

    /** while the app is open and ten minutes after, for a visit to the car's Display settings: what moved, and whether it was day or night */
    private void watch(long now) {
        String s = slider.look(getContentResolver(), screen);
        if (s == null) return;
        File f = new File(getFilesDir(), SLIDER);
        if (f.length() > 100000) return;
        try { FileOutputStream o = new FileOutputStream(f, true); try { o.write((now / 1000 + "," + (day == null ? "" : day ? "day" : "night") + "," + screen.look() + "," + s + "\n").getBytes("UTF-8")); } finally { o.close(); } }
        catch (Exception e) { Log.w(TAG, "slider", e); }
    }

    private double beginAt(double want) {
        int v = screen.level(); return v > 0 && screen.mode() == Screen.HAND ? v : want;
    }

    /** the screen is ours to set: what the car had is kept first. False while it can't be, or something else keeps taking it */
    private boolean take(long now) {
        int m = screen.mode();
        if (m == Screen.HAND && had[0] != 0) return !fighting;
        if (fighting) return false;
        if (had[0] == 0 && !note(m == Screen.HAND ? Screen.HAND : Screen.AUTO, m == Screen.HAND ? screen.level() : -1, had[2])) return false;
        if (!owner(prefs(this))) return false;   // the owner's doing, seen here before the next look at their settings
        // back on automatic without the owner's switch having moved: ours again, but not over and over
        if (now - tookAt > 60000) took = 0;
        tookAt = now;
        if (++took > 5) { fighting = true; Log.w(TAG, "the car's own keeps coming back: left alone"); return false; }
        sent = -1;
        return m == Screen.HAND || screen.mode(Screen.HAND);
    }

    /** the screen back to the car, as it had it */
    private void release() {
        boolean ok = true;
        if (had[0] == Screen.PAIR) ok = screen.pair(had[1]);   // only 0.1.0-beta.11 and 12 took these
        else {
            if (had[0] == Screen.HAND && had[1] > 0) ok = screen.level(had[1]);
            ok &= screen.mode(had[0]);
        }
        if (ok) note(0, -1, had[2]);
        sent = -1;
    }

    /** the owner moved the car's own brightness (its display settings, or ccNC's): theirs wins. False: they turned the car's automatic on */
    private boolean owner(SharedPreferences p) {
        int[] a = read(AUTO_KEYS), l = read(LEVEL_KEYS);
        int[] a0 = autoKeys, l0 = levelKeys;
        autoKeys = a; levelKeys = l;
        // the plain key follows the driver profile in use, so a change of driver would look like a tap: only where there are no profiles
        boolean each = a[1] >= 0 || a[2] >= 0;
        for (int i = each ? 1 : 0; i < a.length; i++) if (a[i] != a0[i] && a[i] == Screen.AUTO) {
            if (p.getBoolean("on", false)) p.edit().putBoolean("on", false).putBoolean("carAuto", true).commit();
            road = false;
            if (screen.mode(Screen.AUTO)) note(0, -1, had[2]);   // we may just have taken it; if this fails, the next step's release does it
            sent = -1;
            return false;
        }
        // the car may note the levels we set there too: those aren't the owner's
        boolean ours = SystemClock.elapsedRealtime() - sentAt < 5000;
        for (int i = 0; i < l.length; i++) if (l[i] != l0[i] && l[i] >= 1 && l[i] <= 100 && !(ours && Math.abs(l[i] - sent) <= 8) && l[i] != sent && !Double.isNaN(wanted())) {
            sent = l[i];
            road = false;
            if (p.getBoolean("on", false)) { steady.hold(l[i], wanted()); lesson.set(SystemClock.elapsedRealtime(), l[i]); }
            else { note(0, -1, had[2]); return false; }   // only dark road was ours: their level stays
        }
        return true;
    }

    /** what the car had, on storage before anything is changed; the file goes when nothing is ours */
    private boolean note(int mode, int level, int dim) { return note(mode, level, dim, had[3]); }

    private boolean note(int mode, int level, int dim, int cluster) {
        File f = new File(getFilesDir(), TAKEN);
        if (mode == 0 && dim < 0 && cluster < 0 ? f.exists() && !f.delete() : !write(f, mode + "," + level + "," + dim + (cluster < 0 ? "" : "," + cluster))) return false;
        had = new int[] { mode, level, dim, cluster };
        return true;
    }

    // ---- the tint, and the light or dark look -----------------------------------------------------------

    /** how warm at night (0 to 100) on a car that only says day or night; at first what the curve had there */
    static int warmNight(Context c) {
        int v = prefs(c).getInt("warmNight", -1);
        return v >= 0 ? Math.min(100, v) : (int) Math.round((100 - curve(c, Curve.WARM).level(0)) / 5) * 5;
    }

    /** and by day: untouched, unless the owner wants it */
    static int warmDay(Context c) { return Math.max(0, Math.min(100, prefs(c).getInt("warmDay", 0))); }

    /** how cool the picture is to be in this light */
    private double coolness(double l) {
        return !pair ? warm.level(l) : Double.isNaN(l) ? 100 : 100 - (l > (Light.NIGHT + Light.DAY) / 2.0 ? warmDay(this) : warmNight(this));
    }

    private double clearness(double l) { return 100 - extra * Shade.dark(l); }
    private int extra;

    /** true while something fades */
    private boolean extras(SharedPreferences p, long now, double l, State s) {
        boolean warmOn = p.getBoolean("warm", false), parked = Boolean.TRUE.equals(park), on = p.getBoolean("on", false),
            // with Steady brightness unless the owner says otherwise: on Nick's car a look that flips takes the brightness with it (2026-12-29)
            themeOn = p.getBoolean("theme", on && screen.supported()) || pair && (on || road);
        extra = Math.max(0, Math.min(50, p.getInt("extra", 0)));
        boolean gone = new File(getFilesDir(), RELEASED).exists(), fading = false;
        int argb = 0;
        if (Double.isNaN(l) || gone || !warmOn && extra == 0 && !road && !(pair && themeOn)) {
            cool = pace(p, new Steady()); clear = pace(p, new Steady());
        } else {
            cool.begin(100); clear.begin(100);
            double c = cool.tick(now, warmOn ? coolness(l) : 100, parked), d = clear.tick(now, clearness(l), parked);
            if (Double.isNaN(c)) c = 100;
            if (Double.isNaN(d)) d = 100;
            if (now < tryUntil && tryWarm) c = tryLevel;
            // known to the camera service first: a tint that couldn't make way for the camera isn't shown at all
            if (now >= cameraTry) { cameraKnown = cameras.known(); cameraTry = cameraKnown ? Long.MAX_VALUE : now + 10000; }
            if (cameraKnown) {
                cameras.look();
                overPhone = p.getBoolean("overPhone", true);
                cover();
                argb = road ? Shade.argb(p.getInt("roadWarm", 80), p.getInt("roadExtra", 20)) : Shade.argb(warmOn ? 100 - c : 0, 100 - d);
                fading = now < tryUntil && tryWarm || Math.abs(cool.out() - cool.target()) > 0.5 || Math.abs(clear.out() - clear.target()) > 0.5;
            }
            s.warmth = warmOn && cameraKnown ? 100 - c : Double.NaN;
            s.camera = cameraKnown && cameras.showing(); s.phone = cameraKnown && cameras.phone();
        }
        tint.color(argb);
        s.tint = tint.shown();
        if (!Double.isNaN(l)) s.warmthWanted = 100 - coolness(l);
        s.warmOn = warmOn; s.themeOn = themeOn; s.themeOff = p.getBoolean("themeOff", false); s.ownFilter = ownFilter; s.cameraKnown = cameraKnown;

        if (!themeOn || gone) {
            if (had[2] >= 0 && !gone && screen.look(had[2])) note(had[0], had[1], -1);
            look = pace(p, new Steady()); lookSet = -1;
            if (turnAt >= 0) { turnAt = -1; tint.veil(0, 0); }
            tint.ready(false);
        } else if (!Double.isNaN(l)) {
            if (l <= Light.NIGHT) night = true; else if (l >= Light.DAY || Double.isNaN(look.target())) night = l < Light.DAY && l <= (Light.NIGHT + Light.DAY) / 2.0;
            look.tick(now, night ? 0 : 100, parked);
            if (pair && road) look(p, now, 2);
            else if (!Double.isNaN(look.target())) look(p, now, look.target() < 50 ? 2 : 1);
        }
        if (cluster(p, now, gone)) fading = true;
        s.clusterMost = most; s.clusterOn = p.getBoolean("cluster", false);
        s.night = lookSet == 2; s.turning = turnAt >= 0;
        return fading || turnAt >= 0;
    }
    private volatile boolean overPhone = true;

    // The instrument cluster jumps by itself, and nothing holds it. But at its highest level its night is nearly its day (Nick's car,
    // 2026-12-29). So while day is held its level is high, and once it's really night it steps down to the owner's for the night.
    // On his car this is also the car's one brightness slider (Display settings), for the center screen too: day and night are the
    // same slider with night some way below. So these are two places for it, "clusterDay" and "clusterNight"; what it was goes back.
    private int most = -1, clusterSent = -1, clusterSeen = -1;
    private long clusterAt, clusterOdd = -1, clusterFlip = -100000;   // ours sent, another level first seen, the car went to day or night
    private Boolean clusterDay;

    /** true while it steps down */
    private boolean cluster(SharedPreferences p, long now, boolean gone) {
        if (!pair || gone) return false;
        if (most < 0) most = screen.clusterMost();
        boolean on = p.getBoolean("cluster", false) && p.getBoolean("on", false) && most > 0;
        if (!on) {
            if (had[3] >= 1 && screen.cluster(had[3])) note(had[0], had[1], had[2], -1);
            clusterSent = clusterSeen = -1; clusterOdd = -1;
            return false;
        }
        int is = screen.cluster();
        if (is < 0) return false;
        if (had[3] < 1) {     // their level, before anything is changed
            if (!note(had[0], had[1], had[2], is)) return false;
            if (!p.contains("clusterNight")) p.edit().putInt("clusterNight", is).commit();
        }
        int bright = Math.max(1, Math.min(most, p.getInt("clusterDay", most))), mine = Math.max(1, Math.min(most, p.getInt("clusterNight", had[3])));
        if (day != null && !day.equals(clusterDay)) { if (clusterDay != null) clusterFlip = now; clusterDay = day; }
        // Another level than ours, for 3 s: the owner's. Not one the car made of ours (one off, right after), nor one that came
        // with its own change to day or night, if it keeps a level for each: then ours is sent again
        if (clusterSeen < 0 || is == clusterSent || is == clusterSeen) { clusterSeen = is; clusterOdd = -1; }
        else if (clusterOdd < 0) clusterOdd = now;
        else if (now - clusterOdd >= 3000 && now - clusterAt >= 3000) {
            boolean ours = clusterOdd - clusterAt < 3000 && Math.abs(is - clusterSent) == 1;
            if (!ours) {
                if (Math.abs(clusterOdd - clusterFlip) >= 5000) {
                    boolean night = lookSet == 2;      // the owner's own hand on the slider: for the one it's in now
                    if (night) mine = is; else bright = is;
                    p.edit().putInt(night ? "clusterNight" : "clusterDay", is).commit();
                }
                clusterSent = is;
            }
            clusterSeen = is; clusterOdd = -1;
        }
        if (lookSet < 1) return false;
        boolean dark = lookSet == 2 || turnAt >= 0;
        int goal = dark ? mine : bright, from = clusterSent > 0 ? clusterSent : is;
        if (goal == from) { clusterSent = from; return false; }
        if (goal < from && !off(p)) {
            long each = DOWN[Math.max(0, Math.min(2, p.getInt("fade", 1)))] / Math.max(1, Math.abs(bright - mine));
            if (now - clusterAt < each) return true;
            goal = from - 1;
        }
        if (screen.cluster(goal)) { clusterSent = goal; clusterAt = now; }
        return dark && goal != mine;
    }

    /**
     * How dark the veil has to be for day under it to look as bright as night, by where the car's slider is at night. Measured on
     * Nick's car (videos, 2026-12-29): 0.73 at 14, 0.45 at 20. In between and below a straight line, which is a guess
     */
    static double veil(int slider) { return slider < 1 ? 0.71 : Math.max(0.35, Math.min(0.9, 0.73 - (slider - 14) * 0.28 / 6)); }

    private double veil(SharedPreferences p) {
        if (most < 1) return veil(-1);      // no slider on this car, or not for apps
        return veil(p.getBoolean("cluster", false) && had[3] >= 1 ? Math.min(most, p.getInt("clusterNight", had[3])) : screen.cluster());
    }

    private static final long[] DOWN = { 12000, 6000, 3000 };
    private static final long LIFT = 1800;
    // From the frame the veil comes or goes with, until it is seen, the car has some 16 ms more than it needs to change its light, more
    // or less (videos of Nick's car, 2026-12-29). Well to the dark side: a flash was seen with 24 ms into the day. A blink is what's left
    private static final int BEFORE_NIGHT = 0, BEFORE_DAY = 55, WINDOW = 250;
    private long turnAt = -1;            // when the car is to switch to night, under the veil

    /**
     * On a car with only a day and a night brightness the change is a jump. So it's hidden: into the night the picture darkens to about
     * where night will be, and the car switches as the veil goes; into the day the veil is there first, and then lifts. On Nick's car (a video,
     * 2026-12-29) the car's light changed 0.1 s before a veil put on in the same go was seen.
     */
    private boolean turn(SharedPreferences p, long now, int v) {
        if (v == 1) {
            if (turnAt >= 0) { turnAt = -1; tint.veil(0, LIFT / 2); }      // light again before it was night
            if (screen.look() == 1) return false;
            if (!off(p)) pause(tint.veilWithFrame(veil(p)) ? BEFORE_DAY : WINDOW);
            return true;
        }
        if (screen.look() == 2) return false;
        if (off(p)) return true;
        if (turnAt < 0) {
            long down = DOWN[Math.max(0, Math.min(2, p.getInt("fade", 1)))];
            tint.veil(veil(p), down); turnAt = now + down;
        }
        if (now < turnAt) return false;
        turnAt = -1;
        return true;
    }

    /** no fade: one clean change, after the wait. As it comes: the veil can't be timed to the car well enough to never show (Nick, 2026-12-29) */
    private static boolean off(SharedPreferences p) { return p.getInt("fade", 3) == 3; }

    private static void pause(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { } }

    private void look(SharedPreferences p, long now, int v) {
        int is = screen.look();
        if (is < 0) return;
        if (had[2] < 0 && !note(had[0], had[1], is)) return;
        // Changed by somebody else: the owner, in the car's settings, and then theirs stays. Not in the first minute and a half, when the car sets its own again
        if (lookSet > 0 && is != lookSet && now > 90000 && now - lookAt > 5000) {
            boolean was = p.getBoolean("on", false);
            SharedPreferences.Editor e = p.edit().putBoolean("theme", false).putBoolean("themeOff", true);
            if (pair) e.putBoolean("on", false).putBoolean("carAuto", was);
            e.commit();
            road = false;
            note(had[0], had[1], -1);
            lookSet = -1;
            return;
        }
        // softly only from one we set to the other, and where the tint can make way for a camera
        boolean soft = pair && !road && lookSet > 0 && cameraKnown && (is == 1 || is == 2);
        if (!soft && turnAt >= 0) { turnAt = -1; tint.veil(0, 0); }
        tint.ready(soft && v == 2 && (is == 1 || Boolean.TRUE.equals(day)) || soft && v == 1 && is == 2);
        if (soft && (is != v || turnAt >= 0)) {
            if (!turn(p, now, v)) return;
            // into the night the veil goes in the same moment: day under it was as dark as night is, and both together are black
            if (v == 2 && !off(p)) { tint.veilWithFrame(0); pause(BEFORE_NIGHT); }
            if (screen.look(v)) lookAt = now;
            lookSet = v;
            if (v == 1 && !off(p)) tint.veil(0, LIFT);
            return;
        }
        if (is != v && screen.look(v)) lookAt = now;
        lookSet = v;
    }

    /** the tint makes way for a camera at once, from whichever thread hears of it */
    private void cover() { tint.hide(cameras.showing() || !overPhone && cameras.phone()); }

    private int[] read(String[] keys) {
        ContentResolver r = getContentResolver();
        int[] v = new int[keys.length];
        for (int i = 0; i < v.length; i++) v[i] = Settings.System.getInt(r, keys[i], -1);
        return v;
    }

    // ---- files -------------------------------------------------------------------------------------------

    static String line(File f) {
        try { BufferedReader r = new BufferedReader(new FileReader(f)); try { return r.readLine(); } finally { r.close(); } }
        catch (Exception e) { return null; }
    }

    private boolean write(File f, String s) {
        try { FileOutputStream o = new FileOutputStream(f); try { o.write(s.getBytes("UTF-8")); o.getFD().sync(); } finally { o.close(); } return true; }
        catch (Exception e) { Log.w(TAG, "write " + f.getName(), e); return false; }
    }

    /** light.csv: every change in the reading, at most one a second; about 2 MB kept. Nothing about where or how fast */
    private void log(long now, double l, double want, boolean on, State x) {
        if (now - lastLog < 950 || Double.isNaN(l)) return;
        String s = String.format(Locale.US, "%d,%.0f,%.0f,%.0f,%d,%s,%s,%d,%s,%s", raw, l, want, steady.target(), on ? sent : -1,
            day == null ? "" : day ? "day" : "night", park == null ? "" : park ? "P" : "", x.tint >>> 24, x.camera ? "camera" : "", x.phone ? "phone" : "");
        if (!s.equals(logged)) {
            logged = s; lastLog = now;
            File f = new File(getFilesDir(), LOG);
            if (f.length() > 1000000) f.renameTo(new File(getFilesDir(), LOG_OLD));
            try {
                FileOutputStream o = new FileOutputStream(f, true);
                try {
                    if (f.length() == 0) o.write("time,reading,light,wanted,target,set,car says,gear,tint,camera,phone\n".getBytes("UTF-8"));
                    o.write((System.currentTimeMillis() / 1000 + "," + s + "\n").getBytes("UTF-8"));
                } finally { o.close(); }
            } catch (Exception e) { Log.w(TAG, "log", e); }
        }
        if (now / 60000 != kept) {
            kept = now / 60000;
            StringBuilder b = new StringBuilder();
            for (float v : been) b.append(b.length() > 0 ? "," : "").append(Math.round(v));
            prefs(this).edit().putString("scale", light.save()).putString("been", b.toString()).apply();
        }
    }
    private long kept = -1;
}
