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
    static void sensor(int raw, double seconds) { ClusterManager.last = raw; Handler.run((long) (seconds * 1000)); }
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
        int n = VideoSetupManager.sets; VideoSetupManager.dim = 0;
        set("fade", 1);
        // as Nick's: the sensor says 0 whatever the light, the car says day or night
        stop(); ClusterManager.last = 0; Keeper.prefs(new Context()).edit().putBoolean("lit", false).commit(); start(); on(true); sensor(0, 8);
        check(Keeper.state.pair && Keeper.state.supported && VideoSetupManager.dim == 1 && f("taken").exists(), "older car: held in day within seconds, though the sensor says 0");
        int m = VideoSetupManager.dims;
        for (int i = 0; i < 10; i++) { VideoSetupManager.bright = false; Handler.run(20000); VideoSetupManager.bright = true; Handler.run(8000); }
        check(VideoSetupManager.dims == m, "ten bridges: it stays in day");
        VideoSetupManager.bright = false; Handler.run(20000); check(Keeper.state.dimsIn > 0, "says when it will be night (" + Keeper.state.dimsIn + " s)");
        int k = 0, last = 0; boolean smooth = true, under = false;
        for (int i = 0; i < 700 && VideoSetupManager.dim == 1; i++) { Handler.run(100); int a = over() >>> 24; if (Math.abs(a - last) > 8 && VideoSetupManager.dim == 1) smooth = false; if (a > 0) k++; if (VideoSetupManager.dim == 1) last = a; }
        check(VideoSetupManager.dim == 2 && smooth && k > 50 && k < 75 && last > 165 && last < 190, "darkens smoothly over about 6 s, then the car switches under it (" + k / 10.0 + " s)");
        check((over() >>> 24) <= 1, "and the veil is gone with it, not lifted slowly: no black moment"); check(VideoSetupManager.under <= 1, "gone just before the car switches (" + VideoSetupManager.under + ")"); int late = 0; for (int i = 0; i < 25; i++) { Handler.run(100); late = Math.max(late, over() >>> 24); } check(late <= 1 && over() == 0, "nothing after it");
        Handler.run(1000); check(VideoSetupManager.dim == 2 && Keeper.state.night && VideoSetupManager.dims == m + 1, "really dark: night, once");
        VideoSetupManager.bright = true; Handler.run(1000); VideoSetupManager.bright = false; Handler.run(5000); check(VideoSetupManager.dim == 2, "a lamp: still night");
        check(press().equals("Dark road on") && VideoSetupManager.dim == 2 && over() != 0, "dark road: night and the tint"); press(); check(over() == 0, "and off");
        VideoSetupManager.bright = true; for (int i = 0; i < 800 && VideoSetupManager.dim == 2; i++) Handler.run(10); check(VideoSetupManager.dim == 1 && VideoSetupManager.under > 170, "day again within seconds, the veil on the screen before the car switches (" + VideoSetupManager.under + ")");
        int ticks = VideoSetupManager.dims; Handler.run(3000); check(VideoSetupManager.dims == ticks, "sent once"); Handler.run(2500); check(over() == 0, "lifted");
        VideoSetupManager.bright = false; for (int i = 0; i < 900 && over() == 0; i++) Handler.run(100); Handler.run(1000); PgsManager.listener.onRearViewStatusChanged(true); check(over() == 0, "a camera in the middle of it: no veil"); PgsManager.listener.onRearViewStatusChanged(false);
        VideoSetupManager.bright = true; Handler.run(9000); check(VideoSetupManager.dim == 1 && over() == 0, "light again in the middle of it: day, nothing left over");
        VideoSetupManager.bright = true; set("warm", true); set("warmNight", 40); Handler.run(100000); check((over() >>> 24) <= 1, "warmth: none by day as it comes"); set("warmDay", 30); Handler.run(100000); check((over() >>> 24) > 1, "and by day too, for who wants it"); set("warmDay", 0);
        VideoSetupManager.bright = false; Handler.run(200000); int some = over() >>> 24; set("warmNight", 100); Handler.run(100000);
        check(some > 1 && (over() >>> 24) > some, "one warmth for the night (" + some + "), and more of it (" + (over() >>> 24) + ")");
        set("warmNight", 0); Handler.run(100000); check((over() >>> 24) <= 1, "none"); set("warm", false); VideoSetupManager.bright = true; Handler.run(100000);
        Keeper.prefs(new Context()).edit().remove("fade").commit(); Keeper.changed(); int once = VideoSetupManager.dims, most = 0; VideoSetupManager.bright = false; for (int i = 0; i < 900; i++) { Handler.run(100); most = Math.max(most, over() >>> 24); }
        check(VideoSetupManager.dim == 2 && VideoSetupManager.dims == once + 1 && most <= 1, "as it comes: night in one go after the wait, no veil, no flash"); VideoSetupManager.bright = true; for (int i = 0; i < 90; i++) { Handler.run(100); most = Math.max(most, over() >>> 24); }
        check(VideoSetupManager.dim == 1 && VideoSetupManager.dims == once + 2 && most <= 1, "and day the same way"); set("fade", 1);
        check(VideoSetupManager.sets == n && VideoSetupManager.mode == 1 && day() == 18 && night() == 6, "the car's own levels are never touched");
        Settings.System.all.put("user_bright", 20); Keeper.open = true; Handler.run(2000); Keeper.open = false; check(Keeper.state.slider.length() == 0, "the slider: nothing moved yet");
        Handler.run(20000); Settings.System.all.put("user_bright", 15); Settings.System.all.put("user_bright_dr1", 15); Handler.run(2000);
        check(Keeper.state.slider.equals("user_bright 15") && Keeper.line(f(Keeper.SLIDER)).endsWith("user_bright,20,15,user_bright_dr1,,15") && Keeper.state.brights.contains("(getDimmingNightBrightness) 6"), "found where the car's slider is kept, with the app away");
        on(false); Handler.run(2000); check(VideoSetupManager.dim == 0 && !f("taken").exists(), "off: the car switches by itself again");
        VideoSetupManager.bright = false; Handler.run(20000); press(); check(VideoSetupManager.dim == 2, "dark road by itself"); press(); check(VideoSetupManager.dim == 0 && !f("taken").exists(), "and back to the car's");
        on(true); Handler.run(10000); android.os.SystemClock.now += 100000; Handler.run(3000); VideoSetupManager.dim = 1; Handler.run(4000);
        check(!Keeper.state.on && Keeper.state.carAuto && VideoSetupManager.dim == 1, "the owner picks a mode in the car's settings: theirs"); VideoSetupManager.dim = 0;
        clusters();
        int[] w = Restore.was("3,4614,-1"); check(w[0] == 3 && w[1] >> 8 == 18 && (w[1] & 255) == 6, "Restore still reads what beta.11 kept");
        VideoSetupManager.light = true; VideoSetupManager.dayLevel = VideoSetupManager.nightLevel = -1; VideoSetupManager.bright = true;
    }

    static int lv() { return com.hkmc.micom.VehicleInfoManager.level; }
    static int pi(String k) { return Keeper.prefs(new Context()).getInt(k, 0); }
    static void clusters() {
        VideoSetupManager.dim = 0; VideoSetupManager.bright = true; on(false); Handler.run(2000); set("cluster", true); on(true); Handler.run(8000);
        check(lv() == 8 && Keeper.state.clusterMost < 1, "cluster: a car that lets no app set it: nothing");
        on(false); stop(); com.hkmc.micom.VehicleInfoManager.kind = 1; start(); set("cluster", false); on(true); Handler.run(8000);
        check(lv() == 8 && com.hkmc.micom.VehicleInfoManager.sets == 0, "cluster: never without its own switch");
        set("cluster", true); Handler.run(2000); check(lv() == 20 && Keeper.line(f("taken")).endsWith(",8"), "cluster: at its highest while day is held, their 8 kept");
        int n = com.hkmc.micom.VehicleInfoManager.sets;
        for (int i = 0; i < 10; i++) { VideoSetupManager.bright = false; Handler.run(20000); VideoSetupManager.bright = true; Handler.run(8000); }
        check(com.hkmc.micom.VehicleInfoManager.sets == n && lv() == 20, "cluster: ten bridges, not one command");
        VideoSetupManager.bright = false; int big = 0, last = 20; for (int i = 0; i < 1000; i++) { Handler.run(100); big = Math.max(big, last - lv()); last = lv(); }
        check(lv() == 8 && big == 1 && com.hkmc.micom.VehicleInfoManager.sets == n + 12, "cluster: night, a step at a time down to 8");
        com.hkmc.micom.VehicleInfoManager.level = 5; Handler.run(6000); check(lv() == 5 && Keeper.prefs(new Context()).getInt("clusterNight", 0) == 5, "cluster: set by hand at night: that's the level now");
        set("clusterNight", 6); Handler.run(3000); check(lv() == 6, "cluster: and from the app");
        VideoSetupManager.bright = true; Handler.run(6000); check(lv() == 20, "cluster: day, up at once");
        com.hkmc.micom.VehicleInfoManager.level = 10; Handler.run(9000); check(lv() == 10 && pi("clusterDay") == 10 && pi("clusterNight") == 6, "slider moved by hand by day: that's day now, night stays 6");
        VideoSetupManager.bright = false; Handler.run(100000); check(lv() == 6, "night: 6"); VideoSetupManager.bright = true; Handler.run(9000); check(lv() == 10, "and day: 10");
        set("clusterDay", 20); Handler.run(3000); check(lv() == 20, "day set from the app");
        set("cluster", false); check(lv() == 8 && Keeper.line(f("taken")).split(",").length == 3, "off: the slider where it was before all this");
        set("cluster", true); Handler.run(2000); check(lv() == 20, "on again"); on(false); Handler.run(2000); check(lv() == 8 && !f("taken").exists() && pi("clusterNight") == 6, "steady brightness off: the same, and our two are kept");
        set("clusterNight", 8);
        com.hkmc.micom.VehicleInfoManager.level = 8; on(true); Handler.run(9000); check(lv() == 20, "cluster: day again");
        VideoSetupManager.bright = false; com.hkmc.micom.VehicleInfoManager.level = 4; Handler.run(12000);
        check(lv() == 20 && Keeper.prefs(new Context()).getInt("clusterNight", 0) == 8, "cluster: a car with a level for each: under a bridge ours again, theirs not lost");
        VideoSetupManager.bright = true; Handler.run(9000); stop(); start(); Handler.run(4000);
        check(lv() == 20 && Keeper.line(f("taken")).endsWith(",8"), "cluster: a restart by day still knows their 8");
        on(false); Handler.run(2000); check(lv() == 8, "cluster: and gives it back");
        com.hkmc.micom.VehicleInfoManager.off = 1; on(true); Handler.run(15000); check(Keeper.prefs(new Context()).getInt("clusterNight", 0) == 8, "cluster: a car that takes one less isn't the owner");
        com.hkmc.micom.VehicleInfoManager.off = 0; on(false); Handler.run(2000); check(lv() == 8, "cluster: theirs after that too");
        check(Math.abs(Keeper.veil(14) - 0.73) < 0.001 && Math.abs(Keeper.veil(20) - 0.45) < 0.001 && Keeper.veil(1) <= 0.9 && Keeper.veil(-1) == 0.71, "the veil by the slider's night, as measured");
        set("cluster", true); set("clusterNight", 20); set("clusterDay", 20); on(true); Handler.run(9000); VideoSetupManager.bright = false; int deep = 0;
        for (int i = 0; i < 1000 && VideoSetupManager.dim != 2; i++) { Handler.run(100); if (VideoSetupManager.dim != 2) deep = Math.max(deep, over() >>> 24); }
        check(VideoSetupManager.dim == 2 && deep > 105 && deep < 120, "night at 20: the fade ends higher (" + deep + ")"); VideoSetupManager.bright = true; Handler.run(9000); on(false); Handler.run(2000); check(lv() == 8, "and theirs again");
        int[] w = Restore.was("0,-1,0,8"), x = Restore.was("0,-1,-1,8"), y = Restore.was("0,-1,0"); check(w[2] == 0 && w[3] == 8 && x[0] == 0 && x[2] == -1 && x[3] == 8 && y[3] == -1, "Restore reads it");
        set("cluster", false); com.hkmc.micom.VehicleInfoManager.kind = 0;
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
        Keeper.prefs(new Context()).edit().remove("theme").commit(); on(false); Handler.run(3000); check(VideoSetupManager.dim == 0, "no steady look by itself");
        on(true); Handler.run(8000); check(VideoSetupManager.dim == 1 && Keeper.state.themeOn, "newer sensor: the steady look comes with Steady brightness"); on(false); Handler.run(3000); check(VideoSetupManager.dim == 0, "and goes with it");
        set("theme", false); on(true); Handler.run(8000); check(VideoSetupManager.dim == 0 && !Keeper.state.themeOn, "not for who switched it off"); on(false); Handler.run(3000);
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

    static void display(boolean on) { Context.broadcast(new Intent(on ? Intent.ACTION_SCREEN_ON : Intent.ACTION_SCREEN_OFF)); }

    /** how much is asked of the car: little with everything off, nothing once the car and its screen are off */
    static void quiet() {
        on(false); set("warm", false); set("theme", false); VideoSetupManager.mode = 1; sensor(1000, 90);
        int q = VideoSetupManager.asked, l = ClusterManager.asked; Handler.run(60000);
        check(VideoSetupManager.asked - q < 30 && ClusterManager.asked - l <= 7, "all off: a few questions a minute (" + (VideoSetupManager.asked - q) + ", light " + (ClusterManager.asked - l) + ")");
        Keeper.open(true); Handler.run(100); q = VideoSetupManager.asked; Handler.run(2100); check(VideoSetupManager.asked > q, "the app opened: at work at once"); Keeper.open(false); Handler.run(6000);
        on(true); Handler.run(100); check(Keeper.state.on, "switched on: at work at once"); Handler.run(4000); check(VideoSetupManager.mode == 2, "and the screen is ours after its usual 3 s"); Handler.run(8000);
        int day = VideoSetupManager.level;
        com.hkmc.bcm.IBCMService.Stub.on = true; display(false); l = ClusterManager.asked; Handler.run(30000);
        check(ClusterManager.asked - l > 10, "the screen off on a drive: goes on, the cluster can go by it");
        com.hkmc.bcm.IBCMService.Stub.on = false; Handler.run(3000); q = VideoSetupManager.asked; l = ClusterManager.asked; int n = VideoSetupManager.sets; Handler.run(200000);
        check(VideoSetupManager.asked == q && ClusterManager.asked == l && VideoSetupManager.sets == n && f("taken").exists(), "car and screen off: nothing asked, nothing sent, what the car had still kept");
        ClusterManager.last = 1000; com.hkmc.bcm.IBCMService.Stub.on = true; display(true); Handler.run(500);
        check(ClusterManager.asked > l, "the car is back: the light is asked for at once"); Handler.run(8000);
        check(VideoSetupManager.level == day && VideoSetupManager.mode == 2, "and the screen as it was");
        display(false); com.hkmc.bcm.IBCMService.Stub.on = false; Handler.run(8000); com.hkmc.bcm.IBCMService.Stub.on = true; l = ClusterManager.asked; Handler.run(8000);
        check(ClusterManager.asked > l, "the car on without its screen: at work again too"); display(true);
        on(false); Handler.run(3000); check(VideoSetupManager.mode == 1 && !f("taken").exists(), "off gives it back");
    }

    public static void main(String[] a) {
        File[] old = new Context().getFilesDir().listFiles();
        if (old != null) for (File x : old) x.delete();
        Settings.System.all.put("setting_option_information", 1);
        Settings.System.all.put("setting_option_information_dr1", 1);
        Settings.System.all.put("manual_bright_dr1", 60);

        start(); sensor(1000, 30);
        check(VideoSetupManager.mode == 1 && VideoSetupManager.sets == 0 && !f("taken").exists(), "off: the car's screen isn't touched");
        stop(); ClusterManager.last = 0; ClusterManager.silent = true; start(); on(true); Handler.run(20000);
        check(VideoSetupManager.mode == 1 && VideoSetupManager.sets == 0 && ClusterManager.asked > 0, "on, but no reading from the sensor yet: not touched");
        ClusterManager.silent = false;
        sensor(1000, 10);
        int day = VideoSetupManager.level;
        check(VideoSetupManager.mode == 2 && day > 900 && "1,-1,0".equals(Keeper.line(f("taken"))), "a reading: the screen is ours, and what the car had is kept");
        int n = VideoSetupManager.sets;
        for (int i = 0; i < 20; i++) { sensor(262, 6); sensor(1000, 8); }
        check(VideoSetupManager.level == day && VideoSetupManager.sets == n, "20 bridges: not one command");
        int asked = ClusterManager.asked; Handler.run(60000); check(ClusterManager.asked - asked >= 25 && ClusterManager.asked - asked <= 35, "in use: asked for a reading every 2 s (" + (ClusterManager.asked - asked) + " in a minute)");
        // out of a garage, and the sensor goes quiet: not left at the garage's level in daylight
        sensor(259, 120); int dark = VideoSetupManager.level; VideoSetupManager.bright = true; ClusterManager.silent = true; Handler.run(40000);
        check(dark < 400 && VideoSetupManager.level > 700 && Keeper.state.guess, "no answers any more: by the car's own day (" + dark / 10 + " to " + VideoSetupManager.level / 10 + " %)");
        ClusterManager.silent = false; sensor(1000, 20); check(!Keeper.state.guess && VideoSetupManager.level == day, "answers again: by the sensor");
        n = VideoSetupManager.sets;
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
        VideoSetupManager.light = false; Handler.run(32000);   // asked twice a minute
        check(!Keeper.state.supported, "a head unit without the sensor: says so");
        Handler.run(3000); check(VideoSetupManager.mode == 1, "and the brightness is the car's");
        set("warm", true); sensor(257, 90); check(over() != 0 && VideoSetupManager.mode == 1, "warmth works there by itself, as long as there are readings"); set("warm", false); sensor(1000, 70);
        check(Usb.car(new Context()).contains("new light sensor no"), "the log says which kind of car");
        VideoSetupManager.light = true;
        on(false); Handler.run(32000);
        Keeper.prefs(new Context()).edit().putString("curve0", "0:1 60000:1").putInt("fade", 2).putInt("dim", 10).commit(); on(true); sensor(1000, 60);
        check(VideoSetupManager.level == 300, "a black curve: still 30 % in daylight");
        String head = Keeper.line(f(Keeper.LOG));
        check(head != null && head.startsWith("time,reading,light"), "the sensor log is written");
        on(false); Handler.run(2000);
        Keeper.prefs(new Context()).edit().putInt("fade", 1).putInt("dim", 60).commit();
        quiet();
        extras();
        System.out.println(bad == 0 ? "all passed" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
