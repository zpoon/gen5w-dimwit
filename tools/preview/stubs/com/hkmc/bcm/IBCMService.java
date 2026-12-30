package com.hkmc.bcm;
/** a pretend car: switched on or off */
public interface IBCMService {
    boolean getIGNStatus();
    class Stub implements IBCMService {
        public static boolean on = true; public static int asked;
        public static IBCMService asInterface(android.os.IBinder b) { return new Stub(); }
        public boolean getIGNStatus() { asked++; return on; }
    }
}
