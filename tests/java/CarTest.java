package com.nemesis.evenlight;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.provider.Settings;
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
        check(VideoSetupManager.mode == 2 && day > 900 && "1,60".equals(Keeper.line(f("taken"))), "a reading: the screen is ours, and what the car had is kept");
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
        VideoSetupManager.light = true;
        on(false); Handler.run(2000);
        Keeper.prefs(new Context()).edit().putString("curve0", "0:1 60000:1").putInt("fade", 2).putInt("dim", 10).commit(); on(true); sensor(1000, 60);
        check(VideoSetupManager.level == 300, "a black curve: still 30 % in daylight");
        String head = Keeper.line(f(Keeper.LOG));
        check(head != null && head.startsWith("time,reading,light"), "the sensor log is written");
        System.out.println(bad == 0 ? "all passed" : bad + " FAILED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
