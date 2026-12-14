package cn.classfruit.fixow;

import android.os.Build;

/** 每个进程固定一套映射。OWW212 还需在 Application.attach 核对当前 APK 版本。 */
final class WatchProfile {
    static final String SYSUI = "com.heytap.wearable.systemui";
    static final String LAUNCHER = "com.heytap.wearable.launcher";
    static final String HEALTH = "com.heytap.wearable.healthcenter";
    static final WatchProfile CURRENT = new WatchProfile(is212(Build.MODEL, Build.DEVICE, Build.DISPLAY));

    static boolean is212(String model, String device, String display) {
        return "OWW212".equalsIgnoreCase(model) || "OWW212".equalsIgnoreCase(device)
                || (display != null && display.startsWith("OWW212_"));
    }

    static boolean matches212(String pkg, String version) {
        return (SYSUI.equals(pkg) && "2.0.0_713bc8f_240429".equals(version))
                || (LAUNCHER.equals(pkg) && "3.0.0_96fb15e_260203".equals(version))
                || (HEALTH.equals(pkg) && "3.0.2_e753748_240513".equals(version));
    }

    final boolean oww212;
    final int watchFace, statusPanel, notificationPanel, wrapper, card, delete;
    final int shutdown, reboot, wristband, sos, detailBackground;
    final int[] clearIds, healthButtons, detailButtons;
    final String selectedColor, normalColor, icon, enabled, progress, brightnessIcon;

    WatchProfile(boolean oww212) {
        this.oww212 = oww212;
        // HeyLauncher: watch_face_layout, status_panel_view, notification_panel_view,
        // slideLayout, cl_item, btn_notification_delete
        watchFace = oww212 ? 0x7f090260 : 0x7f0a02b7;
        statusPanel = oww212 ? 0x7f09020b : 0x7f0a0257;
        notificationPanel = oww212 ? 0x7f090178 : 0x7f0a01af;
        wrapper = oww212 ? 0x7f0901ef : 0x7f0a0236;
        card = oww212 ? 0x7f090080 : 0x7f0a008f;
        delete = oww212 ? 0x7f090068 : 0x7f0a0073;
        clearIds = oww212 ? new int[]{0x7f090206, 0x7f090226, 0x7f090235, 0x7f090209}
                : new int[]{0x7f0a024f, 0x7f0a0274, 0x7f0a0285, 0x7f0a0255};
        selectedColor = oww212 ? "a" : "c";
        normalColor = oww212 ? "b" : "d";
        icon = oww212 ? "c" : "e";
        enabled = oww212 ? "g" : "h";
        progress = oww212 ? "h" : "i";
        brightnessIcon = oww212 ? "d" : "e";

        // HeySystemUI: slide_shutdown, slide_reboot, slide_wristband, slide_sos
        shutdown = oww212 ? 0x7f09018f : 0x7f0901e3;
        reboot = oww212 ? 0x7f09018d : 0x7f0901e1;
        wristband = oww212 ? 0x7f090191 : 0x7f0901e5;
        sos = oww212 ? 0x7f090190 : 0x7f0901e4;
        detailBackground = oww212 ? 0x7f090030 : 0x7f090285;
        detailButtons = oww212 ? new int[]{0x7f090035, 0x7f090043, 0x7f09004d}
                : new int[]{0x7f09005a};

        // HeyHealthCenter 3.0.2 中部分旧 ID 指向步数和热量文本，不能复用。
        healthButtons = oww212 ? new int[]{0x7f0a004b, 0x7f0a008d, 0x7f0a0091, 0x7f0a00fd,
                0x7f0a0070, 0x7f0a0074, 0x7f0a008e, 0x7f0a0098, 0x7f0a009b}
                : new int[]{0x7f0a0067, 0x7f0a004b, 0x7f0a007d, 0x7f0a0080, 0x7f0a0079};
    }
}
