package cn.classfruit.fixow;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

/** Compatibility checks only. This does not claim that an Xposed hook is active. */
final class CompatibilityStatus {
    private CompatibilityStatus() {}

    static String report(Context context) {
        return report(context, WatchProfile.CURRENT);
    }

    static String report(Context context, WatchProfile profile) {
        StringBuilder result = new StringBuilder();
        result.append("设备与系统\n").append(Build.MODEL).append('\n')
                .append(Build.DISPLAY).append("\nAndroid ").append(Build.VERSION.RELEASE)
                .append(" / API ").append(Build.VERSION.SDK_INT)
                .append("\n\n兼容映射\n").append(profile.label())
                .append("\n\n系统兼容\n")
                .append(profile.supportsNativeCompat() ? "已知映射允许加载" : "当前固件未确认，系统兼容关闭")
                .append("\n\n系统应用版本\n");
        appendPackage(result, context, profile, "HeySystemUI", WatchProfile.SYSUI);
        appendPackage(result, context, profile, "Launcher", WatchProfile.LAUNCHER);
        appendPackage(result, context, profile, "健康中心", WatchProfile.HEALTH);
        return result.toString().trim();
    }

    private static void appendPackage(StringBuilder result, Context context, WatchProfile profile,
                                      String label, String packageName) {
        result.append(label).append('\n');
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(packageName, 0);
            result.append(info.versionName).append('\n')
                    .append(profile.matchesVersion(packageName, info.versionName)
                            ? "版本匹配，允许加载" : "版本不符，跳过此应用的 Hook");
        } catch (PackageManager.NameNotFoundException e) {
            result.append("未找到系统应用");
        }
        result.append("\n预期 ").append(profile.versionFor(packageName)).append("\n\n");
    }
}
