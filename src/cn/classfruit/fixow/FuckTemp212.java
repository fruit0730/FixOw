package cn.classfruit.fixow;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.res.Resources;
import android.os.Build;
import android.provider.Settings;

import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * FuckTemp: when OPPO's thermal controller would cut the baseband for high temperature, keep
 * the radio on and replace the "watch is hot" popup with a notification.
 *
 * system_server WatchTempController.turnOffModem() is where OPPO calls
 * TelephonyManager.setRadioPower(false): skin >=41.0C in normal use, >=42.5C during calls,
 * >=43.5C wrist-off, >=40.0C (or 39.0C on some builds) after 9 minutes of music, and battery
 * >=48.0C while charging. We skip that method and post a notification from system_server.
 *
 * In HeySystemUI c.f.b.a.a.D.i() dispatches warning popups: type 1/2 below 60C is D.h() (the
 * in-use "手表温度较高" popup) and type 4 is D.f() (the charging high-temp popup, same
 * use_high_temp layout/title). Both are suppressed. The over-temperature countdown (temp >=60),
 * low-temperature warning and battery warnings stay intact, as does the brightness reduction.
 * FuckTemp only prevents the baseband power-off and its popup.
 */
final class FuckTemp212 {
    static final String KEY = "fixow_temp";
    private static final String TAG = "FixOw: FuckTemp";
    private static final String CHANNEL_ID = "fixow_temp";
    private static final int NOTIFY_ID = 0x4654454D; // "FTEM"
    private static final String CONTENT_ZH =
            "将暂时调低亮度以降低手表温度。你可以尝试停止使用一些应用，如音乐、导航类应用。";
    private static final String CONTENT_EN =
            "Brightness will be temporarily lowered to cool down your watch. You can try stopping some power-hungry apps, such as music and navigation apps.";
    private static final String CONTROLLER = "com.android.server.temp.WatchTempController";
    private static final String WARN_VIEW = "c.f.b.a.a.D";
    private static final String WARN_PARAMS = "c.f.b.a.a.D$a";

    private FuckTemp212() {}

    static boolean enabled(Context context) {
        try {
            return Settings.Secure.getInt(context.getContentResolver(), KEY, 1) == 1;
        } catch (Throwable t) {
            return true;
        }
    }

    /** system_server hook: keep the baseband on and post the replacement notification. */
    static void install(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            XposedHelpers.findAndHookMethod(CONTROLLER, loader, "turnOffModem",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Context context = (Context) XposedHelpers.getObjectField(
                                        param.thisObject, "mContext");
                                if (context == null || !enabled(context)) return;
                                // Match turnOffModem()'s own early-return conditions before
                                // posting; otherwise the audio-in-wear call end and the
                                // setRadioPower(false) both stay skipped.
                                int enable = XposedHelpers.getIntField(
                                        param.thisObject, "mEnableWatchTemp");
                                boolean hasModem = XposedHelpers.getBooleanField(
                                        param.thisObject, "mHasModemFeature");
                                Object tm = XposedHelpers.getObjectField(
                                        param.thisObject, "mTelephonyManager");
                                if (enable == 0 || !hasModem || tm == null) return;
                                param.setResult(null);
                                postNotification(context);
                                XposedBridge.log(TAG + " blocked modem power-off, posted notification");
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " modem hook failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " modem hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " modem hook install failed");
            XposedBridge.log(t);
        }
    }

    /** HeySystemUI hook: suppress the high-temp popup that the notification replaces. */
    static void installSystemUI(final ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 30 || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        try {
            Class<?> params = XposedHelpers.findClass(WatchProfile.CURRENT.a142 ? WARN_PARAMS : "u1.w$c", loader);
            XposedHelpers.findAndHookMethod(WatchProfile.CURRENT.a142 ? WARN_VIEW : "u1.w", loader,
                    WatchProfile.CURRENT.a142 ? "i" : "H", params,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Context context = (Context) XposedHelpers.getObjectField(
                                        param.thisObject, "f");
                                if (context == null || !enabled(context)) return;
                                Object p = param.args[0];
                                int type = XposedHelpers.getIntField(p, "c");
                                float temp = floatField(p, "b");
                                boolean highTemp = ((type == 1 || type == 2) && temp < 60.0f)
                                        || type == 4;
                                if (!highTemp) return;
                                param.setResult(false);
                                XposedBridge.log(TAG + " suppressed high-temp popup type="
                                        + type + " temp=" + temp);
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " popup hook failed");
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " popup hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " popup hook install failed");
            XposedBridge.log(t);
        }
    }

    private static void postNotification(Context context) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                XposedBridge.log(TAG + " NotificationManager is null");
                return;
            }
            boolean zh = Locale.getDefault().getLanguage()
                    .toLowerCase(Locale.ROOT).startsWith("zh");
            String title = previousPopupTitle(context, zh);
            String content = zh ? CONTENT_ZH : CONTENT_EN;
            Notification.Builder builder;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                        zh ? "FixOw 温度提示" : "FixOw temperature notice",
                        NotificationManager.IMPORTANCE_HIGH);
                channel.setDescription(zh ? "手表温度较高时的提醒" : "Notice when the watch is hot");
                channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                channel.enableVibration(true);
                nm.createNotificationChannel(channel);
                builder = new Notification.Builder(context, CHANNEL_ID);
            } else {
                builder = new Notification.Builder(context);
            }
            builder.setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentTitle(title)
                    .setContentText(content)
                    .setStyle(new Notification.BigTextStyle().bigText(content))
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setCategory(Notification.CATEGORY_STATUS);
            nm.notify(NOTIFY_ID, builder.build());
            XposedBridge.log(TAG + " notification posted: " + title);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " notification post failed");
            XposedBridge.log(t);
        }
    }

    private static float floatField(Object obj, String name) throws Exception {
        java.lang.reflect.Field f = obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.getFloat(obj);
    }

    /** Use the exact title of the popup being replaced (HeySystemUI temp_high_title). */
    private static String previousPopupTitle(Context context, boolean zh) {
        String fallback = zh ? "手表温度较高" : "Watch overheated";
        try {
            Resources res = context.getPackageManager()
                    .getResourcesForApplication(WatchProfile.SYSUI);
            int id = res.getIdentifier("temp_high_title", "string", WatchProfile.SYSUI);
            if (id != 0) return res.getString(id);
        } catch (Throwable ignored) {
        }
        return fallback;
    }
}
