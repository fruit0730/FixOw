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

    private NativeSettingsCompat212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        installSliceFix(loader);
        installPrintFix(loader);
        installBluetoothFilesFix(loader);
        installTetherFix(loader);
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
     * A.142's Wi-Fi vendor HAL cannot create a SoftAP interface:
     *   WifiNative: Failed to create AP iface in vendor HAL
     *   SoftApManager: setup failure when creating ap interface.
     * Tapping the WLAN hotspot switch therefore starts tethering, fails immediately and returns
     * to TetherSettings where the row shows "出错" (WifiTetherPreferenceController's error state).
     * Bluetooth/USB/Ethernet tethering do not use SoftAP and stay available. We cannot fix the
     * vendor HAL from Settings, so hide only the unsupported wifi_tether row on TetherSettings;
     * the page and the other tethering controls remain untouched.
     */
    private static void installTetherFix(final ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(WIFI_TETHER_CONTROLLER, loader, "displayPreference",
                    "androidx.preference.PreferenceScreen", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object screen = param.args[0];
                                Object pref = XposedHelpers.callMethod(
                                        screen, "findPreference", KEY_WIFI_TETHER);
                                if (pref != null) {
                                    XposedHelpers.callMethod(screen, "removePreference", pref);
                                    XposedBridge.log("FixOw: A.142 hid unsupported WLAN hotspot row");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 WLAN hotspot hide failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 WLAN hotspot hide hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 WLAN hotspot hide hook failed");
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
