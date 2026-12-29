package android.content;
import java.io.File;
import java.util.*;
public class Context {
    public static final int MODE_PRIVATE = 0;
    public static File files = new File(System.getProperty("java.io.tmpdir"), "dimwit-test");
    static final Map<String, SharedPreferences> all = new HashMap<String, SharedPreferences>();
    /** a test's: the receivers, and what was started */
    public static final List<BroadcastReceiver> receivers = new ArrayList<BroadcastReceiver>();
    public static void broadcast(Intent i) { for (BroadcastReceiver r : new ArrayList<BroadcastReceiver>(receivers)) r.onReceive(new Context(), i); }
    public SharedPreferences getSharedPreferences(String n, int m) { SharedPreferences p = all.get(n); if (p == null) all.put(n, p = new SharedPreferences()); return p; }
    public ContentResolver getContentResolver() { return new ContentResolver(); }
    public File getFilesDir() { files.mkdirs(); return files; }
    public Context getApplicationContext() { return this; }
    public static final String WINDOW_SERVICE = "window";
    public Object getSystemService(String n) { return android.view.WindowManager.it; }
    public static String toast; public void sendBroadcast(Intent i) { if (i.said != null) toast = i.said; } public void startActivity(Intent i) { }
    public Object startService(Intent i) { return null; }
    public Intent registerReceiver(BroadcastReceiver r, IntentFilter f, String p, android.os.Handler h) { receivers.add(r); return null; }
    public void unregisterReceiver(BroadcastReceiver r) { receivers.remove(r); }
}
