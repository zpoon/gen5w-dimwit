package com.hkmc.cluster;
public class ClusterManager {
    public static int last, asked;
    public ClusterManager(android.content.Context c) { }
    public int getBrightnessSensorSingalValue() { return last; }
    /** as a US EV6 does (2026-12-29): it tells its reading when it's asked, not by itself */
    public static boolean silent;
    public void requestBrightnessSensorValue() { asked++; if (!silent) android.content.Context.broadcast(new android.content.Intent("com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT").putExtra("VALUE", last)); }
}
