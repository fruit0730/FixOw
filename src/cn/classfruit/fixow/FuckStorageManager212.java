package cn.classfruit.fixow;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142's Storage Manager app crashes in DeletionHelperActivity.onCreate():
 * getActionBar() returns null because the watch theme has no ActionBar. The native Storage
 * page's "Manage storage" button launches this activity in the com.android.storagemanager
 * process. Apply a framework Material theme (which has an ActionBar) before the original
 * onCreate so getActionBar().setDisplayHomeAsUpEnabled(true) succeeds.
 */
final class FuckStorageManager212 {
    private static final String TAG = "FixOw: StorageManager";
    private static final String ACTIVITY = "com.android.storagemanager.deletionhelper.DeletionHelperActivity";

    private FuckStorageManager212() {}

    static void install(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(ACTIVITY, loader, "onCreate", Bundle.class,
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Activity a = (Activity) param.thisObject;
                                a.setTheme(android.R.style.Theme_Material);
                                XposedBridge.log(TAG + " applied Material theme for DeletionHelperActivity");
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " theme apply failed"); XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " hook failed"); XposedBridge.log(t);
        }
    }
}
