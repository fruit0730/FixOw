package cn.classfruit.fixow;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * FuckTheme: unlock the day/night theme for the native AOSP Settings pages.
 *
 * A.142's AppTheme is a dark-only HeyTap theme and every native Settings activity inherits it.
 * SettingsActivity only switches to Theme.SubSettings *after* SettingsBaseActivity has already
 * inflated its layout, so the dark AppTheme stays visible even when dark mode is off. We apply
 * the proper Settings theme before inflation, then overlay the framework day/night theme.
 * For day mode we also apply Theme.Material.Light.LightStatusBar, which sets colorPrimaryDark
 * to material_grey_300 (#e0e0e0). EntityHeader (About "owner" header, battery header) uses
 * colorPrimaryDark as its background, while plain Material.Light sets it to material_grey_600
 * (a dark strip). Do NOT use Theme.DeviceDefault.Settings for this: on the watch its (watch)
 * variant resolves to the dark Theme.DeviceDefault, which undoes the day theme entirely.
 * FuckTheme can be disabled from the FixOw UI.
 */
final class NativeSettingsTheme212 {
    static final String KEY = "fixow_theme";
    private static boolean sLogged;
    private static int sThemeSettings = -1;
    private static int sThemeSubSettings = -1;
    private static int sLightStatusBarTheme = -1;

    private NativeSettingsTheme212() {}

    static boolean enabled(Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), KEY, 1) == 1;
        } catch (Throwable t) {
            return true;
        }
    }

    static void install(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        try {
            // Re-apply the framework day/night overlay after any setTheme(), including the
            // Theme_SubSettings call SettingsActivity makes after super.onCreate().
            XposedHelpers.findAndHookMethod("android.app.Activity", loader, "setTheme",
                    int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof Activity) {
                                Activity activity = (Activity) param.thisObject;
                                if (isTarget(activity) && enabled(activity)) {
                                    applyOverlay(activity);
                                }
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 FuckTheme setTheme hook failed");
            XposedBridge.log(t);
        }
        try {
            // SettingsBaseActivity is the common base of SettingsActivity (all Settings$* pages
            // and SubSettings) and standalone AOSP pages such as MobileNetworkActivity.
            XposedHelpers.findAndHookMethod(
                    "com.android.settings.core.SettingsBaseActivity", loader, "onCreate",
                    Bundle.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (!(param.thisObject instanceof Activity)) return;
                                Activity activity = (Activity) param.thisObject;
                                if (!isTarget(activity) || !enabled(activity)) return;
                                String cls = activity.getClass().getName();
                                if (sThemeSettings == -1) {
                                    Resources res = activity.getResources();
                                    String pkg = activity.getPackageName();
                                    sThemeSettings = res.getIdentifier(
                                            "Theme.Settings", "style", pkg);
                                    sThemeSubSettings = res.getIdentifier(
                                            "Theme.SubSettings", "style", pkg);
                                    if (sThemeSettings == 0) sThemeSettings = 0x7f130306;
                                    if (sThemeSubSettings == 0) sThemeSubSettings = 0x7f13030c;
                                }
                                int theme = "com.android.settings.SubSettings".equals(cls)
                                        ? sThemeSubSettings : sThemeSettings;
                                activity.setTheme(theme);
                                if (!sLogged) {
                                    sLogged = true;
                                    XposedBridge.log("FixOw: A.142 FuckTheme active");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 FuckTheme apply failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 FuckTheme hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 FuckTheme hook failed");
            XposedBridge.log(t);
        }
    }

    private static void applyOverlay(Activity activity) {
        try {
            Configuration config = activity.getResources().getConfiguration();
            boolean night = (config.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            if (night) {
                activity.getTheme().applyStyle(android.R.style.Theme_Material, true);
            } else {
                activity.getTheme().applyStyle(
                        android.R.style.Theme_Material_Light, true);
                // Material.Light's colorPrimaryDark is material_grey_600, which makes
                // EntityHeader (About "owner" header, battery header) a dark strip. The
                // framework Theme.Material.Light.LightStatusBar has no watch/dark variant and
                // sets colorPrimaryDark to material_grey_300 (#e0e0e0), restoring light headers
                // without overriding the day window/background colors or preferenceTheme.
                if (sLightStatusBarTheme == -1) {
                    sLightStatusBarTheme = activity.getResources().getIdentifier(
                            "Theme.Material.Light.LightStatusBar", "style", "android");
                    if (sLightStatusBarTheme == 0) sLightStatusBarTheme = 0x010302d5;
                }
                activity.getTheme().applyStyle(sLightStatusBarTheme, true);
            }
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 FuckTheme overlay failed");
            XposedBridge.log(t);
        }
    }

    private static boolean isTarget(Object obj) {
        String cls = obj.getClass().getName();
        if (cls.startsWith("com.android.settings.heytap.")) return false;
        if ("com.android.settings.SubSettings".equals(cls)) return true;
        if (cls.startsWith("com.android.settings.Settings$")) return true;
        for (Class<?> c = obj.getClass(); c != null; c = c.getSuperclass()) {
            String name = c.getName();
            if ("com.android.settings.SettingsActivity".equals(name)
                    || "com.android.settings.core.SettingsBaseActivity".equals(name)) {
                return true;
            }
        }
        return false;
    }
}
