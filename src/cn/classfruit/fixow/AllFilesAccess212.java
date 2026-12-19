package cn.classfruit.fixow;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Build;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142 still ships the AOSP "All files access" settings pages, but marks both
 * activities exported=false. Apps calling ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
 * are rejected in system_server with a Permission Denial and can crash.
 * Allow just those two Settings activities to be started from other apps.
 */
final class AllFilesAccess212 {
    private static final String SETTINGS = "com.android.settings";
    private static final String APP_PAGE =
            SETTINGS + ".Settings$AppManageExternalStorageActivity";
    private static final String LIST_PAGE =
            SETTINGS + ".Settings$ManageExternalStorageActivity";
    private static final String ACTION_APP =
            "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION";
    private static final String ACTION_LIST =
            "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION";

    private AllFilesAccess212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStackSupervisor", loader,
                    "checkStartAnyActivityPermission",
                    Intent.class, ActivityInfo.class, String.class,
                    int.class, int.class, int.class, String.class, String.class,
                    boolean.class, boolean.class,
                    "com.android.server.wm.WindowProcessController",
                    "com.android.server.wm.ActivityRecord",
                    "com.android.server.wm.ActivityStack",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (allows(param.args)) param.setResult(true);
                        }
                    });
            XposedBridge.log("FixOw: all-files settings hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: all-files settings hook failed");
            XposedBridge.log(t);
        }
    }

    static boolean allows(Object[] args) {
        if (args == null || args.length < 2) return false;
        if (!(args[0] instanceof Intent) || !(args[1] instanceof ActivityInfo)) return false;
        Intent intent = (Intent) args[0];
        ActivityInfo info = (ActivityInfo) args[1];
        String action = intent.getAction();
        if (action == null || info == null || !SETTINGS.equals(info.packageName)) return false;
        if (ACTION_APP.equals(action)) return APP_PAGE.equals(info.name);
        if (ACTION_LIST.equals(action)) return LIST_PAGE.equals(info.name);
        return false;
    }
}
