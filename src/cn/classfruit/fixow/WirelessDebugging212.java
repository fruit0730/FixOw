package cn.classfruit.fixow;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.UserManager;
import android.provider.Settings;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Replaces the missing network confirmation UI on A.142. The system still owns ADB. */
final class WirelessDebugging212 {
    private static final String ORIGINAL_DIALOG =
            "com.android.systemui/com.android.systemui.wifi.WifiDebuggingActivity";
    private static final String ENABLED = "adb_wifi_enabled";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private AlertDialog pending;
    private String pendingNetwork;
    private long request;
    private int updatingSwitch;

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !Build.DISPLAY.matches("OWW21[12]_11_A\\.142(?:_.*)?")) return;
        try {
            WirelessDebugging212 confirmation = new WirelessDebugging212();
            String development = "com.android.settings.development.";
            String enabler = development + "WirelessDebuggingEnabler";
            XposedHelpers.findAndHookMethod(enabler, loader, "onWirelessDebuggingEnabled",
                    boolean.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            confirmation.updatingSwitch++;
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            confirmation.updatingSwitch--;
                        }
                    });
            XposedHelpers.findAndHookMethod(enabler, loader,
                    "onSwitchToggled", boolean.class, confirmation.onToggleHook(0, true));
            Class<?> preference = XposedHelpers.findClass("androidx.preference.Preference", loader);
            XposedHelpers.findAndHookMethod(development + "WirelessDebuggingPreferenceController", loader,
                    "onPreferenceChange", preference, Object.class, confirmation.onToggleHook(1, true));
            XposedHelpers.findAndHookMethod(development + "qstile.DevelopmentTiles$WirelessDebugging", loader,
                    "writeAdbWifiSetting", boolean.class, confirmation.onToggleHook(0, false));
            XposedBridge.log("FixOw: A.142 wireless debugging confirmation hooked");
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private XC_MethodHook onToggleHook(int valueIndex, boolean requiresSuccess) {
        return new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                // The detail switch reports a second toggle when Settings refreshes its state.
                if (updatingSwitch != 0 || p.hasThrowable()
                        || (requiresSuccess && !Boolean.TRUE.equals(p.getResult()))) return;
                Class<?> activityThread = XposedHelpers.findClass("android.app.ActivityThread", null);
                Context context = (Context) XposedHelpers.callStaticMethod(activityThread, "currentApplication");
                boolean enable = Boolean.TRUE.equals(p.args[valueIndex]);
                if (context != null) ui.post(() -> onToggle(context, enable));
            }
        };
    }

    private void onToggle(Context context, boolean enable) {
        long current = ++request;
        if (!enable) {
            if (pending != null) pending.dismiss();
            return;
        }
        try {
            if (!missingNetworkDialog(context)) return;
            XposedBridge.log("FixOw: A.142 wireless debugging requested in Settings");
            WifiInfo info = context.getSystemService(WifiManager.class).getConnectionInfo();
            if (info == null || info.getBSSID() == null || info.getSSID() == null
                    || !canConfirm(context, info.getBSSID())) return;
            long deadline = SystemClock.uptimeMillis() + 2500;
            ui.postDelayed(() -> awaitConfirmation(context, info, current, deadline), 250);
        } catch (RuntimeException e) {
            XposedBridge.log(e);
        }
    }

    private void awaitConfirmation(Context context, WifiInfo info, long current, long deadline) {
        if (request != current || !canConfirm(context, info.getBSSID())) return;
        if (Settings.Global.getInt(context.getContentResolver(), ENABLED, 0) == 0) {
            show(context, info.getSSID(), info.getBSSID());
        } else if (SystemClock.uptimeMillis() < deadline) {
            ui.postDelayed(() -> awaitConfirmation(context, info, current, deadline), 250);
        }
    }

    private static boolean missingNetworkDialog(Context context) {
        int id = context.getResources().getIdentifier(
                "config_customAdbWifiNetworkConfirmationComponent", "string", "android");
        if (id == 0 || !ORIGINAL_DIALOG.equals(context.getString(id))) return false;
        Intent original = new Intent().setComponent(ComponentName.unflattenFromString(ORIGINAL_DIALOG));
        return context.getPackageManager().resolveActivity(original, 0) == null
                && context.getPackageManager().resolveService(original, 0) == null;
    }

    private static boolean canConfirm(Context context, String bssid) {
        try {
            int currentUser = (Integer) XposedHelpers.callStaticMethod(ActivityManager.class, "getCurrentUser");
            if (currentUser != 0 || context.getSystemService(KeyguardManager.class).isDeviceLocked()
                    || context.getSystemService(UserManager.class).hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES)
                    || Settings.Global.getInt(context.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 1) {
                return false;
            }
            WifiInfo info = context.getSystemService(WifiManager.class).getConnectionInfo();
            return info != null && info.getNetworkId() != -1 && bssid.equals(info.getBSSID());
        } catch (RuntimeException e) {
            XposedBridge.log(e);
            return false;
        }
    }

    private void show(Context context, String ssid, String bssid) {
        try {
            if (!canConfirm(context, bssid)) return;
            if (pending != null) {
                if (bssid.equals(pendingNetwork)) return;
                pending.dismiss();
            }

            Class<?> services = XposedHelpers.findClass("android.os.ServiceManager", null);
            Object binder = XposedHelpers.callStaticMethod(services, "getService", "adb");
            Class<?> stub = XposedHelpers.findClass("android.debug.IAdbManager$Stub", null);
            Object manager = XposedHelpers.callStaticMethod(stub, "asInterface", binder);
            if (manager == null) return;
            Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            Context uiContext = context.createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_SYSTEM_DIALOG, null);
            AlertDialog.Builder builder = new AlertDialog.Builder(uiContext, android.R.style.Theme_DeviceDefault_Dialog_Alert);
            boolean chinese = "zh".equals(uiContext.getResources().getConfiguration().getLocales().get(0).getLanguage());
            CheckBox remember = new CheckBox(builder.getContext());
            remember.setText(chinese ? "始终允许通过此网络调试" : "Always allow on this network");
            boolean[] allowed = {false};
            String networkName = ssid.replaceAll("[\\p{Cc}\\u202a-\\u202e\\u2066-\\u2069]", "\uFFFD");
            AlertDialog dialog = builder
                    .setTitle(chinese ? "允许通过此网络进行无线调试？" : "Allow wireless debugging on this network?")
                    .setMessage((chinese ? "网络名称 (SSID)\n" : "Network name (SSID)\n") + networkName
                            + "\n\nWLAN (BSSID)\n" + bssid)
                    .setView(remember)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(chinese ? "允许" : "Allow", (ignored, which) -> {
                        XposedBridge.log("FixOw: A.142 wireless debugging allow clicked");
                        if (canConfirm(context, bssid)) {
                            try {
                                XposedHelpers.callMethod(manager, "allowWirelessDebugging", remember.isChecked(), bssid);
                                allowed[0] = true;
                                XposedBridge.log("FixOw: A.142 wireless debugging allowed");
                            } catch (RuntimeException e) {
                                XposedBridge.log(e);
                            }
                        } else {
                            XposedBridge.log("FixOw: A.142 wireless debugging confirmation expired");
                        }
                    })
                    .create();
            Window window = dialog.getWindow();
            window.setType(WindowManager.LayoutParams.TYPE_SYSTEM_DIALOG);
            int hideOverlays = WindowManager.LayoutParams.class
                    .getField("SYSTEM_FLAG_HIDE_NON_SYSTEM_OVERLAY_WINDOWS").getInt(null);
            XposedHelpers.callMethod(window, "addSystemFlags", hideOverlays);
            dialog.setCanceledOnTouchOutside(false);

            BroadcastReceiver conditions = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ignored, Intent intent) {
                    if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) || !canConfirm(context, bssid)) {
                        dialog.dismiss();
                    }
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            dialog.show();
            pending = dialog;
            pendingNetwork = bssid;
            context.registerReceiver(conditions, filter);
            dialog.setOnDismissListener(ignored -> {
                context.unregisterReceiver(conditions);
                if (pending == dialog) {
                    pending = null;
                    pendingNetwork = null;
                    if (!allowed[0]) {
                        try {
                            XposedHelpers.callMethod(manager, "denyWirelessDebugging");
                        } catch (RuntimeException e) {
                            XposedBridge.log(e);
                        }
                    }
                }
            });
            XposedBridge.log("FixOw: A.142 wireless debugging network confirmation shown");
        } catch (Throwable t) {
            if (pending != null) {
                pending.dismiss();
                pending = null;
                pendingNetwork = null;
            }
            XposedBridge.log(t);
        }
    }
}
