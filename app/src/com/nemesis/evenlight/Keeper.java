package com.nemesis.evenlight;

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

import com.nemesis.evenlight.core.Curve;
import com.nemesis.evenlight.core.Light;
import com.nemesis.evenlight.core.Steady;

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
    static final String TAG = "Evenlight", TAKEN = "taken", RELEASED = "released", LOG = "light.csv", LOG_OLD = "light.1.csv";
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
        Boolean park, day;
        String trouble;
        Light scale = new Light(null);
        float[] been = new float[BINS];
    }
    static volatile State state = new State();
    static volatile Keeper running;
    static volatile boolean open;            // the app's screen is up: state twice a second

    private HandlerThread thread;
    private Handler h;
    private Screen screen;
    private Light light;
    private Steady steady = new Steady();
    private Curve curve = Curve.first(0);
    private int raw = -1, sent = -1, took;
    private long tookAt, tryUntil, lastLog, lastSlow, lastBin, sentAt;
    private double tryLevel;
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
            if (SENSOR.equals(i.getAction())) { int v = i.getIntExtra("VALUE", -1); if (Light.valid(v)) { raw = v; light.read(v); } }
            else sent = -1;   // the screen came on: say the level again
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        running = this;
        new File(getFilesDir(), RELEASED).delete();
        light = new Light(prefs(this).getString("scale", null));
        String[] b = prefs(this).getString("been", "").split(",");
        if (b.length == BINS) for (int i = 0; i < BINS; i++) try { been[i] = Float.parseFloat(b[i]); } catch (NumberFormatException e) { }
        thread = new HandlerThread("evenlight");
        thread.start();
        h = new Handler(thread.getLooper());
        IntentFilter f = new IntentFilter(SENSOR);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(sensor, f, null, h);
        h.post(new Runnable() { @Override public void run() {
            screen = new Screen(Keeper.this);
            autoKeys = read(AUTO_KEYS); levelKeys = read(LEVEL_KEYS);
            settings();
            screen.ask();
            tick.run();
        } });
    }

    @Override public void onDestroy() {
        running = null; dead = true;
        try { unregisterReceiver(sensor); } catch (RuntimeException e) { }
        thread.quit();
        super.onDestroy();
    }

    // ---- what the owner set, in the app -------------------------------------------------------------

    /** something changed in the app: read it again and go by it now */
    static void changed() {
        final Keeper k = running;
        if (k != null) k.h.post(new Runnable() { @Override public void run() { k.settings(); k.steady.release(k.wanted()); } });
    }

    /** shows a level for a moment, while a point is dragged */
    static void show(final double level) {
        final Keeper k = running;
        if (k != null) k.h.post(new Runnable() { @Override public void run() {
            if (!prefs(k).getBoolean("on", false)) return;
            k.tryLevel = level; k.tryUntil = SystemClock.elapsedRealtime() + 1500;
        } });
    }

    private void settings() {
        SharedPreferences p = prefs(this);
        curve = curve(this, Math.max(0, Math.min(2, p.getInt("which", 0))));
        steady.dimMs = Math.max(10, Math.min(300, p.getInt("dim", 60))) * 1000L;
        steady.brightMs = Math.max(1, Math.min(15, p.getInt("bright", 3))) * 1000L;
        steady.fade = Steady.FADES[Math.max(0, Math.min(2, p.getInt("fade", 1)))];
        fighting = false; took = 0;
        if (!p.getBoolean("on", false)) { autoKeys = read(AUTO_KEYS); levelKeys = read(LEVEL_KEYS); }   // what it is before we begin isn't a change
    }

    private double wanted() { return raw < 0 ? Double.NaN : curve.level(light.of(raw)); }

    // ---- once a second, four times while the screen changes ---------------------------------------------

    private final Runnable tick = new Runnable() { @Override public void run() {
        if (dead) return;
        long wait = 1000;
        try { wait = step(); } catch (Throwable t) { Log.w(TAG, "step", t); state.trouble = Screen.root(t); }
        h.postDelayed(this, wait);
    } };

    private long step() {
        long now = SystemClock.elapsedRealtime();
        SharedPreferences p = prefs(this);
        boolean on = p.getBoolean("on", false);
        if (now - lastSlow >= 2000 || lastSlow == 0) {
            lastSlow = now;
            park = Screen.park(); day = screen.day();
            if (raw < 0) { int v = screen.light(); if (v > 0) { raw = v; light.read(v); } else screen.ask(); }
            if (on) on = owner(p);
        }
        boolean supported = screen.supported();
        double l = Double.NaN, want = Double.NaN;
        if (raw >= 0) {
            l = light.of(raw);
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
        if (!on || !supported) {
            if (new File(getFilesDir(), TAKEN).exists()) release();
            steady = new Steady(); settings();
            if (!supported) trouble = Screen.error != null ? Screen.error : "This head unit doesn't set its screen by the light sensor";
        } else if (new File(getFilesDir(), RELEASED).exists()) {
            trouble = "Being removed";
        } else if (raw < 0) {
            trouble = "Waiting for the light sensor";
        } else {
            if (Double.isNaN(steady.out())) steady.begin(beginAt(want));
            double out = steady.tick(now, want, Boolean.TRUE.equals(park));
            if (now < tryUntil) out = tryLevel;
            if (!Double.isNaN(out) && take(now)) {
                int v = Math.max(screen.least(), Math.min(100, (int) Math.round(out)));
                if (v != sent && screen.level(v)) { sent = v; sentAt = now; }
                if (now < tryUntil || Math.abs(steady.out() - steady.target()) > 0.5) next = 250;
            }
            if (fighting) trouble = "Something else keeps setting the screen";
            else if (sent < 0 && Screen.error != null && !Double.isNaN(out)) trouble = Screen.error;
        }
        log(now, l, want, on);
        State s = new State();
        s.running = true; s.on = on; s.supported = supported; s.raw = raw; s.light = l; s.wanted = want;
        s.level = on ? sent : -1; s.least = screen.least(); s.target = steady.target(); s.held = steady.held();
        s.dimsIn = on ? steady.dimsIn(now, Boolean.TRUE.equals(park)) : -1;
        s.carAuto = p.getBoolean("carAuto", false); s.park = park; s.day = day; s.trouble = trouble;
        s.scale = new Light(light.save()); s.been = been.clone();
        state = s;
        return open ? Math.min(next, 500) : next;
    }

    private double beginAt(double want) { int v = screen.level(); return v > 0 && screen.mode() == Screen.HAND ? v : want; }

    /** the screen is ours to set: what the car had is kept first. False while it can't be, or something else keeps taking it */
    private boolean take(long now) {
        int m = screen.mode();
        File f = new File(getFilesDir(), TAKEN);
        if (m == Screen.HAND && f.exists()) return !fighting;
        if (fighting) return false;
        if (!f.exists() && !write(f, (m == Screen.HAND ? Screen.HAND : Screen.AUTO) + "," + screen.level())) return false;
        if (f.exists() && !owner(prefs(this))) return false;   // the owner's doing, seen here before the next look at their settings
        // back on automatic without the owner's switch having moved: ours again, but not over and over
        if (now - tookAt > 60000) took = 0;
        tookAt = now;
        if (++took > 5) { fighting = true; Log.w(TAG, "the car's own keeps coming back: left alone"); return false; }
        sent = -1;
        return m == Screen.HAND || screen.mode(Screen.HAND);
    }

    /** the screen back to the car, as it had it */
    private void release() {
        File f = new File(getFilesDir(), TAKEN);
        int[] was = Restore.was(line(f));
        boolean ok = true;
        if (was[0] == Screen.HAND) ok = screen.level(was[1]);
        ok &= screen.mode(was[0]);
        if (ok) f.delete();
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
            p.edit().putBoolean("on", false).putBoolean("carAuto", true).commit();
            File f = new File(getFilesDir(), TAKEN);
            if (screen.mode(Screen.AUTO)) f.delete();   // we may just have taken it; if this fails, the next step's release does it
            sent = -1;
            return false;
        }
        // the car may note the levels we set there too: those aren't the owner's
        boolean ours = SystemClock.elapsedRealtime() - sentAt < 5000;
        for (int i = 0; i < l.length; i++) if (l[i] != l0[i] && l[i] >= 1 && l[i] <= 100 && !(ours && Math.abs(l[i] - sent) <= 8) && l[i] != sent && !Double.isNaN(wanted())) {
            sent = l[i];
            steady.hold(l[i], wanted());
        }
        return true;
    }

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
    private void log(long now, double l, double want, boolean on) {
        if (now - lastLog < 950 || raw < 0) return;
        String s = String.format(Locale.US, "%d,%.0f,%.0f,%.0f,%d,%s,%s", raw, l, want, steady.target(), on ? sent : -1,
            day == null ? "" : day ? "day" : "night", park == null ? "" : park ? "P" : "");
        if (!s.equals(logged)) {
            logged = s; lastLog = now;
            File f = new File(getFilesDir(), LOG);
            if (f.length() > 1000000) f.renameTo(new File(getFilesDir(), LOG_OLD));
            try {
                FileOutputStream o = new FileOutputStream(f, true);
                try {
                    if (f.length() == 0) o.write("time,reading,light,wanted,target,set,car says,gear\n".getBytes("UTF-8"));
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
