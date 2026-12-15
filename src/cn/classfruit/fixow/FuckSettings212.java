package cn.classfruit.fixow;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.provider.Settings;

import java.util.List;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * FuckSettings: append a "Native settings" row at the bottom of OPPO's SettingsMainActivity list.
 * The row is a normal DashboardBean so it uses OPPO's own list item layout, icon and scrolling.
 * Its action is rewritten in system_server to com.android.settings/.SubSettings (the AOSP
 * TopLevelSettings page), because OPPO's adapter always sets package=com.android.settings.
 */
final class FuckSettings212 {
    static final String KEY = "fixow_settings";
    private static final String ADAPTER = "com.android.settings.heytap.dashboard.DashboardWatchAdapter";
    private static final String BEAN = "com.android.settings.heytap.dashboard.DashboardBean";

    private FuckSettings212() {}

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
            XposedHelpers.findAndHookMethod(ADAPTER, loader, "setmList", List.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                if (param.args == null || param.args.length == 0
                                        || !(param.args[0] instanceof List)) return;
                                Object adapter = param.thisObject;
                                Context context = (Context) XposedHelpers.getObjectField(
                                        adapter, "mContext");
                                if (!enabled(context)) return;
                                @SuppressWarnings("unchecked")
                                List<Object> list = (List<Object>) param.args[0];
                                for (Object item : list) {
                                    if (item != null && NativeSettings212.ACTION_NATIVE_SETTINGS.equals(
                                            XposedHelpers.getObjectField(
                                                    item, "action"))) {
                                        return;
                                    }
                                }
                                Class<?> beanClass = XposedHelpers.findClass(BEAN, loader);
                                java.lang.reflect.Constructor<?> ctor = beanClass
                                        .getDeclaredConstructor();
                                ctor.setAccessible(true);
                                Object bean = ctor.newInstance();
                                boolean zh = Locale.getDefault().getLanguage()
                                        .toLowerCase(Locale.ROOT).startsWith("zh");
                                XposedHelpers.setObjectField(bean, "title",
                                        zh ? "原生设置" : "Native settings");
                                XposedHelpers.setObjectField(bean, "action",
                                        NativeSettings212.ACTION_NATIVE_SETTINGS);
                                XposedHelpers.setObjectField(bean, "eventId", "native_settings");
                                XposedHelpers.setIntField(bean, "iconId", pickIcon(context, list));
                                list.add(bean);
                                XposedBridge.log("FixOw: A.142 FuckSettings injected native settings entry");
                            } catch (Throwable t) {
                                XposedBridge.log("FixOw: A.142 FuckSettings inject failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: A.142 FuckSettings hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: A.142 FuckSettings hook failed");
            XposedBridge.log(t);
        }
    }

    private static int pickIcon(Context context, List<Object> list) {
        Resources res = context.getResources();
        int icon = res.getIdentifier("ic_launcher_settings", "drawable",
                context.getPackageName());
        if (icon == 0) {
            icon = res.getIdentifier("im_other_settings", "drawable",
                    context.getPackageName());
        }
        if (icon == 0 && list != null && !list.isEmpty()) {
            try {
                icon = XposedHelpers.getIntField(list.get(0), "iconId");
            } catch (Throwable ignored) {
            }
        }
        if (icon == 0) icon = android.R.drawable.ic_menu_manage;
        return icon;
    }
}
