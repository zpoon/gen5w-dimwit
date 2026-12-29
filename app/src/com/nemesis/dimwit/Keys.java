package com.nemesis.dimwit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * The ★ keys: a press switches dark road mode (Keeper.road). After Kilowatch's StarKey, confirmed on a US Ioniq 5 260903.
 * As an HMG-API mod the car's own button settings offer "Dimwit: Dark road" (mod.json, star_key) and nothing is set here.
 * As a NEMESIS package the keys are pointed here through the car's mode service, as its button settings do; what a key did
 * before is kept and put back (here, and in preun.sh as the package goes). A press only sends a broadcast in the head unit.
 */
public final class Keys extends BroadcastReceiver {
    static final String ACTION = "com.nemesis.dimwit.action.DARK_ROAD";
    private static final String[] PROP = { "persist.sys.key.custom", "persist.sys.key.swrccustom" };
    /** what the car does with them by default: "None" in its button settings */
    static final String[] NONE = { "com.mobis.intent.action.CUSTOM_SHORTCUT", "com.mobis.intent.action.SWRC_CUSTOM_SHORTCUT" };
    static final String[] NAME = { "Head unit", "Steering wheel" };
    private static final String[] BEFORE = { "starPrev", "wheelPrev" };
    static volatile String said;
    static volatile boolean busy;

    @Override public void onReceive(final Context c, Intent i) {
        if (!ACTION.equals(i.getAction())) return;
        String t = Keeper.road(c, i.hasExtra("on") ? (Boolean) i.getBooleanExtra("on", true) : null);
        if (!i.getBooleanExtra("quiet", false)) toast(c, t);
    }

    /** A held key sends "None" whatever it's set to, and the car's button settings open on that and forget our action. So on a key that's ours, Dimwit opens */
    public static final class Held extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            int k = NONE[0].equals(i.getAction()) ? 0 : NONE[1].equals(i.getAction()) ? 1 : -1;
            if (k < 0 || !isOrderedBroadcast() || i.getIntExtra("com.hkmc.mode.EXTRA_RUNNING_STATE", 0) != 2 || !ours(k)) return;
            try {
                c.startActivity(new Intent(Intent.ACTION_MAIN).setClassName(c, "com.nemesis.dimwit.MainActivity").putExtra("road", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                abortBroadcast();
            } catch (RuntimeException e) { }   // left to the car's page
        }
    }

    static boolean ours(int k) { return ACTION.equals(prop(PROP[k], NONE[k])); }

    /** on a thread of its own: a call into the mode service can hang */
    static void set(final Context c, final int k, final boolean on) {
        if (busy) return;
        busy = true; said = null;
        new Thread() { @Override public void run() {
            try { said = change(c, k, on); } finally { busy = false; }
        } }.start();
    }

    static String change(Context c, int k, boolean on) {
        SharedPreferences p = Keeper.prefs(c);
        try {
            String now = prop(PROP[k], NONE[k]), to = ACTION;
            if (on) { if (!ACTION.equals(now)) p.edit().putString(BEFORE[k], now).commit(); }
            else {
                if (!ACTION.equals(now)) return null;   // set to something else since: theirs
                to = p.getString(BEFORE[k], NONE[k]);
                if (to == null || to.isEmpty() || to.equals(ACTION)) to = NONE[k];
            }
            tell(k, to);
            return to.equals(prop(PROP[k], NONE[k])) ? null : "The car didn't take it. Try its own button settings.";
        } catch (Throwable t) { return "Couldn't change the key: " + Screen.root(t); }
    }

    /** once at each start: after an update only the property says so (post.sh), and the mode service has to know too */
    static void keep() {
        for (int k = 0; k < 2; k++) if (ours(k)) try { tell(k, ACTION); } catch (Throwable t) { said = "★ key: " + Screen.root(t); }
    }

    private static void tell(int k, String action) throws Exception {
        Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "com.hkmc.micom.mode");
        if (b == null) throw new IllegalStateException("the car's mode service isn't running");
        Object s = Class.forName("com.hkmc.mode.IModeManager$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
        Class<?> api = Class.forName("com.hkmc.mode.IModeManager");
        if (k == 0) api.getMethod("setCustomKey", String.class).invoke(s, action);
        else api.getMethod("setKey", int.class, String.class).invoke(s, 5, action);   // 5: the wheel's
    }

    /** whether this is the HMG-API mod: hmgapid answers whoami with a mod's id only to that mod's own app */
    static volatile boolean mod, known;
    static void who() {
        Process x = null;
        try {
            if (!new java.io.File("/system/bin/hmgapid").exists()) { known = true; return; }
            x = Runtime.getRuntime().exec(new String[] { "/system/bin/hmgapid", "whoami" });
            x.getOutputStream().close();
            BufferedReader r = new BufferedReader(new InputStreamReader(x.getInputStream()));
            String l = r.readLine();
            int code = x.waitFor();
            mod = code == 0 && l != null && l.trim().equals("dimwit");
            known = code == 0 || code == 13;   // 13: not allowed, its answer to an app that isn't a mod's; else it isn't up yet
        } catch (Exception e) { } finally { if (x != null) x.destroy(); }
    }

    static String prop(String n, String none) {
        try { return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class).invoke(null, n, none); } catch (Throwable t) { return none; }
    }

    static void toast(Context c, String text) {
        c.sendBroadcast(new Intent("com.hkmc.intent.action.TOAST").putExtra("com.hkmc.intent.extra.TOAST_MESSAGE", text).putExtra("com.hkmc.intent.extra.TOAST_POPUPSHOWING", true));
    }
}
