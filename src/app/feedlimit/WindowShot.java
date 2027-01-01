package app.feedlimit;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.os.Build;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.Executor;

/**
 * Takes a picture of one app window, without our own cover on top of it. Needs Android 14.
 * These are public Android calls, but newer than the Android 6 library this app is compiled
 * with, so they are looked up by name.
 */
final class WindowShot {
    interface Done { void got(Bitmap hardwareOrNull, Runnable release); }

    static boolean supported() { return Build.VERSION.SDK_INT >= 34; }

    static void take(AccessibilityService s, int windowId, Executor on, final Done done) throws Exception {
        final Class<?> cb = Class.forName("android.accessibilityservice.AccessibilityService$TakeScreenshotCallback");
        Object callback = Proxy.newProxyInstance(WindowShot.class.getClassLoader(), new Class<?>[]{cb}, new InvocationHandler() {
            @Override public Object invoke(Object self, Method m, Object[] args) throws Throwable {
                switch (m.getName()) {
                    case "onSuccess": success(args[0], done); return null;
                    case "onFailure": done.got(null, null); return null;
                    case "hashCode": return System.identityHashCode(self);
                    case "equals": return self == args[0];
                    case "toString": return "WindowShot";
                    default: return null;
                }
            }
        });
        AccessibilityService.class.getMethod("takeScreenshotOfWindow", int.class, Executor.class, cb).invoke(s, windowId, on, callback);
    }

    private static void success(Object result, Done done) {
        try {
            Class<?> rc = Class.forName("android.accessibilityservice.AccessibilityService$ScreenshotResult");
            Class<?> hb = Class.forName("android.hardware.HardwareBuffer"), cs = Class.forName("android.graphics.ColorSpace");
            final Object buffer = rc.getMethod("getHardwareBuffer").invoke(result);
            final Method close = hb.getMethod("close");
            Bitmap b = (Bitmap) Bitmap.class.getMethod("wrapHardwareBuffer", hb, cs).invoke(null, buffer, rc.getMethod("getColorSpace").invoke(result));
            done.got(b, new Runnable() { @Override public void run() { try { close.invoke(buffer); } catch (Exception ignored) { } } });
        } catch (Exception e) {
            done.got(null, null);
        }
    }
}
