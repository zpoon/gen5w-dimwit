package com.nemesis.dimwit;

import android.os.IBinder;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;

/**
 * Gives the screen back to the car without the app: run by app_process from the packages' scripts as the app is
 * removed or turned off (package/scripts/preun.sh, dimwit/svc/guard.sh).
 *   CLASSPATH=<apk> app_process /system/bin com.nemesis.dimwit.Restore <the app's files folder>
 * Reads "taken" (what the car had: mode, level, light or dark look), sets it back, and writes "released" so a last tick of the app doesn't
 * take the screen again. No "taken": nothing was changed, nothing is done.
 */
public final class Restore {
    public static void main(String[] a) {
        String said;
        try {
            File taken = new File(a[0], Keeper.TAKEN);
            if (!taken.exists()) { System.out.println("nothing to put back"); return; }
            BufferedReader r = new BufferedReader(new FileReader(taken));
            String l = r.readLine();
            r.close();
            try { new FileOutputStream(new File(a[0], Keeper.RELEASED)).close(); } catch (Exception e) { }   // another user's folder: carry on
            Thread.sleep(500);   // a step of the app that had begun already
            String n = (String) Class.forName("com.hkmc.Service").getField("VIDEOSETUP_SERVICE").get(null);
            Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, n);
            Object v = Class.forName("com.hkmc.setup.IVideoSetupService$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> k = Class.forName("com.hkmc.setup.IVideoSetupService");
            int[] was = was(l);
            if (was[0] == Screen.PAIR) {
                k.getMethod("setDimmingBrightness", int.class, int.class).invoke(v, 2, was[1] & 255);
                k.getMethod("setDimmingBrightness", int.class, int.class).invoke(v, 1, was[1] >> 8);
            } else if (!Boolean.TRUE.equals(k.getMethod("isNewLightSensorOn").invoke(v))) was[0] = 0;   // it has no such mode
            if (was[0] == Screen.HAND) k.getMethod("setManualBrightness", int.class).invoke(v, was[1] * 10);
            if (was[0] == Screen.AUTO || was[0] == Screen.HAND) k.getMethod("setNewBrightnessSettingOption", int.class).invoke(v, was[0]);
            if (was[2] >= 0) k.getMethod("setDim", int.class).invoke(v, was[2]);
            if (was[3] >= 1) {
                String sn = (String) Class.forName("com.hkmc.Service").getField("SYSTEM_SERVICE").get(null);
                Object sb = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, sn);
                Object sys = Class.forName("com.hkmc.micom.ISystemService$Stub").getMethod("asInterface", IBinder.class).invoke(null, sb);
                Class.forName("com.hkmc.micom.ISystemService").getMethod("setRheostatLevel", int.class).invoke(sys, was[3]);
            }
            taken.delete();
            said = "the screen is the car's again";
        } catch (Throwable t) { said = "couldn't put the screen back: " + Screen.root(t) + ". Turn \"Brightness Auto-Adjusts\" on in the car's display settings"; }
        System.out.println(said);
    }

    /** "mode,level,look" and maybe ",cluster" as noted before we changed it; mode 3: level is both of the older cars' levels (Screen.pair). Mode 0 and look -1: not ours. Not readable: the car's own automatic, both */
    static int[] was(String s) {
        try {
            String[] x = s.trim().split(",");
            int m = Integer.parseInt(x[0]), l = Integer.parseInt(x[1]), d = Integer.parseInt(x[2]), c = x.length > 3 ? Integer.parseInt(x[3]) : -1;
            if (c < 1 || c > 21) c = -1;
            if (d < 0 || d > 3) d = -1;
            if (m == 0 && (d >= 0 || c >= 0)) return new int[] { 0, -1, d, c };
            if (m == Screen.HAND && l >= 1 && l <= 100) return new int[] { m, l, d, c };
            if (m == Screen.PAIR && l >= 0 && l <= 65535) return new int[] { m, l, d, c };
            if (m == Screen.AUTO) return new int[] { m, -1, d, c };
        } catch (RuntimeException e) { }
        return new int[] { Screen.AUTO, -1, 0, -1 };
    }
}
