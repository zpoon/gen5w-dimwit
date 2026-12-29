package com.nemesis.dimwit;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import java.lang.reflect.Field;

/**
 * Whether the car's outside lights are on, from its body control service (IBCMListener.onLampStatusChanged: tail, head, fog,
 * hazard; the service tells what it has on registering, then each change). Only listened to. In shadow the car puts its lights on
 * and dims its screens a little while still saying day, and this may be the way to see that. As Kilowatch does for the charge port.
 */
final class Lamps {
    private static volatile String now, error;
    private static volatile boolean listening;
    private static long tried = -100000;
    private static IBinder token;

    /** "tail 1, head 1"; or why it isn't known; null: nothing said yet */
    static String state() { return error != null ? error : now; }

    static synchronized void listen(long time) {
        if (listening || time - tried < 30000) return;
        tried = time;
        try {
            String name = (String) Class.forName("com.hkmc.Service").getField("BCM_SERVICE").get(null);
            final IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
            if (b == null) { error = "body control service not there"; return; }
            Object service = Class.forName("com.hkmc.bcm.IBCMService$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Class<?> itf = Class.forName("com.hkmc.bcm.IBCMListener"), stub = Class.forName("com.hkmc.bcm.IBCMListener$Stub");
            String desc = (String) field(stub, "DESCRIPTOR");
            Object ours = stub.getMethod("asInterface", IBinder.class).invoke(null, new Ear(desc, (Integer) field(stub, "TRANSACTION_onLampStatusChanged")));
            token = new Binder();
            Class.forName("com.hkmc.bcm.IBCMService").getMethod("registerBCMListener", itf, IBinder.class).invoke(service, ours, token);
            listening = true; error = null;
            b.linkToDeath(new IBinder.DeathRecipient() { @Override public void binderDied() { listening = false; now = null; } }, 0);
        } catch (Throwable t) { error = "lamps not readable: " + Screen.root(t); }
    }

    private static Object field(Class<?> c, String n) throws Exception { Field f = c.getDeclaredField(n); f.setAccessible(true); return f.get(null); }

    private static final class Ear extends Binder {
        private final String desc; private final int code;
        Ear(String desc, int code) { this.desc = desc; this.code = code; attachInterface(null, desc); }

        @Override protected boolean onTransact(int c, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (c == INTERFACE_TRANSACTION) { reply.writeString(desc); return true; }
            if (c < FIRST_CALL_TRANSACTION || c > LAST_CALL_TRANSACTION) return super.onTransact(c, data, reply, flags);
            try {
                if (c == code) {
                    data.enforceInterface(desc);
                    int tail = data.readInt(), head = data.readInt();
                    now = "tail " + (tail & 15) + "-" + (tail >> 4 & 15) + ", head " + head;
                }
            } catch (RuntimeException e) { Log.w("Dimwit", "lamps", e); }
            CarReply.answer(data, reply);      // the ignored calls too, or the car's own system falls over
            return true;
        }
    }
}
