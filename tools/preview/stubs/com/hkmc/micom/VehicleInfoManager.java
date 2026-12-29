package com.hkmc.micom;
/** the pretend car's cluster light: kind 1 has levels 1 to 20 */
public class VehicleInfoManager {
    public static int kind, level = 8, sets, off;
    public VehicleInfoManager(android.content.Context c) { }
    public int getAvailableRheostatLevel() { return kind; } public int getRheostatLevel() { return level; }
    public void setRheostatLevel(int v) { if (v < 1 || v > 20) throw new RuntimeException("cluster " + v); level = v - off; sets++; }
}
