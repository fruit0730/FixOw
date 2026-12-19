package cn.classfruit.fixow;

import android.os.Build;
import android.view.View;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142's all-files page uses FilterTouchesSwitchPreference, which sets
 * setFilterTouchesWhenObscured(true) on the row's root view. On this watch the
 * launcher's global overlay makes touches carry the obscured flag, so the AOSP
 * switch silently drops every tap. Clear that filter for this one preference so
 * the native all-files switch can actually grant the permission.
 */
final class AllFilesSettings212 {
    private static final String KEY = "app_ops_settings_switch";
    private static final int SWITCH_WIDGET_ID = 0x1020040;

    private AllFilesSettings212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.settings.widget.FilterTouchesSwitchPreference", loader,
                    "onBindViewHolder", "androidx.preference.PreferenceViewHolder",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object key = XposedHelpers.callMethod(param.thisObject, "getKey");
                                if (!KEY.equals(key)) return;
                                Object view = XposedHelpers.callMethod(
                                        param.args[0], "findViewById", SWITCH_WIDGET_ID);
                                if (view instanceof View) {
                                    ((View) view).getRootView()
                                            .setFilterTouchesWhenObscured(false);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            XposedBridge.log("FixOw: all-files switch touch filter relaxed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: all-files switch touch filter hook failed");
            XposedBridge.log(t);
        }
    }
}
