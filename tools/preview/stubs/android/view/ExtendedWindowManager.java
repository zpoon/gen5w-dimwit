package android.view;
/** a test's: tells who is listening */
public class ExtendedWindowManager {
    public static WindowVisibilityListener listener;
    public ExtendedWindowManager(android.content.Context c) { }
    public void registerWindowVisibilityListener(WindowVisibilityListener l) { listener = l; }
    public abstract static class WindowVisibilityListener { public void notifyWindowVisibility(android.content.ComponentName c, boolean visible) { } }
}
