package com.hkmc.pgs;
/** the car's own class, to compile against only: never in the app. The calls Cameras answers */
public class PgsStatusListener {
    public void onRearViewStatusChanged(boolean on) { }
    public void onAvmStatus(AvmStatus s) { }
    public void onRVMViewStatusChanged(int view) { }
    public void onDRVMStatusChanged(boolean on) { }
    public void onExtendCameraOnOffStatusChanged(boolean on) { }
}
