package android.os; public class ServiceManager { public static IBinder getService(String n) { return n.equals("com.hkmc.micom.mode") || n.equals("com.hkmc.micom.bcm") ? new IBinder() { } : null; } }
