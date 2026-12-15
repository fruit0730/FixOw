package cn.classfruit.fixow;

import android.content.Context;
import android.content.Intent;
import android.content.res.TypedArray;
import android.os.Build;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Small Settings-process compatibility fixes needed by the native AOSP pages on A.142:
 *
 * 1. ConnectedDeviceDashboardFragment contains a SlicePreference. A.142's activity theme
 *    does not resolve slicePreferenceStyle, so LayoutPreference.init() receives layout=0 and
 *    throws "LayoutPreference requires a layout to be defined". The layout resource itself is
 *    still present; supply it explicitly when the style attribute is missing.
 * 2. AdvancedConnectedDeviceActivity includes PrintSettingPreferenceController. The watch has
 *    no print service, so mPrintManager is null and onStart() NPEs. Hide the print entry and
 *    skip its lifecycle callbacks when print is unavailable.
 */
final class NativeSettingsCompat212 {
    private static final String SLICE_PREFERENCE = "com.android.settings.slices.SlicePreference";
    private static final String PRINT_CONTROLLER =
            "com.android.settings.print.PrintSettingPreferenceController";
    private static final String BT_FILES_CONTROLLER =
            "com.android.settings.bluetooth.BluetoothFilesPreferenceController";
    private static final String BT_TRANSFER_HISTORY =
            "com.android.bluetooth.action.TransferHistory";
    private static final String KEY_BT_RECEIVED_FILES = "bt_received_files";
    private static final String WIFI_TETHER_CONTROLLER =
            "com.android.settings.wifi.tether.WifiTetherPreferenceController";
    private static final String KEY_WIFI_TETHER = "wifi_tether";
    private static final String ROOT_HOTSPOT_PKG = "cn.classfruit.hotpoint";
    private static final String ROOT_HOTSPOT_ACTIVITY = "cn.classfruit.hotpoint.MainActivity";

    private NativeSettingsCompat212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        installSliceFix(loader);
        installPrintFix(loader);
        installBluetoothFilesFix(loader);
        HotspotBridge212.install(loader); // built-in root hotspot engine drives native WifiTetherSettings
    }

    private static void installSliceFix(final ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.settingslib.widget.LayoutPreference", loader, "init",
                    Context.class, AttributeSet.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!SLICE_PREFERENCE.equals(param.thisObject.getClass().getName())) {
                                return;
                            }
                            try {
                                Context context = (Context) param.args[0];
                                AttributeSet attrs = (AttributeSet) param.args[1];
                                int defStyleAttr = (Integer) param.args[2];
                                TypedArray ta = context.obtainStyledAttributes(
                                        attrs, new int[]{android.R.attr.layout}, defStyleAttr, 0);
                                int resolvedLayout;
                                try {
                                    resolvedLayout = ta.getResourceId(0, 0);
                                } finally {
                                    ta.recycle();
                                }
                                if (resolvedLayout != 0) return;
                                int fallback = context.getResources().getIdentifier(
                                        "slice_preference_layout", "layout",
                                        context.getPackageName());
                                if (fallback == 0) fallback = 0x7f0d0254;
                                View view = LayoutInflater.from(context).inflate(
                                        fallback, null, false);
                                Class<?> lp = XposedHelpers.findClass(
                                        "com.android.settingslib.widget.LayoutPreference", loader);
                                Method setView = lp.getDeclaredMethod("setView", View.class);
                                setView.setAccessible(true);
                                setView.invoke(param.thisObject, view);
                                param.setResult(null);
                                XposedBridge.log("FixOw: A.142 supplied missing slice layout");
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 slice layout fallback failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 slice preference fallback installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 slice preference fallback hook failed");
            XposedBridge.log(t);
        }
    }

    private static void installPrintFix(final ClassLoader loader) {
        try {
            XC_MethodHook guard = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (printMissing(param.thisObject)) {
                        param.setResult(null);
                    }
                }
            };
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader,
                    "getAvailabilityStatus", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (printMissing(param.thisObject)) {
                                // Same value the controller returns when android.software.print
                                // is absent; DashboardFragment then removes the entry.
                                param.setResult(3);
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader, "onStart", guard);
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader, "onStop", guard);
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader,
                    "updateState", "androidx.preference.Preference", guard);
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader, "getSummary", guard);
            XposedHelpers.findAndHookMethod(PRINT_CONTROLLER, loader,
                    "onPrintJobStateChanged", "android.print.PrintJobId", guard);
            XposedBridge.log("FixOw: A.142 print controller guard installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 print controller guard failed");
            XposedBridge.log(t);
        }
    }

    /**
     * A.142/AOSP keeps the "Files received via Bluetooth" preference
     * (BluetoothFilesPreferenceController, key bt_received_files), but the OPP transfer-history
     * activity in com.android.bluetooth is gated by @bool/profile_supported_opp. On the watch
     * that bool is false (or the component is stripped), so handlePreferenceTreeClick launches
     * Intent { act=com.android.bluetooth.action.TransferHistory } with no resolver and the
     * uncaught ActivityNotFoundException crashes Settings. Hide the row when no activity can
     * handle it, and guard the click so it cannot crash if the row is already on screen.
     */
    private static void installBluetoothFilesFix(final ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(BT_FILES_CONTROLLER, loader,
                    "getAvailabilityStatus", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object result = param.getResult();
                            if (result instanceof Integer && (Integer) result == 0
                                    && !hasBluetoothTransferHistory(param.thisObject)) {
                                param.setResult(3);
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod(BT_FILES_CONTROLLER, loader,
                    "handlePreferenceTreeClick", "androidx.preference.Preference",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object key = XposedHelpers.callMethod(param.args[0], "getKey");
                                if (!KEY_BT_RECEIVED_FILES.equals(key)) return;
                                if (hasBluetoothTransferHistory(param.thisObject)) return;
                                Context context = controllerContext(param.thisObject);
                                if (context != null) {
                                    Toast.makeText(context,
                                            "此手表没有可用的蓝牙文件接收页面",
                                            Toast.LENGTH_SHORT).show();
                                }
                                param.setResult(true);
                                XposedBridge.log("FixOw: A.142 blocked unavailable Bluetooth received-files page");
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 Bluetooth files click guard failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 Bluetooth received-files guard installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 Bluetooth received-files guard failed");
            XposedBridge.log(t);
        }
    }

    /**
     * A.142's Wi-Fi vendor HAL cannot create a SoftAP interface (WifiNative: Failed to create AP
     * iface in vendor HAL / SoftApManager: setup failure when creating ap interface), so the
     * framework's native WLAN hotspot toggle always fails and returns to TetherSettings showing
     * "error". The standalone root app root_hot_point (cn.classfruit.hotpoint) bypasses the HAL:
     * it creates a separate ap0 interface via nl80211 and runs hostapd/dnsmasq/NAT itself.
     * If that app is installed, keep the WLAN hotspot row and make it open the Hotspot Manager
     * (summary tells the user it is managed by root); otherwise hide the broken row as before.
     */
    private static boolean rootHotspotAvailable(Context context) {
        if (context == null) return false;
        try {
            Intent intent = new Intent().setClassName(ROOT_HOTSPOT_PKG, ROOT_HOTSPOT_ACTIVITY);
            return context.getPackageManager().resolveActivity(intent, 0) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isChineseLocale(Context context) {
        try {
            String lang = context.getResources().getConfiguration().getLocales().get(0).getLanguage();
            return lang != null && lang.toLowerCase(java.util.Locale.ROOT).startsWith("zh");
        } catch (Throwable t) {
            return true;
        }
    }

    private static void installTetherFix(final ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(WIFI_TETHER_CONTROLLER, loader, "displayPreference",
                    "androidx.preference.PreferenceScreen", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Context context = controllerContext(param.thisObject);
                                Object screen = param.args[0];
                                Object pref = XposedHelpers.callMethod(
                                        screen, "findPreference", KEY_WIFI_TETHER);
                                if (pref == null) return;
                                if (rootHotspotAvailable(context)) {
                                    String summary = isChineseLocale(context)
                                            ? "由热点管家（root）管理"
                                            : "Managed by Hotspot Manager (root)";
                                    XposedHelpers.callMethod(pref, "setSummary", summary);
                                    XposedBridge.log("FixOw: A.142 kept WLAN hotspot row -> root hotspot manager");
                                } else {
                                    XposedHelpers.callMethod(screen, "removePreference", pref);
                                    XposedBridge.log("FixOw: A.142 hid unsupported WLAN hotspot row");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 WLAN hotspot setup failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedHelpers.findAndHookMethod("com.android.settings.TetherSettings", loader,
                    "onPreferenceTreeClick", "androidx.preference.Preference",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object key = XposedHelpers.callMethod(param.args[0], "getKey");
                                if (!KEY_WIFI_TETHER.equals(key)) return;
                                Object fragment = param.thisObject;
                                Context context = null;
                                try {
                                    context = (Context) XposedHelpers.callMethod(fragment, "getContext");
                                } catch (Throwable ignored) {
                                }
                                if (context == null) {
                                    try {
                                        context = (Context) XposedHelpers.callMethod(fragment, "getActivity");
                                    } catch (Throwable ignored) {
                                    }
                                }
                                if (!rootHotspotAvailable(context)) return;
                                Intent intent = new Intent()
                                        .setClassName(ROOT_HOTSPOT_PKG, ROOT_HOTSPOT_ACTIVITY)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                context.startActivity(intent);
                                param.setResult(Boolean.TRUE);
                                XposedBridge.log("FixOw: A.142 opened root hotspot manager from TetherSettings");
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 opening root hotspot manager failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 WLAN hotspot bridge installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 WLAN hotspot bridge failed");
            XposedBridge.log(t);
        }
    }

    private static boolean hasBluetoothTransferHistory(Object controller) {
        try {
            Context context = controllerContext(controller);
            if (context == null) return true;
            Intent intent = new Intent(BT_TRANSFER_HISTORY);
            return context.getPackageManager().resolveActivity(intent, 0) != null;
        } catch (Throwable t) {
            return true;
        }
    }

    private static Context controllerContext(Object controller) {
        Class<?> c = controller.getClass();
        while (c != null) {
            try {
                java.lang.reflect.Field f = c.getDeclaredField("mContext");
                f.setAccessible(true);
                Object value = f.get(controller);
                if (value instanceof Context) return (Context) value;
                return null;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static boolean printMissing(Object controller) {
        try {
            return XposedHelpers.getObjectField(controller, "mPrintManager") == null;
        } catch (Throwable t) {
            return false;
        }
    }
}
