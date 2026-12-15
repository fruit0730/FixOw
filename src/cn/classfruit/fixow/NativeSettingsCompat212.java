package cn.classfruit.fixow;

import android.content.Context;
import android.content.res.TypedArray;
import android.os.Build;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;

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

    private NativeSettingsCompat212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        installSliceFix(loader);
        installPrintFix(loader);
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

    private static boolean printMissing(Object controller) {
        try {
            return XposedHelpers.getObjectField(controller, "mPrintManager") == null;
        } catch (Throwable t) {
            return false;
        }
    }
}
