package com.nemesis.dimwit;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

/** Saves the sensor log to a USB drive, as the app itself (WRITE_EXTERNAL_STORAGE gives it the media_rw group on these units) */
final class Usb {
    private static final String[] ROOTS = { "/storage/usb0", "/storage/usb1", "/storage/usb2", "/mnt/media_rw/usb0", "/mnt/media_rw/usb1" };

    static String save(Context c) {
        for (String r : ROOTS) {
            File root = new File(r), dir = new File(root, "Dimwit");
            if (!root.isDirectory() || !dir.mkdirs() && !dir.isDirectory()) continue;
            int n = 0;
            for (String f : new String[] { Keeper.LOG_OLD, Keeper.LOG, Keeper.SLIDER, Finder.FILE }) {
                File src = new File(c.getFilesDir(), f);
                if (!src.exists()) continue;
                try { copy(src, new File(dir, f)); n++; } catch (IOException e) { return "Couldn't write to the USB drive"; }
            }
            if (n > 0) try { FileOutputStream o = new FileOutputStream(new File(dir, "car.txt")); try { o.write(car(c).getBytes("UTF-8")); o.getFD().sync(); } finally { o.close(); } } catch (IOException e) { }
            try { Runtime.getRuntime().exec("sync").waitFor(); } catch (Exception e) { }
            return n == 0 ? "Nothing to save yet" : "Saved. You can take the drive out";
        }
        return "No USB drive found";
    }

    /** which model and firmware, and what this head unit can do: nothing that tells one car from another of its kind */
    static String car(Context c) {
        Keeper.State s = Keeper.state;
        return "model " + prop("ro.mobis.targetdir") + "\nfirmware " + prop("ro.build.product") + "\nnew light sensor " + (s.supported ? "yes" : "no")
            + "\nolder day and night levels " + (s.both < 0 ? "none" : (s.both >> 8) + " and " + (s.both & 255)) + "\nreading " + s.raw + (s.guess ? " (not used: going by day and night)" : "") + "\ncluster light levels " + s.clusterMost + "\ncamera service " + (!s.warmOn ? "not asked" : s.cameraKnown ? "yes" : "no") + "\nlast problem " + Screen.error + "\n" + s.brights;
    }

    private static String prop(String n) {
        try { return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class).invoke(null, n); } catch (Throwable t) { return ""; }
    }

    private static void copy(File a, File b) throws IOException {
        FileInputStream in = new FileInputStream(a);
        try {
            FileOutputStream out = new FileOutputStream(b);
            try { byte[] x = new byte[16384]; int n; while ((n = in.read(x)) > 0) out.write(x, 0, n); out.getFD().sync(); } finally { out.close(); }
        } finally { in.close(); }
    }
}
