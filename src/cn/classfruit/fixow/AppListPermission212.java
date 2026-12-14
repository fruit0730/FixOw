package cn.classfruit.fixow;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142 makes ApplicationPackageManager require the vendor permission
 * com.android.permission.GET_INSTALLED_APPS before returning installed packages.
 * Treat that vendor check as granted in system_server so Android's normal package
 * visibility rules decide what callers can see.
 */
final class AppListPermission212 {
    static final String KEY = "fixow_pms";
    static final String PERMISSION = "com.android.permission.GET_INSTALLED_APPS";
    private static final String SERVICE =
            "com.android.server.pm.permission.PermissionManagerService";
    private static final long CACHE_MS = 1000;
    private static Context sContext;
    private static boolean sEnabled = true;
    private static long sExpires;

    private AppListPermission212() {}

    static void install(ClassLoader loader) {
        XposedBridge.log("FixOw: A.142 app-list hook dispatch sdk=" + Build.VERSION.SDK_INT
                + " model=" + Build.MODEL + " a142=" + WatchProfile.CURRENT.a142);
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        try {
            XC_MethodHook gate = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!PERMISSION.equals(param.args[0])) return;
                    if (enabled(context(param.thisObject))) {
                        param.setResult(PackageManager.PERMISSION_GRANTED);
                    }
                }
            };
            XposedHelpers.findAndHookMethod(SERVICE, loader, "checkUidPermission",
                    String.class, int.class, gate);
            XposedHelpers.findAndHookMethod(SERVICE, loader, "checkPermission",
                    String.class, String.class, int.class, gate);
            XposedBridge.log("FixOw: A.142 app-list permission hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 app-list permission hook failed");
            XposedBridge.log(t);
        }
    }

    private static Context context(Object service) {
        Context cached = sContext;
        if (cached != null) return cached;
        try {
            Object value = XposedHelpers.getObjectField(service, "mContext");
            if (value instanceof Context) {
                sContext = (Context) value;
                return sContext;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Object thread = XposedHelpers.callStaticMethod(threadClass, "currentActivityThread");
            if (thread != null) {
                Object value = XposedHelpers.callMethod(thread, "getSystemContext");
                if (value instanceof Context) {
                    sContext = (Context) value;
                    return sContext;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    static boolean enabled(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (now < sExpires) return sEnabled;
        synchronized (AppListPermission212.class) {
            if (now < sExpires) return sEnabled;
            if (context == null) return true;
            try {
                sEnabled = Settings.Secure.getInt(context.getContentResolver(), KEY, 1) != 0;
            } catch (Throwable error) {
                sEnabled = true;
            }
            sExpires = now + CACHE_MS;
            return sEnabled;
        }
    }
}
