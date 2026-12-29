package com.nemesis.dimwit;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The shadow test: does anything the car tells its head unit change when its sensor is in shadow? The lights come on and the
 * screens dim a little there while the car still says day. Every plain number and yes or no that its services hold is read, in full
 * light, in shadow and in full light again, and what they announce by themselves is listened to. Only while the owner runs it.
 * Reading only: getters without arguments, checked in the 260903 firmware to send nothing on, and one question to the screen's
 * controller (its brightness now). Nothing with text or raw bytes, which is where numbers that belong to one car would be.
 */
final class Finder {
    private static final String[][] FROM = {     // short name, service (a name in com.hkmc.Service, or the service's own), interface
        { "sys", "SYSTEM_SERVICE", "com.hkmc.micom.ISystemService" }, { "screen", "VIDEOSETUP_SERVICE", "com.hkmc.setup.IVideoSetupService" },
        { "body", "BCM_SERVICE", "com.hkmc.bcm.IBCMService" }, { "air", "DATC_SERVICE", "com.hkmc.datc.IDATCService" },
        { "cluster", "CLUSTER_SERVICE", "com.hkmc.cluster.IClusterService" }, { "car", "tm_hscan_service", "com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService" } };
    private static final String NOT = "(?i).*(vin|serial|odo|mileage|key|phone|modem|stolen|panic).*";
    static final String FILE = "shadow.txt";
    static final int SECONDS = 8;
    static int gap = 1000;        // a look a second (the test is quicker)

    /** 0 nothing yet, 1 to 3: how many of the three are done; busy: seconds left of the one that runs, or -1 */
    static volatile int done, busy = -1;
    /** the answer, a line each */
    static volatile List<String> found = new ArrayList<String>();
    private static final List<Map<String, Set<String>>> seen = new ArrayList<Map<String, Set<String>>>();
    private static final Map<String, String> heard = new ConcurrentHashMap<String, String>();
    private static final List<Object> kept = new ArrayList<Object>();      // our ears, held on to
    private static final Map<String, Object> services = new TreeMap<String, Object>();
    private static final Set<String> trouble = new TreeSet<String>();

    static synchronized void run(final Context c, final int step) {
        if (busy >= 0 || step > done + 1) return;
        busy = SECONDS;
        if (step == 1) { done = 0; seen.clear(); found = new ArrayList<String>(); }
        new Thread("dimwit-shadow") { @Override public void run() {
            Map<String, Set<String>> all = new TreeMap<String, Set<String>>();
            try {
                connect();
                for (int i = SECONDS; i > 0; i--) {
                    busy = i;
                    long t = android.os.SystemClock.elapsedRealtime();
                    sample(all);
                    Thread.sleep(Math.max(gap / 20, gap - (android.os.SystemClock.elapsedRealtime() - t)));
                }
            } catch (Throwable t) { trouble.add(Screen.root(t)); }
            while (seen.size() >= step) seen.remove(seen.size() - 1);
            seen.add(all);
            if (step == 3) { found = compare(seen.get(0), seen.get(1), seen.get(2)); save(c); }
            busy = -1; done = step;
        } }.start();
    }

    /** what had one set of values in full light, others in shadow, and the first again after: the steadiest first */
    static List<String> compare(Map<String, Set<String>> a, Map<String, Set<String>> b, Map<String, Set<String>> c) {
        List<String> sure = new ArrayList<String>(), maybe = new ArrayList<String>();
        for (Map.Entry<String, Set<String>> e : b.entrySet()) {
            Set<String> x = a.get(e.getKey()), y = e.getValue(), z = c.get(e.getKey());
            if (x == null || z == null) continue;
            Set<String> both = new TreeSet<String>(x); both.addAll(z);
            Set<String> same = new TreeSet<String>(both); same.retainAll(y);
            if (!same.isEmpty()) continue;
            String s = e.getKey() + "  " + few(x) + " > " + few(y) + " > " + few(z);
            if (both.size() == 1 && y.size() == 1) sure.add(s); else maybe.add(s + "  ?");
        }
        sure.addAll(maybe);
        return sure;
    }

    private static String few(Set<String> v) { return v.size() > 3 ? v.iterator().next() + ".." : v.toString().replaceAll("[\\[\\] ]", ""); }

    private static synchronized void connect() {
        for (String[] f : FROM) if (!services.containsKey(f[0])) try {
            String name = f[1];
            if (name.endsWith("_SERVICE")) name = (String) Class.forName("com.hkmc.Service").getField(name).get(null);
            Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
            if (b == null) { trouble.add(f[0] + ": not there"); continue; }
            services.put(f[0], Class.forName(f[2] + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b));
            if (f[0].equals("body")) ear(f, "com.hkmc.bcm.IBCMListener", "registerBCMListener", true);
            if (f[0].equals("sys")) ear(f, "com.hkmc.micom.ISystemListener", "addListener", false);
            if (f[0].equals("screen")) ear(f, "com.hkmc.setup.IVideoSetupListener", "addListener", false);
        } catch (Throwable t) { trouble.add(f[0] + ": " + Screen.root(t)); }
    }

    private static void ear(String[] f, String listener, String method, boolean token) throws Exception {
        Class<?> itf = Class.forName(listener), stub = Class.forName(listener + "$Stub"), service = Class.forName(f[2]);
        Ear e = new Ear(f[0], (String) field(stub, "DESCRIPTOR"));
        for (Method m : itf.getMethods()) try { if (m.getParameterTypes().length > 0 && plain(m)) { e.calls.put((Integer) field(stub, "TRANSACTION_" + m.getName()), m); } } catch (NoSuchFieldException x) { }
        kept.add(e);
        Object ours = stub.getMethod("asInterface", IBinder.class).invoke(null, e);
        if (token) { Binder t = new Binder(); kept.add(t); service.getMethod(method, itf, IBinder.class).invoke(services.get(f[0]), ours, t); }
        else service.getMethod(method, itf).invoke(services.get(f[0]), ours);
    }

    private static Object field(Class<?> c, String n) throws Exception { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(null); }

    /** only whole numbers and yes or no, and no name that could belong to one car */
    private static boolean plain(Method m) {
        for (Class<?> p : m.getParameterTypes()) if (p != int.class && p != boolean.class && p != byte.class) return false;
        return !m.getName().matches(NOT);
    }

    static boolean asks(Method m) {
        Class<?> r = m.getReturnType();
        return m.getParameterTypes().length == 0 && r.isPrimitive() && r != void.class && m.getName().matches("(get|is|has)[A-Z_].*") && !m.getName().matches(NOT);
    }

    private static void sample(Map<String, Set<String>> to) {
        for (String[] f : FROM) {
            Object s = services.get(f[0]);
            if (s == null) continue;
            try {
                if (f[0].equals("screen")) Class.forName(f[2]).getMethod("requestCurrentBrightness").invoke(s);
                for (Method m : Class.forName(f[2]).getMethods()) if (asks(m)) try { put(to, f[0] + "." + m.getName(), String.valueOf(m.invoke(s))); } catch (java.lang.reflect.InvocationTargetException e) { }
            } catch (Throwable t) { trouble.add(f[0] + ": " + Screen.root(t)); }
        }
        for (Map.Entry<String, String> e : heard.entrySet()) put(to, e.getKey(), e.getValue());
    }

    private static void put(Map<String, Set<String>> to, String k, String v) {
        Set<String> s = to.get(k);
        if (s == null) to.put(k, s = new TreeSet<String>());
        if (s.size() < 9) s.add(v);
    }

    static int watched() { return seen.isEmpty() ? 0 : seen.get(0).size(); }

    private static void save(Context c) {
        StringBuilder s = new StringBuilder("watched " + watched() + "\n");
        for (String l : found) s.append(l).append('\n');
        for (String l : trouble) s.append("not read: ").append(l).append('\n');
        try { FileOutputStream o = new FileOutputStream(new File(c.getFilesDir(), FILE)); try { o.write(s.toString().getBytes("UTF-8")); } finally { o.close(); } }
        catch (Exception e) { Log.w("Dimwit", "shadow", e); }
    }

    private static final class Ear extends Binder {
        final Map<Integer, Method> calls = new TreeMap<Integer, Method>();
        private final String from, desc;
        Ear(String from, String desc) { this.from = from; this.desc = desc; attachInterface(null, desc); }

        @Override protected boolean onTransact(int c, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (c == INTERFACE_TRANSACTION) { reply.writeString(desc); return true; }
            if (c < FIRST_CALL_TRANSACTION || c > LAST_CALL_TRANSACTION) return super.onTransact(c, data, reply, flags);
            Method m = calls.get(c);
            if (m != null) try {
                data.enforceInterface(desc);
                StringBuilder s = new StringBuilder();
                for (int i = 0; i < m.getParameterTypes().length; i++) s.append(i == 0 ? "" : "/").append(data.readInt());
                heard.put(from + "." + m.getName(), s.toString());
            } catch (RuntimeException e) { Log.w("Dimwit", "shadow", e); }
            CarReply.answer(data, reply);      // the ignored calls too, or the car's own system falls over
            return true;
        }
    }
}
