package cn.classfruit.fixow;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142 keeps the old AOSP WifiSettings fragment/activity but removed the
 * android.settings.WIFI_SETTINGS2 handler it launches from onCreate, so tapping WLAN
 * on the native network page crashes Settings. Route the old entry to the newer
 * WifiSettings2 fragment/activity that is still shipped and functional.
 */
final class NativeSettings212 {
    private static final String SETTINGS = "com.android.settings";
    private static final String SUB_SETTINGS = SETTINGS + ".SubSettings";
    private static final String OLD_WIFI_ACTIVITY = SETTINGS + ".Settings$WifiSettingsActivity";
    private static final String NEW_WIFI_ACTIVITY = SETTINGS + ".Settings$WifiSettings2Activity";
    private static final String ACTION_WIFI2 = "android.settings.WIFI_SETTINGS2";
    private static final String EXTRA_SHOW_FRAGMENT = ":settings:show_fragment";
    private static final String OLD_WIFI_FRAGMENT = "com.android.settings.wifi.WifiSettings";
    private static final String NEW_WIFI_FRAGMENT = "com.android.settings.wifi.WifiSettings2";
    private static final String ACTION_BRIGHTNESS_DIALOG =
            "com.android.intent.action.SHOW_BRIGHTNESS_DIALOG";
    private static final String BRIGHTNESS_ACTIVITY =
            "com.android.settings.heytap.display.DisplayBrightnessActivity";
    static final String ACTION_NATIVE_SETTINGS =
            "cn.classfruit.fixow.action.NATIVE_SETTINGS";

    private NativeSettings212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        int installed = 0;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStackSupervisor", loader, "resolveIntent",
                    Intent.class, String.class, int.class, int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args != null && param.args.length > 0
                                    && param.args[0] instanceof Intent) {
                                rewrite((Intent) param.args[0]);
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStarter", loader, "execute",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object request = XposedHelpers.getObjectField(
                                        param.thisObject, "mRequest");
                                if (request != null) {
                                    Object intent = XposedHelpers.getObjectField(request, "intent");
                                    if (intent instanceof Intent) rewrite((Intent) intent);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStarter$Request", loader, "resolveActivity",
                    "com.android.server.wm.ActivityStackSupervisor",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object intent = XposedHelpers.getObjectField(
                                        param.thisObject, "intent");
                                if (intent instanceof Intent) rewrite((Intent) intent);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        XposedBridge.log("FixOw: A.142 native wifi redirect installed (" + installed + "/3)");
    }

    static void rewrite(Intent intent) {
        if (intent == null) return;
        ComponentName component = intent.getComponent();
        if (component != null
                && SETTINGS.equals(component.getPackageName())
                && OLD_WIFI_ACTIVITY.equals(component.getClassName())) {
            intent.setComponent(new ComponentName(SETTINGS, NEW_WIFI_ACTIVITY));
            XposedBridge.log("FixOw: A.142 redirected old WifiSettings activity to WifiSettings2");
            return;
        }
        if (ACTION_WIFI2.equals(intent.getAction())) {
            intent.setComponent(new ComponentName(SETTINGS, NEW_WIFI_ACTIVITY));
            XposedBridge.log("FixOw: A.142 resolved WIFI_SETTINGS2 to WifiSettings2Activity");
            return;
        }
        if (ACTION_BRIGHTNESS_DIALOG.equals(intent.getAction())) {
            intent.setComponent(new ComponentName(SETTINGS, BRIGHTNESS_ACTIVITY));
            XposedBridge.log("FixOw: A.142 redirected brightness dialog to OPPO display page");
            return;
        }
        if (ACTION_NATIVE_SETTINGS.equals(intent.getAction())) {
            intent.setComponent(new ComponentName(SETTINGS, SUB_SETTINGS));
            intent.setAction(null);
            XposedBridge.log("FixOw: A.142 opened native settings from FuckSettings entry");
            return;
        }
        if (component != null
                && SETTINGS.equals(component.getPackageName())
                && SUB_SETTINGS.equals(component.getClassName())
                && OLD_WIFI_FRAGMENT.equals(intent.getStringExtra(EXTRA_SHOW_FRAGMENT))) {
            intent.putExtra(EXTRA_SHOW_FRAGMENT, NEW_WIFI_FRAGMENT);
            XposedBridge.log("FixOw: A.142 redirected old WifiSettings fragment to WifiSettings2");
        }
    }
}
