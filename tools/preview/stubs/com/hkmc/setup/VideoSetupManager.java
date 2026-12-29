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
    public static int dim, dims;
    public int getDim() { return dim; }
    public void setDim(int d) { dim = d; dims++; }
    public Boolean getIlluminateStatus() { return true; }
}
