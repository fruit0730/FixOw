package cn.classfruit.fixow;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Drives the native WifiTetherSettings page with FixOw's built-in root engine.
 * The page, its SwitchBar and SSID/security/password/band controllers stay native; only the
 * framework SoftAP start/stop action is replaced by HotspotCommandReceiver (root_hot_point's
 * ap0+hostapd+dnsmasq+NAT engine). Switch/state callbacks are mirrored back to the native
 * SwitchBar because the framework SoftAP callbacks never fire for the root engine.
 */
final class HotspotBridge212 {
    private static final String TAG = "FixOw: A.142 HotspotBridge";
    private static final String CONTROLLER = "com.android.settings.wifi.tether.WifiTetherSwitchBarController";
    private static final String PREF_CONTROLLER = "com.android.settings.wifi.tether.WifiTetherPreferenceController";
    private static final String KEY_WIFI_TETHER = "wifi_tether";
    static final String STATE_KEY = "fixow_hotspot_state";
    static final String ERROR_KEY = "fixow_hotspot_error";
    static final String SSID_KEY = "fixow_hotspot_ssid";
    private static final String RECEIVER = "cn.classfruit.fixow.HotspotCommandReceiver";
    private static final String ACTION = "cn.classfruit.fixow.action.HOTSPOT_CMD";
    private static final WeakHashMap<Object, String> LAST_STATE = new WeakHashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HotspotBridge212() {}

    static void install(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        boolean originalTetherFixRemoved = true;
        try {
            XposedHelpers.findAndHookMethod(PREF_CONTROLLER, loader, "displayPreference",
                    "androidx.preference.PreferenceScreen", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object screen = param.args[0];
                                Object pref = XposedHelpers.callMethod(screen, "findPreference", KEY_WIFI_TETHER);
                                if (pref != null) {
                                    XposedBridge.log(TAG + " kept native WLAN hotspot row");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " preference inspect failed"); XposedBridge.log(t);
                            }
                        }
                    });
        } catch (Throwable t) { XposedBridge.log(TAG + " preference hook failed"); XposedBridge.log(t); }

        try {
            XposedHelpers.findAndHookMethod(CONTROLLER, loader, "startTether", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object ctrl = param.thisObject;
                        Context c = (Context) XposedHelpers.getObjectField(ctrl, "mContext");
                        if (c == null) return;
                        String[] cfg = readConfig(c, ctrl);
                        Intent i = command(c, "start");
                        i.putExtra("ssid", cfg[0]);
                        i.putExtra("sec", Integer.parseInt(cfg[1]));
                        i.putExtra("pass", cfg[2]);
                        i.putExtra("chan", 6);
                        i.putExtra("hidden", 0);
                        i.putExtra("maxsta", 8);
                        writeState(c, "starting", "");
                        if (!send(c, i)) { writeState(c, "error", "FixOw receiver not found"); applyUi(ctrl, "error", true); return; }
                        param.setResult(null);
                        pollState(ctrl, 0, 0);
                        XposedBridge.log(TAG + " native startTether -> root engine start ssid=" + cfg[0]);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " startTether bridge failed"); XposedBridge.log(t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(CONTROLLER, loader, "stopTether", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object ctrl = param.thisObject;
                        Context c = (Context) XposedHelpers.getObjectField(ctrl, "mContext");
                        if (c == null) return;
                        writeState(c, "stopping", "");
                        if (!send(c, command(c, "stop"))) { writeState(c, "off", ""); applyUi(ctrl, "off", false); return; }
                        param.setResult(null);
                        pollState(ctrl, 0, 0);
                        XposedBridge.log(TAG + " native stopTether -> root engine stop");
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " stopTether bridge failed"); XposedBridge.log(t);
                    }
                }
            });
            XposedHelpers.findAndHookMethod(CONTROLLER, loader, "onStart", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object ctrl = param.thisObject;
                        Context c = (Context) XposedHelpers.getObjectField(ctrl, "mContext");
                        if (c == null) return;
                        send(c, command(c, "status"));
                        // Sync actual engine state into the native SwitchBar shortly after page start.
                        pollState(ctrl, 0, 16);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + " onStart sync failed"); XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log(TAG + " installed (native WifiTetherSettings -> built-in root hotspot engine)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " install failed"); XposedBridge.log(t);
        }
    }

    private static Intent command(Context c, String cmd) {
        Intent i = new Intent(ACTION);
        String pkg = modulePackage(c);
        if (pkg != null) i.setComponent(new ComponentName(pkg, RECEIVER));
        i.putExtra("cmd", cmd);
        return i;
    }

    private static String modulePackage(Context c) {
        try {
            java.security.CodeSource cs = HotspotBridge212.class.getProtectionDomain().getCodeSource();
            if (cs != null && cs.getLocation() != null) {
                String path = new java.io.File(cs.getLocation().toURI()).getAbsolutePath();
                android.content.pm.PackageInfo pi = c.getPackageManager().getPackageArchiveInfo(path, 0);
                if (pi != null && pi.packageName != null) return pi.packageName;
            }
        } catch (Throwable ignored) {}
        for (String cand : new String[]{"cn.classfruit.fixow.preview", "cn.classfruit.fixow"}) {
            try {
                ApplicationInfo ai = c.getPackageManager().getApplicationInfo(cand, 0);
                if (ai.enabled) return cand;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static boolean send(Context c, Intent i) {
        if (i.getComponent() == null) return false;
        try { c.sendBroadcast(i); return true; } catch (Throwable t) { XposedBridge.log(t); return false; }
    }

    private static String[] readConfig(Context c, Object ctrl) {
        String ssid = null, pass = null;
        int secType = -1;
        try {
            Object wm = XposedHelpers.getObjectField(ctrl, "mWifiManager");
            Object cfg = XposedHelpers.callMethod(wm, "getSoftApConfiguration");
            if (cfg != null) {
                try { ssid = (String) XposedHelpers.callMethod(cfg, "getSsid"); } catch (Throwable ignored) {}
                try { pass = (String) XposedHelpers.callMethod(cfg, "getPassphrase"); } catch (Throwable ignored) {}
                try { secType = (Integer) XposedHelpers.callMethod(cfg, "getSecurityType"); } catch (Throwable ignored) {}
            }
        } catch (Throwable t) { XposedBridge.log(TAG + " read SoftApConfiguration failed: " + t); }
        if (ssid == null || ssid.isEmpty()) {
            try { ssid = Settings.Secure.getString(c.getContentResolver(), SSID_KEY); } catch (Throwable ignored) {}
        }
        if (ssid == null || ssid.isEmpty()) ssid = "FixOw-Hotspot";
        if (pass == null || pass.isEmpty()) {
            // native open network -> sec 0; if security type is unknown fall back to WPA2 default
            if (secType == 0) pass = "";
            else pass = "88888888";
        }
        int sec = pass.isEmpty() ? 0 : 1;
        return new String[]{ssid, String.valueOf(sec), pass};
    }

    private static String state(Context c) {
        try { return Settings.Secure.getString(c.getContentResolver(), STATE_KEY); } catch (Throwable t) { return null; }
    }
    private static void writeState(Context c, String state, String error) {
        try { Settings.Secure.putString(c.getContentResolver(), STATE_KEY, state); } catch (Throwable ignored) {}
        try { Settings.Secure.putString(c.getContentResolver(), ERROR_KEY, error == null ? "" : error); } catch (Throwable ignored) {}
    }

    private static void pollState(final Object ctrl, final int attempt, final int extraSync) {
        MAIN.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    Context c = (Context) XposedHelpers.getObjectField(ctrl, "mContext");
                    if (c == null) return;
                    String st = state(c);
                    boolean transientState = "starting".equals(st) || "stopping".equals(st);
                    applyUi(ctrl, st, true);
                    if (transientState && attempt < 240) { pollState(ctrl, attempt + 1, extraSync); return; }
                    if (attempt < extraSync) { pollState(ctrl, attempt + 1, extraSync); return; }
                } catch (Throwable t) { XposedBridge.log(TAG + " poll failed: " + t); }
            }
        }, 500);
    }

    private static void applyUi(Object ctrl, String st, boolean showError) {
        try {
            Object sw = XposedHelpers.getObjectField(ctrl, "mSwitch");
            Object bar = XposedHelpers.getObjectField(ctrl, "mSwitchBar");
            boolean checked = "on".equals(st) || "starting".equals(st);
            boolean enabled = "on".equals(st) || "off".equals(st) || "error".equals(st) || st == null;
            XposedHelpers.callMethod(sw, "setChecked", checked);
            XposedHelpers.callMethod(bar, "setEnabled", enabled);
            String prev = LAST_STATE.get(ctrl);
            LAST_STATE.put(ctrl, st);
            if (showError && "error".equals(st) && !"error".equals(prev)) {
                Context c = (Context) XposedHelpers.getObjectField(ctrl, "mContext");
                String err = "";
                try { err = Settings.Secure.getString(c.getContentResolver(), ERROR_KEY); } catch (Throwable ignored) {}
                Toast.makeText(c, "热点启动失败" + (err == null || err.isEmpty() ? "" : "：" + err), Toast.LENGTH_LONG).show();
            }
        } catch (Throwable t) { XposedBridge.log(TAG + " applyUi failed: " + t); }
    }
}
