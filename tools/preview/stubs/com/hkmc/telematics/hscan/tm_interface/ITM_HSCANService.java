package com.hkmc.telematics.hscan.tm_interface;
/** a pretend car's telematics readings: one that follows the shadow, one that never does, one that wanders, and what must not be read */
public interface ITM_HSCANService {
    byte getLampOn(); int getTilt(); int getNoise(); int getVinPart(); String getName(); void setLamp(int v); int getOf(int i);
    abstract class Stub {
        public static boolean shade; public static int n, wrong;
        public static ITM_HSCANService asInterface(android.os.IBinder b) { return new ITM_HSCANService() {
            public byte getLampOn() { return (byte) (shade ? 1 : 0); } public int getTilt() { return 4; } public int getNoise() { return n++ % 3; }
            public int getVinPart() { wrong++; return 1; } public String getName() { wrong++; return ""; } public void setLamp(int v) { wrong++; } public int getOf(int i) { wrong++; return 0; } }; }
    }
}
