package com.nemesis.dimwit;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;

/**
 * The head unit's own screen brightness (com.hkmc.setup.VideoSetupManager) and light sensor (com.hkmc.cluster.ClusterManager),
 * by name, as the car's display settings use them. Review: notes/brightness.md. Only these are ever set:
 *   setNewBrightnessSettingOption(1 automatic | 2 by hand), setManualBrightness(level x 10), setDim(0 to 3)
 * and on a car with the older sensor (a US 2023 Ioniq 5 SEL is one): setDimmingDayBrightness, setDimmingNightBrightness
 * and, only with the owner's switch for it: setRheostatLevel, the light level of the instrument cluster.
 * Calls can wait on the car's services: never on the main thread.
 */
final class Screen {
    static final int AUTO = 1, HAND = 2;
    /** ours, not the car's: the older way, one level for day and one for night (pair) */
    static final int PAIR = 3;
    static volatile String error;

    private final Object video, cluster, filter, car;
    private static Object sys;

    Screen(Context c) {
        video = make(c, "com.hkmc.setup.VideoSetupManager");
        cluster = make(c, "com.hkmc.cluster.ClusterManager");
        String e = error;
        filter = make(c, "com.hkmc.bluelight.BluelightManager");
        car = make(c, "com.hkmc.micom.VehicleInfoManager");
        error = e;   // not every unit has these
    }

    private static Object make(Context c, String name) {
        try { return Class.forName(name).getConstructor(Context.class).newInstance(c.getApplicationContext()); }
        catch (Throwable t) { error = name.substring(name.lastIndexOf('.') + 1) + ": " + root(t); return null; }
    }

    static String root(Throwable t) {
        while (t.getCause() != null && (t instanceof InvocationTargetException || t.getMessage() == null)) t = t.getCause();
        return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
    }

    private static Object call(Object o, String m, int... v) {
        if (o == null) return null;
        try {
            String key = o.getClass().getName() + "." + m + v.length;
            java.lang.reflect.Method f = found.get(key);     // looking one up costs more than calling it
            if (f == null) found.put(key, f = v.length == 0 ? o.getClass().getMethod(m) : o.getClass().getMethod(m, int.class));
            if (v.length == 0) return f.invoke(o);
            f.invoke(o, v[0]);
            return Boolean.TRUE;
        } catch (Throwable t) { error = m + ": " + root(t); return null; }
    }

    private static final java.util.Map<String, java.lang.reflect.Method> found = new java.util.concurrent.ConcurrentHashMap<String, java.lang.reflect.Method>();

    /** which kind of car it is doesn't change while it runs: asked twice a minute, and more at a start, when the car may not know yet */
    private static final int KEEP_MS = 30000, START_MS = 60000;
    private final long made = android.os.SystemClock.elapsedRealtime();
    private final java.util.Map<String, Object[]> traits = new java.util.HashMap<String, Object[]>();

    private synchronized Object trait(String m) {
        long now = android.os.SystemClock.elapsedRealtime();
        Object[] k = traits.get(m);
        if (k != null && now - (Long) k[1] < (now - made < START_MS ? 2000 : KEEP_MS)) return k[0];
        Object v = call(video, m);
        if (v != null) traits.put(m, new Object[] { v, now });   // no answer isn't one to keep
        return v;
    }

    private static int number(Object v, int none) { return v instanceof Integer ? (Integer) v : none; }

    /** this head unit sets its screen by the car's light sensor, the kind these calls are for */
    boolean supported() { return Boolean.TRUE.equals(trait("isNewLightSensorOn")); }

    /** the day and the night level, day * 256 + night, in the car's own numbers; -1 not readable */
    int pair() {
        int d = number(trait("getDimmingDayBrightness"), -1), n = number(trait("getDimmingNightBrightness"), -1);
        return d < 0 || n < 0 || d > 255 || n > 255 ? -1 : d << 8 | n;
    }

    /** Sets both. The one in use last: the display goes by the last it was told */
    boolean pair(int v) {
        if (v < 0 || v > 65535) return false;
        int look = look();
        boolean day = look == 1 || look != 2 && !Boolean.FALSE.equals(day());
        String[] m = { "setDimmingDayBrightness", "setDimmingNightBrightness" };
        int[] x = { v >> 8, v & 255 };
        return call(video, m[day ? 1 : 0], x[day ? 1 : 0]) != null & call(video, m[day ? 0 : 1], x[day ? 0 : 1]) != null;
    }

    int mode() { return number(call(video, "getNewBrightnessSettingOption"), -1); }

    boolean mode(int m) { return (m == AUTO || m == HAND) && call(video, "setNewBrightnessSettingOption", m) != null; }

    /** 1 to 100, the level last set by hand; -1 not known */
    int level() { int v = number(call(video, "getLastManualBrightLevel"), -1); return v < 10 || v > 1000 ? -1 : v / 10; }

    /** the car's own lowest, 1 to 100 */
    int least() { int v = number(trait("getMinManualBrightLevel"), 10) / 10; return v < 1 || v > 60 ? 1 : v; }

    boolean level(int v) { return v >= 1 && v <= 100 && call(video, "setManualBrightness", v * 10) != null; }

    /** what the car's services say of its brightness, to find its slider */
    void levels(java.util.Map<String, String> to) {
        String e = error;      // not every unit has them all, and that's no trouble
        for (String m : new String[] { "getBright", "getLastManualBrightLevel", "getDimmingDayBrightness", "getDimmingNightBrightness", "getLast2wayUserGain", "getLast2wayUserOffset" }) {
            int v = number(call(video, m), Integer.MIN_VALUE); if (v != Integer.MIN_VALUE) to.put("(" + m + ")", String.valueOf(v));
        }
        int k = cluster(); if (k >= 0) to.put("(cluster)", String.valueOf(k));
        error = e;
    }

    /** the light or dark look: 0 automatic, 1 day, 2 night, 3 automatic too; -1 not known. CarPlay and Android Auto follow it */
    int look() { return number(call(video, "getDim"), -1); }

    boolean look(int v) { return v >= 0 && v <= 3 && call(video, "setDim", v) != null; }

    /** the instrument cluster's highest light level (the lowest is 1), as the car's Vehicle settings have it; -1: this car lets no app set it */
    int clusterMost() { int k = number(call(car, "getAvailableRheostatLevel"), 0); return k == 1 ? 20 : k == 2 ? 21 : -1; }

    int cluster() { int v = number(call(car, "getRheostatLevel"), -1); return v < 1 || v > 21 ? -1 : v; }

    boolean cluster(int v) { return v >= 1 && v <= 21 && call(car, "setRheostatLevel", v) != null; }

    /** the car's own blue light filter is switched on (it's off over CarPlay and Android Auto) */
    boolean ownFilter() { return number(call(filter, "isEnable"), 0) == 1; }

    /** the car's own idea of day (true) or night, for the log; null not known */
    Boolean day() { Object v = call(video, "getIlluminateStatus"); return v instanceof Boolean ? (Boolean) v : null; }

    /** the light sensor's reading, please: it comes as a broadcast (Keeper.SENSOR). What the car's service has kept may be hours old, so that isn't used */
    void ask() { call(cluster, "requestBrightnessSensorValue"); }

    private static Object body;

    /** false: the car is switched off; null not readable (the body control service's getIGNStatus, a plain getter) */
    static synchronized Boolean ignition() {
        try {
            if (body == null) {
                String n = (String) Class.forName("com.hkmc.Service").getField("BCM_SERVICE").get(null);
                Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, n);
                if (b == null) return null;
                body = Class.forName("com.hkmc.bcm.IBCMService$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            }
            return (Boolean) Class.forName("com.hkmc.bcm.IBCMService").getMethod("getIGNStatus").invoke(body);
        } catch (Throwable t) { body = null; return null; }   // without it Dimwit goes on as usual
    }

    /** true in Park, false not, null not readable (the system service's getGearPStatus, a plain getter) */
    static synchronized Boolean park() {
        try {
            if (sys == null) {
                String n = (String) Class.forName("com.hkmc.Service").getField("SYSTEM_SERVICE").get(null);
                Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, n);
                if (b == null) return null;
                sys = Class.forName("com.hkmc.micom.ISystemService$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            }
            return (Integer) Class.forName("com.hkmc.micom.ISystemService").getMethod("getGearPStatus").invoke(sys) == 1;
        } catch (Throwable t) { error = "gear: " + root(t); sys = null; return null; }
    }
}
