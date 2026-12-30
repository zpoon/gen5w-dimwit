package android.content;
public class Intent {
    public static final String ACTION_SCREEN_ON = "android.intent.action.SCREEN_ON", ACTION_SCREEN_OFF = "android.intent.action.SCREEN_OFF";
    private String a; private int v = -1;
    public Intent(Context c, Class<?> k) { } public Intent(String a) { this.a = a; }
    public String getAction() { return a; }
    public int getIntExtra(String k, int d) { return "VALUE".equals(k) && v >= 0 ? v : d; }
    private final java.util.Map<String, Boolean> flags = new java.util.HashMap<String, Boolean>(); public String said;
    public static final String ACTION_MAIN = "m", CATEGORY_LAUNCHER = "l"; public static final int FLAG_ACTIVITY_NEW_TASK = 1, FLAG_ACTIVITY_CLEAR_TOP = 2, FLAG_ACTIVITY_SINGLE_TOP = 4;
    public Intent putExtra(String k, boolean v) { flags.put(k, v); return this; } public Intent putExtra(String k, String v) { said = v; return this; }
    public boolean hasExtra(String k) { return flags.containsKey(k); } public boolean getBooleanExtra(String k, boolean d) { Boolean v = flags.get(k); return v == null ? d : v; }
    public Intent setClassName(Context c, String n) { return this; } public Intent addFlags(int f) { return this; }
    public Intent putExtra(String k, int v) { this.v = v; return this; }
}
