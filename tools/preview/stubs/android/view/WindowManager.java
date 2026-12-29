package android.view;
import java.util.*;
public class WindowManager {
    public static final WindowManager it = new WindowManager();
    public static final List<View> views = new ArrayList<View>();
    public static int lastType, lastFlags;
    public static class LayoutParams { public static final int MATCH_PARENT = -1; public int gravity, type, flags; public LayoutParams(int w, int h, int t, int f, int p) { type = t; flags = f; } public void setTitle(CharSequence s) { } }
    public void addView(View v, LayoutParams p) { views.add(v); lastType = p.type; lastFlags = p.flags; }
    public void removeView(View v) { views.remove(v); }
    /** a test's: the colour over the screen now */
    public static int over() { for (View v : views) if (v.visibility == View.VISIBLE) return v.background; return 0; }
}
