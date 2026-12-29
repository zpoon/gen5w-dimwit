package com.nemesis.dimwit;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.SystemProperties;
import android.provider.Settings;
import android.content.ComponentName;
import android.view.ExtendedWindowManager;
import android.view.WindowManager;
import com.hkmc.pgs.AvmStatus;
import com.hkmc.pgs.PgsManager;
import com.hkmc.cluster.ClusterManager;
import com.hkmc.setup.VideoSetupManager;
import java.io.File;

/** The real service (Keeper) against a pretend car, on a clock of its own. */
public class CarTest {
    static int bad;
    static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what + (ok ? "" : "  [mode " + VideoSetupManager.mode + ", level " + VideoSetupManager.level + ", " + Keeper.state.trouble + "]")); if (!ok) bad++; }
    static void sensor(int raw, double seconds) { ClusterManager.last = raw; Context.broadcast(new Intent(Keeper.SENSOR).putExtra("VALUE", raw)); Handler.run((long) (seconds * 1000)); }
    static File f(String n) { return new File(new Context().getFilesDir(), n); }
    static void on(boolean v) { Keeper.prefs(new Context()).edit().putBoolean("on", v).putBoolean("carAuto", false).commit(); Keeper.changed(); }
    static Keeper k;
    static void start() { k = new Keeper(); k.onCreate(); Handler.run(100); }
    static void stop() { k.onDestroy(); }

    static void set(String key, Object v) {
        android.content.SharedPreferences.Editor e = Keeper.prefs(new Context()).edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v); else e.putInt(key, (Integer) v);
        e.commit(); Keeper.changed(); Handler.run(1100);
    }
    static int over() { return WindowManager.over(); }
    static ComponentName w(String c) { return new ComponentName("x", c); }

    static String press() { Context.toast = null; new Keys().onReceive(new Context(), new Intent(Keys.ACTION)); Handler.run(1100); return Context.toast; }
    static void hand(int v) { VideoSetupManager.level = v * 10; Settings.System.all.put("manual_bright_dr1", v); Handler.run(3000); }

    /** dark road mode and the star keys, then learning from a level set by hand */
    static void roads() {
        set("warm", false); set("theme", false); on(false); VideoSetupManager.mode = 1; sensor(1000, 60);
        check(press().contains("when it's dark") && VideoSetupManager.mode == 1, "star key in daylight: no, and why");
        sensor(257, 30); check("Dark road on".equals(press()) && VideoSetupManager.mode == 2 && VideoSetupManager.level == 100 && over() != 0, "star key in the dark: 10 %, warm, at once");
        check(f("taken").exists(), "what the car had is kept for it");
        PgsManager.listener.onRearViewStatusChanged(true); check(over() == 0, "the camera clears it"); PgsManager.listener.onRearViewStatusChanged(false); Handler.run(3000);
        for (int i = 0; i < 5; i++) { sensor(700, 2); sensor(257, 6); }
        check(Keeper.state.road, "headlights coming the other way: it stays");
        check("Dark road off".equals(press()) && VideoSetupManager.mode == 1 && over() == 0 && !f("taken").exists(), "again: off, the car's own back");
        press(); Context.toast = null; sensor(1000, 12);
        check(!Keeper.state.road && VideoSetupManager.mode == 1 && over() == 0 && Context.toast != null, "it gets light: ends by itself, and says so");
        sensor(257, 30); press(); hand(50);
        check(!Keeper.state.road && VideoSetupManager.level == 500 && VideoSetupManager.mode == 2 && !f("taken").exists(), "brightness set by hand meanwhile: theirs stays, mode off");
        VideoSetupManager.mode = 1; Settings.System.all.put("setting_option_information_dr1", 1); on(true); sensor(257, 90); int night = VideoSetupManager.level;
        press(); check(VideoSetupManager.level == 100, "with steady brightness on"); press(); check(Math.abs(VideoSetupManager.level - night) <= 10, "and back to the curve");
        new Keys().onReceive(new Context(), new Intent(Keys.ACTION).putExtra("on", false)); Handler.run(1100); check(!Keeper.state.road, "asked for off while off: stays off");

        Keeper.answer(new Context(), false); hand(55); Handler.run(10000); check(Keeper.hint(new Context()) == null, "a level set by hand: not a lesson yet");
        Handler.run(30000); double[] h = Keeper.hint(new Context());
        check(h != null && h[2] == 55 && h[1] < 3 && Keeper.curve(new Context(), 0).level(1) < 50, "left alone: offered, nothing changed yet");
        Keeper.answer(new Context(), true); Handler.run(8000);
        check(Math.abs(Keeper.curve(new Context(), 0).level(h[1]) - 55) < 0.5 && Keeper.hint(new Context()) == null && Math.abs(VideoSetupManager.level - 550) <= 10 && !Keeper.state.held, "yes: the curve goes through it, and the screen doesn't move");
        hand(25); Handler.run(40000); Keeper.answer(new Context(), false); check(Keeper.hint(new Context()) == null && Keeper.curve(new Context(), 0).level(1) > 50, "no: the curve stays");
        Keeper.changed(); Handler.run(60000); set("learn", true); hand(40); Handler.run(40000);
        check(Keeper.hint(new Context()) == null && Math.abs(Keeper.curve(new Context(), 0).level(1) - 40) < 1, "learning by itself: no question"); set("learn", false);
        on(false); Handler.run(2000);

        SystemProperties.all.put("persist.sys.key.custom", "com.example.mine");
        check(Keys.change(new Context(), 0, true) == null && Keys.ours(0) && !Keys.ours(1), "head unit's key: ours");
        check(Keys.change(new Context(), 1, true) == null && Keys.ours(1), "the wheel's too");
        Keys.change(new Context(), 0, false); Keys.change(new Context(), 1, false);
        check("com.example.mine".equals(SystemProperties.all.get("persist.sys.key.custom")) && Keys.NONE[1].equals(SystemProperties.all.get("persist.sys.key.swrccustom")), "off: what they did before");
    }

    static int day() { return VideoSetupManager.dayLevel; }
    static int night() { return VideoSetupManager.nightLevel; }

    /** a car with the older sensor: a level for day and one for night, and a jump between them */
    static void older() {
        on(false); VideoSetupManager.light = false; VideoSetupManager.dayLevel = 18; VideoSetupManager.nightLevel = 6; VideoSetupManager.mode = 1; Keeper.prefs(new Context()).edit().putString("curve0", "").commit();
        on(true); sensor(1000, 10);
        check(Keeper.state.setup && Keeper.state.supported && day() == 18 && night() == 6 && !f("taken").exists(), "older car: asks for its setup, touches nothing");
        Keeper.setup(true); Handler.run(2000); VideoSetupManager.nightLevel = 0; Handler.run(3000); VideoSetupManager.nightLevel = 20; Handler.run(3000);
        check(Keeper.state.lo == 0 && Keeper.state.hi == 20, "sees the slider's ends");
        Keeper.setup(false); Handler.run(8000);
        check(Keeper.prefs(new Context()).getInt("hi", 0) == 20 && "3,4614,-1".equals(Keeper.line(f("taken"))), "done: the levels from before are what's kept: " + Keeper.line(f("taken")));
        int d = day();
        check(d >= 19 && night() == d && VideoSetupManager.mode == 1, "day: both levels by the curve, so the car's jump changes nothing");
        int n = VideoSetupManager.sets; for (int i = 0; i < 10; i++) { VideoSetupManager.bright = false; sensor(258, 5); VideoSetupManager.bright = true; sensor(1000, 8); }
        check(VideoSetupManager.sets == n, "ten bridges: not one command");
        VideoSetupManager.bright = false; sensor(258, 120); check(day() == night() && day() >= 5 && day() <= 8, "night: both down (" + day() + " of 20)");
        VideoSetupManager.nightLevel = 12; Handler.run(5000); check(Keeper.state.held && day() == 12 && night() == 12, "moved by hand: kept, for both");
        Keeper.changed(); Handler.run(9000); press(); check(Keeper.state.road && day() <= 2, "dark road"); press(); Keeper.answer(new Context(), false);
        on(false); Handler.run(2000); check(day() == 18 && night() == 6 && !f("taken").exists(), "off: the car's own two levels are back");
        int[] w = Restore.was("3,4614,-1"); check(w[0] == 3 && w[1] >> 8 == 18 && (w[1] & 255) == 6, "Restore reads them");
        // and one whose light sensor says nothing
        stop(); ClusterManager.last = 0; VideoSetupManager.bright = true; start(); on(true); Handler.run(30000); check(day() == 18, "no readings: waits a minute");
        Handler.run(45000); check(Keeper.state.guess && day() >= 17 && night() == day(), "then goes by the car's day and night");
        n = VideoSetupManager.sets; VideoSetupManager.bright = false; Handler.run(20000); VideoSetupManager.bright = true; Handler.run(20000); check(VideoSetupManager.sets == n, "and waits out its flips too");
        VideoSetupManager.bright = false; Handler.run(120000); check(day() < 9, "night by the car's word: down"); on(false); Handler.run(2000);
        stop(); Keeper.prefs(new Context()).edit().putBoolean("lit", false).commit(); start(); on(true); VideoSetupManager.bright = true; sensor(0, 90);
        check(Keeper.state.guess && day() >= 17, "a sensor that only ever says 0 doesn't make it night all day");
        sensor(700, 10); sensor(0, 1); check(!Keeper.state.guess && Keeper.state.light == 0, "once it has said anything else, 0 is dark"); on(false); Handler.run(2000);
        VideoSetupManager.light = true; VideoSetupManager.dayLevel = VideoSetupManager.nightLevel = -1; VideoSetupManager.bright = true;
    }

    /** the tint and the light or dark look, with brightness off: each works by itself */
    static void extras() {
        sensor(1000, 70); stop(); PgsManager.down = true; start(); set("warm", true);
        int n = VideoSetupManager.sets, m = VideoSetupManager.mode;
        sensor(257, 120);
        check(over() == 0 && !Keeper.state.cameraKnown, "no camera service: no tint at all");
        PgsManager.down = false; Handler.run(15000);
        int night = over();
        check(night != 0 && WindowManager.lastType == 2049 && (WindowManager.lastFlags & 0x18) == 0x18, "camera service there: warm at night, on the top layer, touches go through");
        check(VideoSetupManager.sets == n && VideoSetupManager.mode == m && !f("taken").exists(), "the car's own settings aren't touched for it");
        PgsManager.listener.onRearViewStatusChanged(true);
        check(over() == 0, "rear camera: gone the same instant");
        Handler.run(5000); check(over() == 0 && Keeper.state.camera, "and stays gone");
        PgsManager.listener.onRearViewStatusChanged(false); Handler.run(500);
        check(over() == 0, "not back at once"); Handler.run(2000); check(over() == night, "back after a second");
        PgsManager.reverse = true; Handler.run(1100); check(over() == 0, "reverse gear alone hides it too"); PgsManager.reverse = false; Handler.run(3000);
        PgsManager.listener.onAvmStatus(new AvmStatus(3)); check(over() == 0, "surround view"); PgsManager.listener.onAvmStatus(new AvmStatus(1)); Handler.run(3000); check(over() == night, "surround view off");
        PgsManager.listener.onDRVMStatusChanged(true); check(over() == 0, "rear view while driving"); PgsManager.listener.onDRVMStatusChanged(false); Handler.run(3000);
        ExtendedWindowManager.listener.notifyWindowVisibility(w("com.daudio.app.dvrs.ui.DvrsActivity"), true); check(over() == 0, "the drive recorder's screen"); ExtendedWindowManager.listener.notifyWindowVisibility(w("com.daudio.app.dvrs.ui.DvrsActivity"), false); Handler.run(3000);
        ExtendedWindowManager.listener.notifyWindowVisibility(w("com.daudio.app.dipo.ui.DipoActivity"), true); Handler.run(3000);
        check(over() == night && Keeper.state.phone, "over CarPlay: stays");
        set("overPhone", false); check(over() == 0, "not over CarPlay, when that's switched off");
        ExtendedWindowManager.listener.notifyWindowVisibility(w("com.daudio.app.dipo.ui.DipoActivity"), false); Handler.run(3000); check(over() == night, "back on the car's own screens");
        set("overPhone", true);
        for (int i = 0; i < 10; i++) { sensor(300, 1); sensor(257, 5); }
        check(over() == night, "street lamps: it stays warm");
        sensor(1000, 12); check(over() == 0, "daylight: gone");
        for (int i = 0; i < 10; i++) { sensor(257, 5); sensor(1000, 8); }
        check(over() == 0, "bridges: nothing");
        Keeper.show(40, true, 30000); Handler.run(5000); check(over() != 0, "tried in daylight: shown"); Handler.run(32000); check(over() == 0, "and gone after 30 s");
        set("warm", false); set("extra", 40); sensor(257, 120);
        check((over() >>> 24) > 95 && (over() & 0xFFFFFF) == 0, "extra dimming by itself: plain dark");
        set("extra", 0); check(over() == 0, "off: gone");

        VideoSetupManager.dim = 0; int d = VideoSetupManager.dims; sensor(1000, 70);
        set("theme", true); Handler.run(8000);
        check(VideoSetupManager.dim == 1 && "0,-1,0".equals(Keeper.line(f("taken"))), "steady look: day, and what the car had is kept");
        d = VideoSetupManager.dims; for (int i = 0; i < 10; i++) { sensor(257, 5); sensor(1000, 8); }
        check(VideoSetupManager.dims == d, "ten bridges: the look doesn't flip");
        sensor(257, 70); check(VideoSetupManager.dim == 2 && VideoSetupManager.dims == d + 1, "night: dark once");
        on(true); Handler.run(5000); check(Keeper.line(f("taken")).equals("1,-1,0") || Keeper.line(f("taken")).startsWith("2,"), "brightness taken as well: both noted: " + Keeper.line(f("taken")));
        on(false); Handler.run(3000); check("0,-1,0".equals(Keeper.line(f("taken"))) && VideoSetupManager.dim == 2, "brightness given back, the look still ours");
        set("theme", false); check(VideoSetupManager.dim == 0 && !f("taken").exists(), "steady look off: automatic again");
        set("theme", true); Handler.run(8000); android.os.SystemClock.now += 100000; Handler.run(3000);
        VideoSetupManager.dim = 1; Handler.run(3000);
        check(VideoSetupManager.dim == 1 && !Keeper.state.themeOn && Keeper.state.themeOff && !f("taken").exists(), "the owner picks a look in the car's settings: theirs stays, ours goes off");
        roads();
        older();
        set("warm", true); sensor(257, 90); check(over() != 0, "warm again"); stop(); Handler.run(100); check(over() == 0, "stopped: no tint left behind");
        int[] a = Restore.was("0,-1,0"), b = Restore.was("2,37,-1"), c = Restore.was("rubbish"), e = Restore.was("1,-1,3");
        check(a[0] == 0 && a[2] == 0 && b[0] == 2 && b[1] == 37 && b[2] == -1 && c[0] == 1 && c[2] == 0 && e[0] == 1 && e[2] == 3, "Restore reads what was noted");
    }

    public static void main(String[] a) {
        File[] old = new Context().getFilesDir().listFiles();
        if (old != null) for (File x : old) x.delete();
        Settings.System.all.put("setting_option_information", 1);
        Settings.System.all.put("setting_option_information_dr1", 1);
        Settings.System.all.put("manual_bright_dr1", 60);

        start(); sensor(1000, 30);
        check(VideoSetupManager.mode == 1 && VideoSetupManager.sets == 0 && !f("taken").exists(), "off: the car's screen isn't touched");
        stop(); ClusterManager.last = 0; start(); on(true); Handler.run(20000);
        check(VideoSetupManager.mode == 1 && VideoSetupManager.sets == 0 && ClusterManager.asked > 0, "on, but no reading from the sensor yet: not touched");
        sensor(1000, 10);
        int day = VideoSetupManager.level;
        check(VideoSetupManager.mode == 2 && day > 900 && "1,-1,-1".equals(Keeper.line(f("taken"))), "a reading: the screen is ours, and what the car had is kept");
        int n = VideoSetupManager.sets;
        for (int i = 0; i < 20; i++) { sensor(262, 6); sensor(1000, 8); }
        check(VideoSetupManager.level == day && VideoSetupManager.sets == n, "20 bridges: not one command");
        sensor(258, 120);
        check(VideoSetupManager.level < 400 && VideoSetupManager.sets - n < 80, "night: dimmed in a fade (" + VideoSetupManager.level / 10 + " %, " + (VideoSetupManager.sets - n) + " steps)");
        sensor(1000, 10);
        check(VideoSetupManager.level == day, "day again: bright");

        // the car notes our own levels in its settings
        for (int i = 0; i < 5; i++) { Settings.System.all.put("manual_bright_dr1", VideoSetupManager.level / 10); Handler.run(3000); }
        check(!Keeper.state.held, "our own level noted by the car isn't taken for the owner's");
        VideoSetupManager.level = 450; Settings.System.all.put("manual_bright_dr1", 45); Handler.run(10000);
        check(Keeper.state.held && VideoSetupManager.level == 450, "set by hand in the car's settings: kept");
        sensor(1100, 60);
        check(VideoSetupManager.level == 450, "and still a minute later");
        Keeper.changed(); Handler.run(8000);
        check(VideoSetupManager.level > 900, "back to the curve when asked");
        Settings.System.all.put("setting_option_information", 2); Handler.run(3000);
        Settings.System.all.put("setting_option_information", 1); Handler.run(3000);
        check(Keeper.state.on, "another driver's profile isn't a tap");
        VideoSetupManager.mode = 1; Settings.System.all.put("setting_option_information_dr1", 2); Handler.run(3000);
        check(VideoSetupManager.mode == 2, "the car went back to automatic by itself: ours again");
        VideoSetupManager.mode = 1; Settings.System.all.put("setting_option_information_dr1", 1); Handler.run(5000);
        n = VideoSetupManager.sets; sensor(258, 100);
        check(VideoSetupManager.mode == 1 && !Keeper.state.on && Keeper.state.carAuto && !f("taken").exists() && VideoSetupManager.sets == n, "the owner turned the car's automatic on: we're off");
        on(true); sensor(1000, 8);
        check(VideoSetupManager.mode == 2 && Keeper.state.on, "and on again from our switch");
        on(false); Handler.run(3000);
        check(VideoSetupManager.mode == 1 && !f("taken").exists(), "switched off: the car's automatic again");

        VideoSetupManager.mode = 2; VideoSetupManager.level = 370;
        on(true); sensor(1000, 8); on(false); Handler.run(3000);
        check(VideoSetupManager.mode == 2 && VideoSetupManager.level == 370, "a car set by hand goes back to its own level");

        // switched off and on again (the head unit), with the screen ours
        VideoSetupManager.mode = 1; on(true); sensor(1000, 8); stop(); start(); sensor(1000, 8);
        check(VideoSetupManager.mode == 2 && Keeper.line(f("taken")).startsWith("1,"), "after a restart: what the car had is still known");
        try { f("released").createNewFile(); } catch (Exception e) { }
        VideoSetupManager.mode = 1; n = VideoSetupManager.sets; Handler.run(20000);
        check(VideoSetupManager.mode == 1 && VideoSetupManager.sets == n, "being removed: hands off");
        stop(); start(); sensor(1000, 8);
        check(VideoSetupManager.mode == 2, "started anew: on");

        VideoSetupManager.stubborn = true; VideoSetupManager.mode = 1; Handler.run(60000); n = VideoSetupManager.sets;
        Handler.run(600000);
        check(VideoSetupManager.sets - n < 3 && Keeper.state.trouble != null && Keeper.state.trouble.startsWith("Something"), "something else keeps the automatic on: we stop trying, and say so");
        VideoSetupManager.stubborn = false; on(true); Handler.run(5000);
        check(VideoSetupManager.mode == 2, "tried again when asked");
        VideoSetupManager.light = false; Handler.run(5000);
        check(!Keeper.state.supported, "a head unit without the sensor: says so");
        Handler.run(3000); check(VideoSetupManager.mode == 1, "and the brightness is the car's");
        set("warm", true); sensor(257, 90); check(over() != 0 && VideoSetupManager.mode == 1, "warmth works there by itself, as long as there are readings"); set("warm", false); sensor(1000, 70);
        check(Usb.car(new Context()).contains("new light sensor no"), "the log says which kind of car");
        VideoSetupManager.light = true;
        on(false); Handler.run(2000);
        Keeper.prefs(new Context()).edit().putString("curve0", "0:1 60000:1").putInt("fade", 2).putInt("dim", 10).commit(); on(true); sensor(1000, 60);
        check(VideoSetupManager.level == 300, "a black curve: still 30 % in daylight");
        String head = Keeper.line(f(Keeper.LOG));
        check(head != null && head.startsWith("time,reading,light"), "the sensor log is written");
        on(false); Handler.run(2000);
        Keeper.prefs(new Context()).edit().putInt("fade", 1).putInt("dim", 60).commit();
        extras();
        System.out.println(bad == 0 ? "all passed" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
