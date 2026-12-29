package com.hkmc.cluster;
public class ClusterManager {
    public static int last, asked;
    public ClusterManager(android.content.Context c) { }
    public int getBrightnessSensorSingalValue() { return last; }
    public void requestBrightnessSensorValue() { asked++; }
}
