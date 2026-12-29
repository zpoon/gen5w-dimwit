package com.hkmc.setup;
/** a pretend car, for the tests: its screen follows the light at once while on automatic */
public class VideoSetupManager {
    public static int mode = 1, level = 600, sets;
    public static boolean light = true, stubborn;   // stubborn: something else keeps turning automatic back on
    public VideoSetupManager(android.content.Context c) { }
    public boolean isNewLightSensorOn() { return light; }
    public int getNewBrightnessSettingOption() { return mode; }
    public void setNewBrightnessSettingOption(int m) { if (m != 1 && m != 2) throw new RuntimeException("mode " + m); mode = stubborn ? 1 : m; }
    public int getLastManualBrightLevel() { return level; }
    public int getMinManualBrightLevel() { return 10; }
    public void setManualBrightness(int v) { if (v < 10 || v > 1000) throw new RuntimeException("level " + v); level = v; sets++; }
    /** the older kind: a day and a night level, 0 to 20; -1: this car has none */
    public static int dayLevel = -1, nightLevel = -1; public static boolean bright = true;
    public int getDimmingDayBrightness() { return dayLevel; } public int getDimmingNightBrightness() { return nightLevel; }
    public void setDimmingDayBrightness(int v) { check(v); dayLevel = v; sets++; } public void setDimmingNightBrightness(int v) { check(v); nightLevel = v; sets++; }
    private static void check(int v) { if (v < 0 || v > 20) throw new RuntimeException("level " + v); }
    public static int dim, dims, under;   // under: how dark the window over it was as it switched
    public int getDim() { return dim; }
    public void setDim(int d) { dim = d; dims++; under = android.view.WindowManager.over() >>> 24; }
    public Boolean getIlluminateStatus() { return bright; }
}
