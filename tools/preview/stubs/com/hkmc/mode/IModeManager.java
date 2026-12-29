package com.hkmc.mode;
import android.os.SystemProperties;
/** the pretend car's mode service: keeps what a key does */
public interface IModeManager {
    void setCustomKey(String a); void setKey(int k, String a);
    class Stub { public static IModeManager asInterface(android.os.IBinder b) { return new IModeManager() {
        public void setCustomKey(String a) { SystemProperties.all.put("persist.sys.key.custom", a); }
        public void setKey(int k, String a) { if (k == 5) SystemProperties.all.put("persist.sys.key.swrccustom", a); }
    }; } }
}
