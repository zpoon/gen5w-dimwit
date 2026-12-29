package android.os; public class ServiceManager { public static IBinder getService(String n) { return n.equals("com.hkmc.micom.mode") ? new IBinder() { } : null; } }
