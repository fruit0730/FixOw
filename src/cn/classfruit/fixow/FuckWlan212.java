package cn.classfruit.fixow;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * FuckWLAN: keep a Wi-Fi connection that has no internet access instead of letting OPPO's
 * network stack auto-disconnect it and show WifiErrorDialog("no_internet").
 *
 * Offline implementation (device unavailable for decompiling InProcessNetworkStack):
 * 1. system_server: guard WifiServiceImpl.disconnect()/disableNetwork(int) and block the call
 *    only when it comes from OPPO/the AOSP NetworkStack (caller UID package contains
 *    "networkstack", or - when NetworkStack runs in-process - the stack trace contains
 *    networkstack/NetworkMonitor/WifiError). User-initiated disconnects from Settings/shell
 *    are not affected.
 * 2. Settings: suppress only WifiErrorDialog with wifi_error=no_internet when FuckWLAN is on.
 * If the auto-disconnect is instead performed inside wifi-service without calling these
 * WifiServiceImpl entry points, this guard will not catch it; device testing and the
 * InProcessNetworkStack/wifi-service APK are still needed to hook the exact validation path.
 */
final class FuckWlan212 {
    static final String KEY = "fixow_wlan";
    private static final String TAG = "FixOw: FuckWlan";
    private static final String WIFI_SERVICE = "com.android.server.wifi.WifiServiceImpl";
    private static final String WIFI_ERROR_DIALOG =
            "com.android.settings.heytap.network.wifi.WifiErrorDialog";

    private FuckWlan212() {}

    static boolean enabled(Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), KEY, 1) == 1;
        } catch (Throwable t) {
            return true;
        }
    }

    static void install(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        installNetworkStack(loader);
        try {
            Class<?> cls = XposedHelpers.findClass(WIFI_SERVICE, loader);
            XposedHelpers.findAndHookMethod(cls, "disconnect", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Context c = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                        if (c == null || !enabled(c) || !fromNetworkStack(c)) return;
                        param.setResult(null);
                        XposedBridge.log(TAG + " blocked NetworkStack WifiServiceImpl.disconnect()");
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " disconnect guard failed");
                        XposedBridge.log(t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(cls, "disableNetwork", int.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Context c = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                        if (c == null || !enabled(c) || !fromNetworkStack(c)) return;
                        param.setResult(Boolean.FALSE);
                        XposedBridge.log(TAG + " blocked NetworkStack WifiServiceImpl.disableNetwork()");
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " disableNetwork guard failed");
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log(TAG + " Wi-Fi disconnect guard installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " Wi-Fi disconnect guard failed to install");
            XposedBridge.log(t);
        }
    }

    /**
     * Exact OPPO auto-disconnect hook. OPPO added NetworkMonitor$CheckThread.run(): after a
     * captive-portal probe it treats any HTTP result other than 204 as a failure:
     *   - 302 (captive portal): WifiManager.disableNetwork(netId) + disconnect() + WifiErrorDialog(Wifi_redirect)
     *   - anything else (no internet): disableNetwork(netId) + disconnect() + WifiErrorDialog(no_internet)
     * It runs inside the in-process NetworkStack in system_server. Skipping this helper thread's
     * run() when FuckWLAN is on removes both the auto-disconnect and its error dialog.
     */
    static void installNetworkStack(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.connectivity.NetworkMonitor$CheckThread", loader, "run",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object nm = XposedHelpers.getObjectField(param.thisObject, "this$0");
                                Context c = (Context) XposedHelpers.getObjectField(nm, "mContext");
                                if (c == null || !enabled(c)) return;
                                param.setResult(null);
                                XposedBridge.log(TAG + " blocked NetworkMonitor$CheckThread auto-disconnect/dialog");
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " CheckThread guard failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " NetworkMonitor CheckThread guard installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " NetworkMonitor CheckThread guard failed to install");
            XposedBridge.log(t);
        }
    }

    private static boolean fromNetworkStack(Context context) {
        try {
            int uid = Binder.getCallingUid();
            int my = Process.myUid();
            if (uid != my) {
                String[] pkgs = context.getPackageManager().getPackagesForUid(uid);
                if (pkgs != null) {
                    for (String p : pkgs) {
                        if (p != null && p.toLowerCase().contains("networkstack")) return true;
                    }
                }
            }
            for (StackTraceElement e : new Throwable().getStackTrace()) {
                String cn = e.getClassName().toLowerCase();
                if (cn.contains("networkstack") || cn.contains("networkmonitor")
                        || cn.contains("wifierror") || cn.contains("captiveportal")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static void installSettings(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(WIFI_ERROR_DIALOG, loader, "onCreate", Bundle.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Activity activity = (Activity) param.thisObject;
                                if (!enabled(activity)) return;
                                Intent intent = activity.getIntent();
                                if (intent == null) return;
                                if (!"no_internet".equals(intent.getStringExtra("wifi_error"))) return;
                                activity.finish();
                                XposedBridge.log(TAG + " suppressed no-internet WifiErrorDialog");
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " no-internet dialog guard failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " no-internet dialog guard installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " no-internet dialog guard failed to install");
            XposedBridge.log(t);
        }
    }
}
