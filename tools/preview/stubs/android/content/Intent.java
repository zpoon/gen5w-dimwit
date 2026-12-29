package android.content;
public class Intent {
    public static final String ACTION_SCREEN_ON = "android.intent.action.SCREEN_ON";
    private String a; private int v = -1;
    public Intent(Context c, Class<?> k) { } public Intent(String a) { this.a = a; }
    public String getAction() { return a; }
    public int getIntExtra(String k, int d) { return "VALUE".equals(k) && v >= 0 ? v : d; }
    public Intent putExtra(String k, int v) { this.v = v; return this; }
}
