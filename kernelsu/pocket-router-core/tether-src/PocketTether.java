import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Minimal root CLI helper for Pocket Router Core to start or stop Android
 * Wi-Fi tethering (SoftAP + NAT + upstream routing) via ITetheringConnector
 * without depending on the Android app process.
 *
 * Usage:
 *   CLASSPATH=/.../pocket_tether.dex /system/bin/app_process64 /system/bin PocketTether start|stop
 */
public class PocketTether {
    private static final String I_INT_RESULT_DESC = "android.net.IIntResultListener";
    private static final int TRANSACTION_ON_RESULT = 1;
    private static final int TETHERING_WIFI = 0;
    private static final int CONNECTIVITY_SCOPE_GLOBAL = 1;
    private static final int REQUEST_TYPE_EXPLICIT = 0;
    private static final int TETHER_ERROR_NO_CHANGE_TETHERING_PERMISSION = 14;
    private static final long RESULT_TIMEOUT_SECONDS = 10;

    private static final String[] CALLER_PACKAGES = new String[] {
            "com.android.shell",
            "android"
    };

    public static void main(String[] args) {
        if (args.length < 1 || (!"start".equals(args[0]) && !"stop".equals(args[0]))) {
            System.err.println("USAGE: PocketTether <start|stop>");
            System.exit(2);
        }
        String action = args[0];

        try {
            if (Looper.myLooper() == null) {
                Looper.prepareMainLooper();
            }

            Class<?> smClass = Class.forName("android.os.ServiceManager");
            Method getService = smClass.getMethod("getService", String.class);
            IBinder binder = (IBinder) getService.invoke(null, "tethering");
            if (binder == null) {
                System.out.println("ERROR:NO_SERVICE");
                System.exit(1);
            }

            Class<?> connStubClass = Class.forName("android.net.ITetheringConnector$Stub");
            Method asInterface = connStubClass.getMethod("asInterface", IBinder.class);
            Object connector = asInterface.invoke(null, binder);
            if (connector == null) {
                System.out.println("ERROR:NO_CONNECTOR");
                System.exit(1);
            }

            Class<?> listenerClass = Class.forName(I_INT_RESULT_DESC);
            Class<?> listenerStubClass = Class.forName(I_INT_RESULT_DESC + "$Stub");
            Method listenerAsInterface = listenerStubClass.getMethod("asInterface", IBinder.class);

            int lastCode = Integer.MIN_VALUE;
            String lastErr = null;

            for (int i = 0; i < CALLER_PACKAGES.length; i++) {
                String callerPkg = CALLER_PACKAGES[i];
                try {
                    int code = invokeAction(connector, action, callerPkg, listenerClass, listenerAsInterface);
                    if (code == 0) {
                        System.out.println("OK");
                        System.exit(0);
                    }
                    lastCode = code;
                    lastErr = "CODE_" + code;
                    if (code != TETHER_ERROR_NO_CHANGE_TETHERING_PERMISSION) {
                        break;
                    }
                } catch (InvocationTargetException ite) {
                    Throwable cause = ite.getCause() != null ? ite.getCause() : ite;
                    if (cause instanceof SecurityException && i + 1 < CALLER_PACKAGES.length) {
                        lastErr = "SECURITY_EXCEPTION";
                        continue;
                    }
                    throw cause;
                }
            }

            if (lastCode != Integer.MIN_VALUE) {
                System.out.println("ERROR:" + lastCode);
            } else {
                System.out.println("ERROR:" + (lastErr != null ? lastErr : "UNKNOWN"));
            }
            System.exit(1);
        } catch (Throwable t) {
            t.printStackTrace(System.err);
            String msg = t.getClass().getSimpleName();
            if (t.getMessage() != null && !t.getMessage().isEmpty()) {
                msg = msg + ":" + t.getMessage().replace('\n', ' ').replace('\r', ' ');
            }
            System.out.println("ERROR:" + msg);
            System.exit(1);
        }
    }

    private static int invokeAction(
            Object connector,
            String action,
            String callerPkg,
            Class<?> listenerClass,
            Method listenerAsInterface
    ) throws Exception {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicInteger resultCode = new AtomicInteger(Integer.MIN_VALUE);

        Binder cbBinder = new Binder() {
            @Override
            protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
                if (code == TRANSACTION_ON_RESULT) {
                    data.enforceInterface(I_INT_RESULT_DESC);
                    resultCode.set(data.readInt());
                    latch.countDown();
                    return true;
                }
                return super.onTransact(code, data, reply, flags);
            }
        };
        Object listener = listenerAsInterface.invoke(null, cbBinder);

        if ("start".equals(action)) {
            Class<?> parcelClass = Class.forName("android.net.TetheringRequestParcel");
            Object req = parcelClass.getDeclaredConstructor().newInstance();
            setField(parcelClass, req, "tetheringType", TETHERING_WIFI);
            setField(parcelClass, req, "exemptFromEntitlementCheck", true);
            setField(parcelClass, req, "showProvisioningUi", false);
            setFieldIfExists(parcelClass, req, "connectivityScope", CONNECTIVITY_SCOPE_GLOBAL);
            setFieldIfExists(parcelClass, req, "uid", -1);
            setFieldIfExists(parcelClass, req, "requestType", REQUEST_TYPE_EXPLICIT);

            Method m4 = findMethod(connector.getClass(), "startTethering",
                    parcelClass, String.class, String.class, listenerClass);
            if (m4 != null) {
                m4.invoke(connector, req, callerPkg, null, listener);
            } else {
                Method m3 = connector.getClass().getMethod("startTethering",
                        parcelClass, String.class, listenerClass);
                m3.invoke(connector, req, callerPkg, listener);
            }
        } else {
            Method m4 = findMethod(connector.getClass(), "stopTethering",
                    int.class, String.class, String.class, listenerClass);
            if (m4 != null) {
                m4.invoke(connector, TETHERING_WIFI, callerPkg, null, listener);
            } else {
                Method m3 = connector.getClass().getMethod("stopTethering",
                        int.class, String.class, listenerClass);
                m3.invoke(connector, TETHERING_WIFI, callerPkg, listener);
            }
        }

        if (!latch.await(RESULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("TIMEOUT");
        }
        return resultCode.get();
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getMethod(name, params);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static void setField(Class<?> cls, Object obj, String name, Object value) throws Exception {
        Field f = cls.getField(name);
        f.set(obj, value);
    }

    private static void setFieldIfExists(Class<?> cls, Object obj, String name, Object value) {
        try {
            Field f = cls.getField(name);
            f.set(obj, value);
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
            // Optional field introduced on newer Android versions.
        }
    }
}
