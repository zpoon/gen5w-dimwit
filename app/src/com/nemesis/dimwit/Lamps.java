package com.nemesis.dimwit;

import android.os.IBinder;

import java.lang.reflect.Method;

/**
 * The car's outside lamps, as its telematics service has them (tm_hscan_service, the one behind the car's own app). Only
 * looked at: one small number per lamp, plain getters. To find the step between day and night, when the headlights
 * come on in shadow and the car dims a little while still saying day.
 */
final class Lamps {
    private static final String P = "com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService";
    private static final String[] GET = { "getAFLS11_HeadLampStatus", "getCGW5_HeadLampStatus", "getCGWCP6_HeadLampStatus",
        "getLeftLowLampStatus", "getRightLowLampStatus", "getLeftFrontLampStatus", "getRightFrontLampStatus", "getLeftRearLampStatus", "getRightRearLampStatus" };
    private static Object service;

    /** all of them, "1 0 0 / 1 1 / 1 1 / 1 1": head lamp (three sources), low beams, front lamps, rear lamps; x: not on this car */
    static synchronized String read() {
        try {
            Class<?> itf = Class.forName(P);
            if (service == null) {
                Object b = Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "tm_hscan_service");
                if (b == null) return "not there";
                service = Class.forName(P + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            }
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < GET.length; i++) {
                String v;
                try { Method m = itf.getMethod(GET[i]); v = String.valueOf(((Number) m.invoke(service)).intValue()); } catch (NoSuchMethodException e) { v = "x"; }
                s.append(i == 0 ? "" : i >= 3 && i % 2 == 1 ? " / " : " ").append(v);
            }
            return s.toString();
        } catch (Throwable t) { service = null; return "not readable (" + Screen.root(t) + ")"; }
    }
}
