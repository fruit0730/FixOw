package cn.classfruit.fixow;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * A.142 ships no com.android.systemui package. The framework's screen-capture consent
 * component (com.android.systemui/.media.MediaProjectionPermissionActivity) is therefore
 * missing, so screen recorders/casters crash when launching it. Redirect only that exact
 * component to the AOSP dialog ported into FixOw, and let FixOw's own uid ask
 * MediaProjectionManagerService for the projection token on behalf of the calling app.
 */
final class MediaProjection212 {
    private static final String MISSING_PACKAGE = "com.android.systemui";
    private static final String MISSING_ACTIVITY =
            "com.android.systemui.media.MediaProjectionPermissionActivity";
    private static final String[] FIXOW_PACKAGES = {
            "cn.classfruit.fixow.preview", "cn.classfruit.fixow"};
    private static final String TARGET_ACTIVITY =
            "cn.classfruit.fixow.MediaProjectionPermissionActivity";
    private static final String PERMISSION =
            "android.permission.MANAGE_MEDIA_PROJECTION";
    private static volatile ComponentName sTarget;
    private static volatile int[] sFixowUids = new int[0];

    private MediaProjection212() {}

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.a142) return;
        int installed = 0;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStackSupervisor", loader, "resolveIntent",
                    Intent.class, String.class, int.class, int.class, int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args != null && param.args.length > 0
                                    && param.args[0] instanceof Intent) {
                                rewrite((Intent) param.args[0]);
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStarter", loader, "execute",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object request = XposedHelpers.getObjectField(
                                        param.thisObject, "mRequest");
                                if (request != null) {
                                    Object intent = XposedHelpers.getObjectField(request, "intent");
                                    if (intent instanceof Intent) rewrite((Intent) intent);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.server.wm.ActivityStarter$Request", loader, "resolveActivity",
                    "com.android.server.wm.ActivityStackSupervisor",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object intent = XposedHelpers.getObjectField(
                                        param.thisObject, "intent");
                                if (intent instanceof Intent) rewrite((Intent) intent);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        try {
            XC_MethodHook grant = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length < 2
                            || !PERMISSION.equals(param.args[0])) return;
                    Object uidArg = param.args.length > 2 ? param.args[2] : param.args[1];
                    if (uidArg instanceof Integer && isFixowUid((Integer) uidArg)) {
                        param.setResult(PackageManager.PERMISSION_GRANTED);
                    }
                }
            };
            XposedHelpers.findAndHookMethod(
                    "com.android.server.pm.permission.PermissionManagerService", loader,
                    "checkUidPermission", String.class, int.class, grant);
            XposedHelpers.findAndHookMethod(
                    "com.android.server.pm.permission.PermissionManagerService", loader,
                    "checkPermission", String.class, String.class, int.class, grant);
            installed++;
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
        XposedBridge.log("FixOw: A.142 media projection hook installed (" + installed + "/4)");
        startResolver();
    }

    private static void rewrite(Intent intent) {
        if (intent == null || !isMissingComponent(intent.getComponent())) return;
        ComponentName target = sTarget;
        if (target == null) return;
        intent.setComponent(target);
        XposedBridge.log("FixOw: A.142 redirected media projection consent to "
                + target.flattenToShortString());
    }

    static boolean isMissingComponent(ComponentName component) {
        return component != null
                && MISSING_PACKAGE.equals(component.getPackageName())
                && MISSING_ACTIVITY.equals(component.getClassName());
    }

    private static boolean isFixowUid(int uid) {
        int[] uids = sFixowUids;
        for (int value : uids) {
            if (value == uid) return true;
        }
        return false;
    }

    private static void startResolver() {
        Thread thread = new Thread(() -> {
            for (int i = 0; i < 180; i++) {
                try {
                    Context context = systemContext();
                    if (context != null) {
                        PackageManager pm = context.getPackageManager();
                        ComponentName target = null;
                        for (String pkg : FIXOW_PACKAGES) {
                            try {
                                pm.getActivityInfo(new ComponentName(pkg, TARGET_ACTIVITY), 0);
                                target = new ComponentName(pkg, TARGET_ACTIVITY);
                                break;
                            } catch (Throwable ignored) {
                            }
                        }
                        int[] uids = new int[FIXOW_PACKAGES.length];
                        int count = 0;
                        for (String pkg : FIXOW_PACKAGES) {
                            try {
                                uids[count++] = pm.getPackageUid(pkg, 0);
                            } catch (Throwable ignored) {
                            }
                        }
                        if (count > 0) {
                            sFixowUids = java.util.Arrays.copyOf(uids, count);
                        }
                        if (target != null) {
                            if (sTarget == null) {
                                XposedBridge.log("FixOw: A.142 media projection target "
                                        + target.flattenToShortString());
                            }
                            sTarget = target;
                            if (count > 0) break;
                        }
                    }
                } catch (Throwable ignored) {
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }, "FixOwMediaProjection");
        thread.setDaemon(true);
        thread.start();
    }

    private static Context systemContext() {
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Object thread = XposedHelpers.callStaticMethod(threadClass, "currentActivityThread");
            if (thread != null) {
                Object context = XposedHelpers.callMethod(thread, "getSystemContext");
                if (context instanceof Context) return (Context) context;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
