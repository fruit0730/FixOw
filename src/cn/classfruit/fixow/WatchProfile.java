package cn.classfruit.fixow;

import android.os.Build;

/** 每个进程固定一套映射。OWW211/212 共用 A.142 系统应用映射。 */
final class WatchProfile {
    static final String SYSUI = "com.heytap.wearable.systemui";
    static final String LAUNCHER = "com.heytap.wearable.launcher";
    static final String HEALTH = "com.heytap.wearable.healthcenter";
    static final WatchProfile CURRENT = new WatchProfile(isA142Family(Build.MODEL, Build.DEVICE, Build.DISPLAY), isA291Build(Build.DISPLAY));

    static boolean isA142Family(String model, String device, String display) {
        return isA142Model(model) || isA142Model(device)
                || (display != null && (display.regionMatches(true, 0, "OWW211_", 0, 7)
                    || display.regionMatches(true, 0, "OWW212_", 0, 7)));
    }

    static boolean isA291Build(String display) {
        return display != null && display.matches("(?i)OWW221_11_A\\.291(?:_.*)?");
    }

    boolean supportsChargeTap() { return a291 && !a142; }

    boolean supportsNativeCompat() { return a142 || a291; }

    String versionFor(String pkg) {
        if (a142) return expectedVersion(pkg);
        if (SYSUI.equals(pkg)) return "3.0.0_5b0396d_260914";
        if (LAUNCHER.equals(pkg)) return "2.0.2_7141fbb_260930";
        if (HEALTH.equals(pkg)) return "4.0.3_35707a9_240617";
        return null;
    }

    boolean matchesVersion(String pkg, String version) {
        String expected = versionFor(pkg);
        return expected != null && expected.equals(version);
    }

    String label() { return a142 ? "OWW211 / OWW212 A.142" : a291 ? "OWW221 A.291" : "OWW221 UI"; }

    private static boolean isA142Model(String value) {
        return "OWW211".equalsIgnoreCase(value) || "OWW212".equalsIgnoreCase(value);
    }

    static boolean matchesA142(String pkg, String version) {
        String expected = expectedVersion(pkg);
        return expected != null && expected.equals(version);
    }

    static String expectedVersion(String pkg) {
        if (SYSUI.equals(pkg)) return "2.0.0_713bc8f_240429";
        if (LAUNCHER.equals(pkg)) return "3.0.0_96fb15e_260203";
        if (HEALTH.equals(pkg)) return "3.0.2_e753748_240513";
        return null;
    }

    final boolean a142, a291;
    final int watchFace, statusPanel, statusTile, notificationPanel, wrapper, card, delete;
    final int shutdown, reboot, wristband, sos, detailBackground;
    final int[] clearIds, healthButtons, detailButtons;
    final String selectedColor, normalColor, icon, enabled, progress, brightnessIcon;

    WatchProfile(boolean a142) { this(a142, false); }

    WatchProfile(boolean a142, boolean a291) {
        this.a142 = a142;
        this.a291 = a291;
        // HeyLauncher: watch_face_layout, status_panel_view, notification_panel_view,
        // slideLayout, cl_item, btn_notification_delete
        watchFace = a142 ? 0x7f090260 : 0x7f0a02b7;
        statusPanel = a142 ? 0x7f09020b : 0x7f0a0257;
        statusTile = a142 ? 0x7f090224 : 0;
        notificationPanel = a142 ? 0x7f090178 : 0x7f0a01af;
        wrapper = a142 ? 0x7f0901ef : 0x7f0a0236;
        card = a142 ? 0x7f090080 : 0x7f0a008f;
        delete = a142 ? 0x7f090068 : 0x7f0a0073;
        clearIds = a142 ? new int[]{0x7f090206, 0x7f090226, 0x7f090235, 0x7f090209}
                : new int[]{0x7f0a024f, 0x7f0a0274, 0x7f0a0285, 0x7f0a0255};
        selectedColor = a142 ? "a" : "c";
        normalColor = a142 ? "b" : "d";
        icon = a142 ? "c" : "e";
        enabled = a142 ? "g" : "h";
        progress = a142 ? "h" : "i";
        brightnessIcon = a142 ? "d" : "e";

        // HeySystemUI: slide_shutdown, slide_reboot, slide_wristband, slide_sos
        shutdown = a142 ? 0x7f09018f : 0x7f0901e3;
        reboot = a142 ? 0x7f09018d : 0x7f0901e1;
        wristband = a142 ? 0x7f090191 : 0x7f0901e5;
        sos = a142 ? 0x7f090190 : 0x7f0901e4;
        detailBackground = a142 ? 0x7f090030 : 0x7f090285;
        detailButtons = a142 ? new int[]{0x7f090035, 0x7f090043, 0x7f09004d}
                : new int[]{0x7f09005a};

        // HeyHealthCenter 3.0.2 中部分旧 ID 指向步数和热量文本，不能复用。
        healthButtons = a142 ? new int[]{0x7f0a004b, 0x7f0a008d, 0x7f0a0091, 0x7f0a00fd,
                0x7f0a0070, 0x7f0a0074, 0x7f0a008e, 0x7f0a0098, 0x7f0a009b}
                : new int[]{0x7f0a0067, 0x7f0a004b, 0x7f0a007d, 0x7f0a0080, 0x7f0a0079};
    }
}
