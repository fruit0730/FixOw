package cn.classfruit.fixow;

import static cn.classfruit.fixow.WatchProfile.HEALTH;
import static cn.classfruit.fixow.WatchProfile.LAUNCHER;
import static cn.classfruit.fixow.WatchProfile.SYSUI;

import android.app.Notification;
import android.app.WallpaperManager;
import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.AttributeSet;
import android.util.Base64;
import android.view.View;
import android.view.ViewParent;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class Hook implements IXposedHookLoadPackage {
    private static final WatchProfile P = WatchProfile.CURRENT;
    private static final String[] HEALTH_BTN_TEXTS = {
            "测量压力", "了解压力", "查看详情", "了解更多", "去了解",
            "助眠冥想", "睡眠模式", "开始测量"};
    private static WeakReference<View> sLauncherDecor = new WeakReference<>(null);
    private static volatile Backdrop sBackdrop;
    private static Bitmap sPhotoCache;
    private static String sPhotoKey;
    // 图标缓存必须有上限：原来用无界 HashMap，每个通知过的应用都留一张 ARGB 位图（自适应图标
    // 转位图约 216×216≈180KB），装得多就能在 SystemUI/Launcher 里堆到几十 MB
    private static final android.util.LruCache<String, Bitmap> ICONS =
            new android.util.LruCache<String, Bitmap>(4 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value == null ? 0 : value.getAllocationByteCount();
                }
            };
    private static boolean sLocked;

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) {
        String pkg = lp.packageName;
        if ("com.android.storagemanager".equals(pkg)) {
            FuckStorageManager212.install(lp.classLoader);
            return;
        }
        if ("com.android.networkstack.inprocess".equals(pkg)) {
            FuckWlan212.installNetworkStack(lp.classLoader);
            return;
        }
        if ("android".equals(pkg)) {
            AppListPermission212.install(lp.classLoader);
            AllFilesAccess212.install(lp.classLoader);
            MediaProjection212.install(lp.classLoader);
            NativeSettings212.install(lp.classLoader);
            FuckTemp212.install(lp.classLoader);
            FuckWlan212.install(lp.classLoader);
            return;
        }
        if ("com.android.settings".equals(pkg)) {
            WirelessDebugging212.install(lp.classLoader);
            AllFilesSettings212.install(lp.classLoader);
            NativeSettingsCompat212.install(lp.classLoader);
            NativeSettingsTheme212.install(lp.classLoader);
            FuckSettings212.install(lp.classLoader);
            FuckWlan212.installSettings(lp.classLoader);
            return;
        }
        if (!SYSUI.equals(pkg) && !LAUNCHER.equals(pkg) && !HEALTH.equals(pkg)) return;
        // 每个进程核对自身 APK，防止 OTA 后误用混淆映射。
        hookAttach(lp);
    }

    private void installHooks(XC_LoadPackage.LoadPackageParam lp) {
        if (SYSUI.equals(lp.packageName)) {
            if (!P.a142) hookWhitelist(lp);
            hookSbnIcon(lp);
            hookKeyguardState(lp);
            hookPowerMenu(lp);
            if (P.supportsChargeTap()) ChargeTap.install(lp.classLoader);
            hookNotifRules(lp);
            hookSysuiMisc(lp);
            hookDetailCard(lp);
            hookVolumeBar(lp);
            hookKeyguardPin(lp);
            if (P.supportsNativeCompat()) FuckTemp212.installSystemUI(lp.classLoader);
        } else if (LAUNCHER.equals(lp.packageName)) {
            hookIcon(lp);
            hookSbnIcon(lp);
            hookGlassQuickCenter(lp);
            hookGlassControl(lp);
            hookGlobalWindow(lp);
            installCardAdd(lp);
            hookTiles(lp);
            hookBrightness(lp);
            hookVolumeBar(lp);
        } else if (HEALTH.equals(lp.packageName)) {
            hookGlassHealth(lp);
        }
    }

    private void hookGlassQuickCenter(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.heytap.wearable.launcher.quickcenter.view.QuickCenterView", lp.classLoader);
            Class<?> ws = XposedHelpers.findClass("com.heytap.wearable.launcher.Workspace", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "setWorkspace", ws, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    View qc = (View) p.thisObject;
                    GlassSurfaces.observe(qc, Hook::styleQuickCenter);
                    qc.post(() -> GlassSurfaces.redraw(qc));
                }
            });
            XposedBridge.log("FixOw: quick center glass hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: quick center glass hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookGlassControl(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> launch = XposedHelpers.findClass("com.heytap.wearable.launcher.Launcher", lp.classLoader);
            XposedHelpers.findAndHookMethod(launch, "onCreate", android.os.Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    final android.app.Activity act = (android.app.Activity) p.thisObject;
                    sLauncherDecor = new WeakReference<>(act.getWindow().getDecorView());
                    sBackdrop = null;
                }
            });
            XposedBridge.log("FixOw: control center glass hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: control center glass hook failed");
            XposedBridge.log(t);
        }
    }

    private static final Paint TILE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CLIP_PATH = new Path();
    private static final RectF CLIP_RECT = new RectF();
    private static final Consumer<View> INVALIDATE_GLASS_VIEW = View::invalidate;

    private static boolean inStatusPanel(View v) {
        ViewParent p = v.getParent();
        while (p instanceof View) {
            if (((View) p).getId() == P.statusPanel) return true;
            p = ((View) p).getParent();
        }
        return false;
    }

    private static boolean volumeTile(View tile) {
        // A.142 的 Wi-Fi、亮度和音量磁贴共用同一个 ID，音量使用宽版布局。
        return tile.getWidth() > tile.getHeight() * 1.25f;
    }

    private static boolean glassTileEnabled(View tile) {
        return on(volumeTile(tile) ? "fixow_sw_vol" : "fixow_sw_tiles");
    }

    private static void restoreTile(View v) {
        int[] cd = ORIG_CD.remove(v);
        if (cd != null) {
            try {
                XposedHelpers.setIntField(v, P.selectedColor, cd[0]);
                XposedHelpers.setIntField(v, P.normalColor, cd[1]);
            } catch (Throwable ignored) {
            }
        }
        restoreBg(v);
    }

    private void hookTiles(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.heytap.wearable.launcher.statusbar.view.LauncherToggleButton", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "onDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    boolean enabledGlass = glassTileEnabled(v);
                    boolean inPanel = inStatusPanel(v);
                    if (inPanel) GlassSurfaces.observe(v, INVALIDATE_GLASS_VIEW);
                    if (!enabledGlass || !inPanel) {
                        if (ORIG_CD.containsKey(v) || ORIG_BG.containsKey(v)) restoreTile(v);
                        return;
                    }
                    int w = v.getWidth(), h = v.getHeight();
                    if (w <= 0 || h <= 0) return;
                    if (w > h * 1.25f) {
                        try {
                            if (!ORIG_CD.containsKey(v)) {
                                ORIG_CD.put(v, new int[]{
                                        XposedHelpers.getIntField(v, P.selectedColor),
                                        XposedHelpers.getIntField(v, P.normalColor)});
                            }
                            XposedHelpers.setIntField(v, P.selectedColor, 0);
                            XposedHelpers.setIntField(v, P.normalColor, 0);
                            ensureGlass(v, 22);
                            Drawable icon = (Drawable) XposedHelpers.getObjectField(v, P.icon);
                            if (icon != null) icon.setColorFilter(glassStyle() == 1 ? 0xFFFFFFFF : 0xFF15181D,
                                    android.graphics.PorterDuff.Mode.SRC_IN);
                        } catch (Throwable t) {
                            XposedBridge.log(t);
                        }
                        return;
                    }
                    Canvas c = (Canvas) p.args[0];
                    try {
                        boolean checked = ((android.widget.CompoundButton) v).isChecked();
                        boolean enabled = XposedHelpers.getBooleanField(v, P.enabled);
                        Drawable icon = (Drawable) XposedHelpers.getObjectField(v, P.icon);
                        float r = Math.min(w, h) * 0.22f;
                        TILE_PAINT.setShader(null);
                        TILE_PAINT.setStyle(Paint.Style.FILL);
                        int style = glassStyle();
                        int tint = style == 1 ? (checked ? 0xAA363E4A : 0x6610141B)
                                : style == 2 ? (checked ? 0x66FFFFFF : 0x14FFFFFF)
                                : (checked ? 0xCCFFFFFF : 0x36FFFFFF);
                        TILE_PAINT.setColor(enabled ? tint : 0x10FFFFFF);
                        c.drawRoundRect(0, 0, w, h, r, r, TILE_PAINT);
                        if (icon != null) {
                            int s = Math.min(w, h);
                            int l = (w - s) / 2, t = (h - s) / 2;
                            icon.setBounds(l, t, l + s, t + s);
                            icon.setAlpha(enabled ? 255 : 102);
                            icon.setColorFilter(checked && enabled && style != 1 ? 0xFF15181D : 0xFFFFFFFF,
                                    android.graphics.PorterDuff.Mode.SRC_IN);
                            icon.draw(c);
                            icon.setColorFilter(null);
                        }
                        p.setResult(null);
                    } catch (Throwable t) {
                        // 字段不匹配时仍让原控件完成绘制。
                        XposedBridge.log(t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    if (!glassTileEnabled(v) || !inStatusPanel(v)) return;
                    int w = v.getWidth(), h = v.getHeight();
                    if (w <= 0 || h <= 0 || w <= h * 1.25f) return;
                    try {
                        Drawable icon = (Drawable) XposedHelpers.getObjectField(v, P.icon);
                        if (icon != null) icon.setColorFilter(null);
                        int lvl = 0;
                        try {
                            lvl = XposedHelpers.getIntField(v, P.progress);
                        } catch (Throwable ignored) {
                        }
                        if (lvl > 0) {
                            int ww = Math.min(lvl, w);
                            float r = Math.min(w, h) * 0.22f;
                            Canvas c = (Canvas) p.args[0];
                            int save = c.save();
                            // 复用 Path/RectF：这里每帧都 new 会持续产生垃圾并触发 GC
                            CLIP_RECT.set(0, 0, w, h);
                            CLIP_PATH.reset();
                            CLIP_PATH.addRoundRect(CLIP_RECT, r, r, Path.Direction.CW);
                            c.clipPath(CLIP_PATH);
                            TILE_PAINT.setShader(null);
                            TILE_PAINT.setStyle(Paint.Style.FILL);
                            TILE_PAINT.setColor(0xCCFFFFFF);
                            c.drawRect(0, 0, ww, h, TILE_PAINT);
                            c.restoreToCount(save);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: toggle tiles rebuild hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: toggle tiles hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookBrightness(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(P.a142 ? "j5.b" : "u5.b", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "onDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    if (!inStatusPanel(v)) return;
                    GlassSurfaces.observe(v, INVALIDATE_GLASS_VIEW);
                    if (!on("fixow_sw_tiles")) return;
                    Canvas c = (Canvas) p.args[0];
                    int w = v.getWidth(), h = v.getHeight();
                    if (w <= 0 || h <= 0) {
                        p.setResult(null);
                        return;
                    }
                    if (Math.abs(w - h) > Math.min(w, h) * 0.25f) return;
                    try {
                        boolean enabled = v.isEnabled();
                        float r = Math.min(w, h) * 0.22f;
                        TILE_PAINT.setShader(null);
                        int style = glassStyle();
                        TILE_PAINT.setColor(!enabled ? 0x10FFFFFF
                                : style == 1 ? 0x6610141B : style == 2 ? 0x14FFFFFF : 0x36FFFFFF);
                        c.drawRoundRect(0, 0, w, h, r, r, TILE_PAINT);
                        Drawable icon = (Drawable) XposedHelpers.getObjectField(v, P.brightnessIcon);
                        if (icon != null) {
                            int s = Math.min(w, h);
                            int l = (w - s) / 2, t = (h - s) / 2;
                            icon.setBounds(l, t, l + s, t + s);
                            icon.setAlpha(enabled ? 255 : 102);
                            icon.setColorFilter(0xFFFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN);
                            icon.draw(c);
                            icon.setColorFilter(null);
                        }
                        p.setResult(null);
                    } catch (Throwable t) {
                        // 字段不匹配时仍让原控件完成绘制。
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: brightness tile rebuild hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: brightness tile hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookVolumeBar(XC_LoadPackage.LoadPackageParam lp) {
        try {
            if (P.a142 && SYSUI.equals(lp.packageName)) {
                // HeySeekBar 没有重写 onDraw。只修改音量页面，避免挂到系统 SeekBar。
                XposedHelpers.findAndHookMethod("com.heytap.wearable.keyguard.volume.VolumeActivity",
                        lp.classLoader, "onStart", new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam p) {
                                View bar = ((android.app.Activity) p.thisObject).findViewById(0x7f090214);
                                if (bar == null) return;
                                GlassSurfaces.observe(bar, Hook::styleVolume);
                                styleVolume(bar);
                            }
                        });
                return;
            }
            Class<?> cls = XposedHelpers.findClass(
                    "com.heytap.wearable.support.widget.VolumeSeekBar", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "onDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam p) {
                    View v = (View) p.thisObject;
                    if (!on("fixow_sw_vol")) {
                        restoreBg(v);
                        return;
                    }
                    try {
                        ensureGlass(v, 24);
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: volume bar glass hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: volume bar hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookAttach(final XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod(android.app.Application.class, "attach", Context.class,
                    new XC_MethodHook() {
                        private boolean done;

                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            if (done) return;
                            Context c = (Context) p.args[0];
                            if (c == null || !lp.packageName.equals(c.getPackageName())) return;
                            done = true;
                            try {
                                String version = c.getPackageManager().getPackageInfo(lp.packageName, 0).versionName;
                                if (!P.matchesVersion(lp.packageName, version)) {
                                    XposedBridge.log("FixOw: " + P.label() + " unsupported, skipped " + lp.packageName + " " + version);
                                    return;
                                }
                                XposedBridge.log("FixOw: " + P.label() + " " + lp.packageName + " " + version);
                                installHooks(lp);
                            } catch (Throwable t) {
                                XposedBridge.log(t);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static void styleVolume(View bar) {
        styleGlass(bar, 24, on("fixow_sw_vol"));
    }

    private void installCardAdd(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod("android.view.ViewGroup", lp.classLoader,
                    "addView", View.class, int.class, android.view.ViewGroup.LayoutParams.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            View v = (View) p.args[0];
                            int id = v.getId();
                            if (id != P.card && id != P.wrapper) return;
                            if (!on("fixow_sw_notif")) return;
                            ViewParent par = v.getParent();
                            boolean in = false;
                            while (par instanceof View) {
                                View pv = (View) par;
                                if (pv.getId() == P.notificationPanel) {
                                    in = true;
                                    break;
                                }
                                par = pv.getParent();
                            }
                            if (!in) return;
                            if (id == P.card) {
                                ensureGlass(v, 26);
                            } else {
                                clearGlass(v);
                            }
                        }
                    });
            XposedBridge.log("FixOw: card add hook installed");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: card add hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookGlobalWindow(XC_LoadPackage.LoadPackageParam lp) {
        // 这里原本还挂了 android.view.WindowManagerImpl.addView 去抓 GlobalWindowContainerView，
        // 但那个字段没有任何读取方，却给每次加窗口都加了一次字符串比较和强引用滞留，已删。
        hookPanel(lp, "com.heytap.wearable.launcher.statusbar.view.StatusPanelView");
        hookPanel(lp, "com.heytap.wearable.launcher.notification.view.NotificationPanelView");
    }

    private void hookPanel(XC_LoadPackage.LoadPackageParam lp, String clsName) {
        try {
            Class<?> cls = XposedHelpers.findClass(clsName, lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "onViewStartShowing", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    View panel = (View) p.thisObject;
                    GlassSurfaces.observe(panel, Hook::applyBackdrop);
                    panel.post(() -> GlassSurfaces.redraw(panel));
                    if (panel.getId() == P.notificationPanel) {
                        panel.postDelayed(() -> styleNotification(panel), 400);
                    }
                }
            });
            XposedBridge.log("FixOw: panel hook installed " + clsName.substring(clsName.lastIndexOf('.') + 1));
        } catch (Throwable t) {
            XposedBridge.log("FixOw: panel hook failed " + clsName);
            XposedBridge.log(t);
        }
    }

    // 主线程维护当前请求和等待中的面板。任务对象本身就是版本标识。
    // 保留至多一个待执行任务，快速切换设置时丢弃已被取代的排队任务。
    private static final class Backdrop {
        private static final Handler MAIN = new Handler(Looper.getMainLooper());
        private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(
                1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1),
                new ThreadPoolExecutor.DiscardOldestPolicy());
        static {
            WORKER.allowCoreThreadTimeOut(true);
        }

        final int radius, style;
        final long started = SystemClock.elapsedRealtime();
        final WeakHashMap<View, Float> panels = new WeakHashMap<>();
        Bitmap result;

        Backdrop(int radius, int style) {
            this.radius = radius;
            this.style = style;
        }

        boolean matches(int br, int st) {
            return radius == br && style == st && SystemClock.elapsedRealtime() - started < 30_000;
        }

        void load(Bitmap shot) {
            WORKER.execute(() -> {
                if (sBackdrop != this) return;
                Bitmap base = null;
                try {
                    if (shot != null && !isMostlyDark(shot)) base = blur(shot, radius);
                    if (base == null) base = fallbackBase(radius);
                } catch (Throwable t) {
                    XposedBridge.log(t);
                }
                Bitmap ready = base;
                MAIN.post(() -> finish(ready));
            });
        }

        void finish(Bitmap ready) {
            if (sBackdrop != this) return;
            if (ready == null || !on("fixow_sw_bg") || !matches(blurRadius(), glassStyle())) {
                sBackdrop = null;
                return;
            }
            result = ready;
            for (Map.Entry<View, Float> item : panels.entrySet()) {
                View panel = item.getKey();
                if (panel.isAttachedToWindow()) {
                    try {
                        setGlassBg(panel, new GlassDrawable(ready, item.getValue(), style));
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            }
            panels.clear();
        }
    }

    private static void requestBackdrop(View panel) {
        requestRoundedBackdrop(panel, 0);
    }

    private static void requestRoundedBackdrop(View panel, float radius) {
        int br = blurRadius(), st = glassStyle();
        if (sBackdrop != null && sBackdrop.matches(br, st)) {
            if (sBackdrop.result != null) {
                setGlassBg(panel, new GlassDrawable(sBackdrop.result, radius, st));
            } else {
                sBackdrop.panels.put(panel, radius);
            }
            return;
        }
        View decor = sLauncherDecor.get();
        View wf = decor == null ? null : decor.findViewById(P.watchFace);
        // 只缓存成品。截图失败或过暗时直接使用当前照片，避免反复续期旧表盘。
        Backdrop next = new Backdrop(br, st);
        sBackdrop = next;
        next.panels.put(panel, radius);
        next.load(wf == null ? null : snapshot(wf));
    }

    private static void styleQuickCenter(View center) {
        if (on("fixow_sw_bg")) requestRoundedBackdrop(center, 34);
        else restoreBg(center);
    }

    private static void applyBackdrop(View panel) {
        boolean background = on("fixow_sw_bg");
        if (background) requestBackdrop(panel);
        else restoreBg(panel);
        for (int id : P.clearIds) {
            View child = panel.findViewById(id);
            if (child == null) continue;
            if (background) clearGlass(child);
            else restoreBg(child);
        }
        if (P.a142 && panel.getId() == P.statusPanel) {
            List<View> tiles = new ArrayList<>();
            collectById(panel, P.statusTile, tiles);
            for (View tile : tiles) tile.invalidate();
        }
        if (panel instanceof android.view.ViewGroup && panel.getId() == P.notificationPanel) {
            android.view.ViewGroup group = (android.view.ViewGroup) panel;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getClass().getName().contains("Recycler")) continue;
                if (background) clearGlass(child);
                else restoreBg(child);
            }
            styleNotification(panel);
        }
        XposedBridge.log("FixOw: panel glass applied (bg=" + background + ")");
    }

    private static void styleNotification(View panel) {
        boolean enabled = on("fixow_sw_notif");
        List<View> wrappers = new ArrayList<>();
        collectById(panel, P.wrapper, wrappers);
        for (View wrapper : wrappers) {
            if (enabled) clearGlass(wrapper);
            else restoreBg(wrapper);
        }
        List<View> cards = new ArrayList<>();
        collectById(panel, P.card, cards);
        for (View card : cards) styleGlass(card, 26, enabled);
        styleGlass(panel.findViewById(P.delete), 30, enabled);
    }

    private void hookGlassHealth(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.heytap.wearable.healthcenter.view.widget.NoLimitViewPager", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "onAttachedToWindow", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    View pager = (View) p.thisObject;
                    GlassSurfaces.observe(pager, Hook::styleHealth);
                    pager.post(() -> GlassSurfaces.redraw(pager));
                }
            });
            XposedHelpers.findAndHookMethod(cls, "dispatchOnPageSelected", int.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    View pager = (View) p.thisObject;
                    pager.post(() -> {
                        if (on("fixow_glass_hc")) applyHealthButtons(pager);
                    });
                }
            });
            XposedBridge.log("FixOw: health center glass hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: health center glass hook failed");
            XposedBridge.log(t);
        }
    }

    private static void styleHealth(View pager) {
        View root = pager.getRootView();
        if (P.a142 && pager.getParent() instanceof View) {
            // A.142 的 layout_main_window 将原厂黑底直接设在 MainWindowView 上。
            View container = (View) pager.getParent();
            if ("com.heytap.wearable.healthcenter.view.MainWindowView".equals(container.getClass().getName())) {
                root = container;
            }
        }
        if (!on("fixow_glass_hc")) {
            restoreSubtree(root);
            return;
        }
        Bitmap base = photoBase();
        if (base != null) base = blur(base, blurRadius());
        if (base == null) base = wallpaperBlur();
        if (base == null) base = frostBase();
        setGlassBg(root, new GlassDrawable(base, 34, glassStyle()));
        if (root != pager) clearGlass(pager);
        XposedBridge.log("FixOw: health center glass applied (buttons=" + applyHealthButtons(pager) + ")");
    }

    private void hookKeyguardPin(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(
                    "com.heytap.wearable.keyguard.security.ColorNumericKeyboard", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, "a", Context.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    android.view.ViewGroup g = (android.view.ViewGroup) p.thisObject;
                    PinStyle pin = PINS.get(g);
                    if (pin == null) {
                        pin = new PinStyle(g);
                        PINS.put(g, pin);
                        g.addOnAttachStateChangeListener(pin);
                    }
                    pin.schedule();
                }
            });
            XposedBridge.log("FixOw: keyguard pin hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: keyguard pin hook failed");
            XposedBridge.log(t);
        }
    }

    // 锁屏可能复用键盘及根窗口。只还原本次写过、且 OEM 尚未替换的背景。
    private static final WeakHashMap<View, PinStyle> PINS = new WeakHashMap<>();

    private static final class PinStyle implements View.OnAttachStateChangeListener, Runnable {
        final WeakReference<android.view.ViewGroup> keyboard;
        final List<Runnable> undo = new ArrayList<>();

        PinStyle(android.view.ViewGroup g) {
            keyboard = new WeakReference<>(g);
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            schedule();
        }

        void schedule() {
            View v = keyboard.get();
            if (v == null || !v.isAttachedToWindow()) return;
            v.removeCallbacks(this);
            v.postDelayed(this, 400);
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            v.removeCallbacks(this);
            restore();
        }

        private void set(View view, Drawable next) {
            WeakReference<View> ref = new WeakReference<>(view);
            Drawable original = view.getBackground();
            undo.add(() -> {
                View v = ref.get();
                if (v != null && v.getBackground() == next) v.setBackground(original);
            });
            view.setBackground(next);
        }

        private void restore() {
            for (int i = undo.size() - 1; i >= 0; i--) {
                try {
                    undo.get(i).run();
                } catch (RuntimeException t) {
                    XposedBridge.log(t);
                }
            }
            undo.clear();
        }

        @Override
        public void run() {
            try {
                restore();
                android.view.ViewGroup g = keyboard.get();
                if (g == null || !g.isAttachedToWindow()) return;
                boolean lock = on("fixow_sw_lock");
                boolean lockBg = off("fixow_sw_lock_bg");
                if (!lock && !lockBg) return;
                int style = glassStyle();
                if (lockBg) {
                    View root = g.getRootView();
                    Bitmap base = photoBase();
                    if (base != null) base = blur(base, blurRadius());
                    if (base == null) base = wallpaperBlur();
                    if (base == null) base = frostBase();
                    set(root, new GlassDrawable(base, 0, style));
                    List<View> all = new ArrayList<>();
                    collectAll(root, all);
                    for (View v : all) {
                        if (v.getBackground() == null || v.getBackground() instanceof GlassDrawable) continue;
                        String cn = v.getClass().getName();
                        if (cn.startsWith("com.heytap.wearable.keyguard")
                                || cn.equals("android.view.View")
                                || cn.equals("android.widget.FrameLayout")
                                || cn.equals("android.widget.RelativeLayout")
                                || cn.equals("android.widget.LinearLayout")
                                || cn.contains("CustomKeyguardPINView")
                                || cn.contains("ColorNumericKeyboard")) {
                            set(v, new ColorDrawable(0x00000000));
                        }
                    }
                }
                if (lock) styleDigits(g, 0, style);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
        }

        private void styleDigits(android.view.ViewGroup g, int depth, int style) {
            if (depth > 2) return;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof android.widget.TextView) {
                    CharSequence text = ((android.widget.TextView) c).getText();
                    String digit = text == null ? "" : text.toString().trim();
                    if (digit.length() == 1 && Character.isDigit(digit.charAt(0))) {
                        set(c, new GlassDrawable(null, 28, style, true));
                    }
                }
                if (c instanceof android.view.ViewGroup) {
                    styleDigits((android.view.ViewGroup) c, depth + 1, style);
                }
            }
        }
    }

    private void hookSbnIcon(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod(StatusBarNotification.class, "getNotification",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            if (!on("fixow_icon")) return;
                            Notification n = (Notification) p.getResult();
                            if (n == null || n.getLargeIcon() != null) return;
                            StatusBarNotification sbn = (StatusBarNotification) p.thisObject;
                            Bitmap b = appIcon(sbn.getPackageName());
                            if (b != null) {
                                XposedHelpers.setObjectField(n, "mLargeIcon", Icon.createWithBitmap(b));
                                XposedBridge.log("FixOw: injected largeIcon for " + sbn.getPackageName());
                            }
                        }
                    });
            XposedBridge.log("FixOw: sbn.getNotification icon fallback hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: sbn icon hook failed");
            XposedBridge.log(t);
        }
    }

    private static Context app() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            return (Context) at.getMethod("currentApplication").invoke(null);
        } catch (Throwable t) {
            return null;
        }
    }

    // 每个进程只监听实际用到的键。收不到通知时靠按需过期兜底，不做轮询。
    private static final HashMap<String, Setting> CFG = new HashMap<>();

    private static final class GlassSurfaces implements View.OnAttachStateChangeListener {
        private static final GlassSurfaces INSTANCE = new GlassSurfaces();
        private final WeakHashMap<View, Consumer<View>> surfaces = new WeakHashMap<>();

        static void observe(View view, Consumer<View> style) {
            if (INSTANCE.surfaces.put(view, style) == null) view.addOnAttachStateChangeListener(INSTANCE);
        }

        static void redraw(View view) {
            Consumer<View> style = INSTANCE.surfaces.get(view);
            if (style == null || !view.isAttachedToWindow()) return;
            try {
                style.accept(view);
            } catch (RuntimeException t) {
                XposedBridge.log(t);
            }
        }

        static void refresh() {
            for (View view : new ArrayList<>(INSTANCE.surfaces.keySet())) redraw(view);
        }

        @Override public void onViewAttachedToWindow(View view) {
            view.post(() -> redraw(view));
        }

        @Override public void onViewDetachedFromWindow(View view) {}
    }

    private static final class Setting extends ContentObserver {
        final String key;
        final boolean observed;
        int value;
        long expires;

        Setting(ContentResolver resolver, String key) {
            super(new Handler(Looper.getMainLooper()));
            this.key = key;
            boolean registered = false;
            try {
                resolver.registerContentObserver(Settings.Secure.getUriFor(key), false, this);
                registered = true;
            } catch (RuntimeException ignored) {
                // 部分固件限制跨进程监听，改用短缓存。
            }
            observed = registered;
        }

        @Override
        public void onChange(boolean selfChange) {
            synchronized (CFG) {
                expires = 0;
            }
            boolean appearance = "fixow_bg".equals(key) || "fixow_style".equals(key) || "fixow_blur".equals(key);
            if (appearance || "fixow_sw_bg".equals(key)) {
                sBackdrop = null;
            }
            if (appearance || "fixow_sw_lock".equals(key) || "fixow_sw_lock_bg".equals(key)) {
                for (PinStyle pin : PINS.values()) pin.schedule();
            }
            if (appearance || key.startsWith("fixow_sw_") || "fixow_glass_hc".equals(key)) {
                GlassSurfaces.refresh();
            }
        }
    }

    private static int cfg(String key, int def) {
        synchronized (CFG) {
            long now = SystemClock.elapsedRealtime();
            Setting item = CFG.get(key);
            if (item != null && now < item.expires) return item.value;
            Context context = app();
            if (context == null) return def;
            try {
                ContentResolver resolver = context.getContentResolver();
                if (item == null) {
                    item = new Setting(resolver, key);
                    CFG.put(key, item);
                    if ("fixow_sw_bg".equals(key)) {
                        // 照片是字符串，仅在面板使用回退图时读取。
                        CFG.computeIfAbsent("fixow_bg", photo -> new Setting(resolver, photo));
                    }
                }
                item.value = Settings.Secure.getInt(resolver, key, def);
                item.expires = now + (item.observed ? 30_000 : 1_000);
                return item.value;
            } catch (RuntimeException ignored) {
                return def;
            }
        }
    }

    static boolean on(String key) {
        return cfg(key, 1) == 1;
    }

    static boolean off(String key) {
        return cfg(key, 0) == 1;
    }

    private void hookWhitelist(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod("w4.y", lp.classLoader, "b",
                    StatusBarNotification.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            if (on("fixow_bypass")) {
                                p.setResult(true);
                            }
                        }
                    });
            XposedBridge.log("FixOw: whitelist gate hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: whitelist hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookKeyguardState(XC_LoadPackage.LoadPackageParam lp) {
        // 两版都按原有锁屏状态机读写。A.142 同名重载分别接收 Bundle 与两个 long。
        try {
            Class<?> cls = XposedHelpers.findClass(P.a142 ? "c.f.b.a.F" : "t1.w", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, P.a142 ? "a" : "q", android.os.Bundle.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    sLocked = true;
                }
            });
            XposedHelpers.findAndHookMethod(cls, P.a142 ? "a" : "r", long.class, long.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    sLocked = false;
                }
            });
            XposedHelpers.findAndHookMethod(cls, P.a142 ? "e" : "i", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    Object r = p.getResult();
                    if (r instanceof Boolean) sLocked = (Boolean) r;
                }
            });
            XposedBridge.log("FixOw: keyguard state tracker hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: keyguard state tracker failed");
            XposedBridge.log(t);
        }
    }

    private void hookPowerMenu(XC_LoadPackage.LoadPackageParam lp) {
        String dialog = P.a142 ? "c.f.b.e.l.i" : "y5.c";
        // 电源菜单是 4 个硬编码滑动项（关机/重启/表带模式/紧急呼叫），没有列表适配器可改
        // 4 个条目各自独立分叉：0=跟随系统 1=仅解锁 2=仅锁屏 3=始终隐藏（默认全 0，等于固件原样）
        try {
            XposedHelpers.findAndHookMethod(dialog, lp.classLoader, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        android.app.Dialog d = (android.app.Dialog) p.thisObject;
                        if (d.getWindow() == null) return;
                        final View root = d.getWindow().getDecorView();
                        applyPowerMenu(root);
                        // OEM 会在 show 之后再刷一次可见性，排到消息队列尾部补一次
                        root.post(new Runnable() {
                            @Override
                            public void run() {
                                applyPowerMenu(root);
                            }
                        });
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: power menu show hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: power menu show hook failed");
            XposedBridge.log(t);
        }
        // 系统刷新轻智能模式条目时，先恢复原值，再重新应用用户设置。
        try {
            XposedHelpers.findAndHookMethod(dialog, lp.classLoader, P.a142 ? "a" : "k", boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            // 只处理当前对话框。
                            if (HIDDEN_ROWS.isEmpty()) return;
                            android.view.Window w = ((android.app.Dialog) p.thisObject).getWindow();
                            if (w != null && w.peekDecorView() != null) {
                                setRow(w.peekDecorView(), P.wristband, true);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            try {
                                android.app.Dialog d = (android.app.Dialog) p.thisObject;
                                if (d.getWindow() != null) applyPowerMenu(d.getWindow().getDecorView());
                            } catch (Throwable t) {
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: power menu row refresh hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: power menu row refresh failed");
            XposedBridge.log(t);
        }
        try {
            XposedHelpers.findAndHookMethod(P.a142 ? "c.f.b.e.l.B" : "y5.p", lp.classLoader,
                    P.a142 ? "e" : "F", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        Object dlg = XposedHelpers.getObjectField(p.thisObject, "h");
                        if (dlg instanceof android.app.Dialog) {
                            android.view.Window w = ((android.app.Dialog) dlg).getWindow();
                            if (w != null) applyPowerMenu(w.getDecorView());
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: power menu controller hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: power menu controller failed");
            XposedBridge.log(t);
        }
        if (P.a142) {
            hookShutdownSlider(lp, "c.f.b.e.l.w", "a"); // 日常电源菜单
            hookShutdownSlider(lp, "c.f.b.e.l.C", "a"); // 首次设置电源菜单
        } else {
            hookShutdownSlider(lp, "y5.p$a", "b");
        }
    }

    private void hookShutdownSlider(XC_LoadPackage.LoadPackageParam lp, String owner, String method) {
        try {
            XposedHelpers.findAndHookMethod(owner, lp.classLoader, method, View.class, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            if (!Boolean.TRUE.equals(p.args[1]) || !off("fixow_pm_nopoweroff")) return;
                            try {
                                Object tag = ((View) p.args[0]).getTag();
                                if (tag != null && "shutdown".equals(tag.toString())) {
                                    p.setResult(null);
                                    XposedBridge.log("FixOw: shutdown action blocked");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: power action dispatcher hooked " + owner);
        } catch (Throwable t) {
            XposedBridge.log("FixOw: power action hook failed");
            XposedBridge.log(t);
        }
    }

    private void hookNotifRules(XC_LoadPackage.LoadPackageParam lp) {
        gate(lp, "com.heytap.wearable.systemui.notification.receiver.SellModeReceiver", "onReceive",
                "fixow_ntf_nosellclear", null, true, Context.class, android.content.Intent.class);
        if (P.a142) {
            NotificationRules212.install(lp.classLoader);
            // A.142 判断间隔是否 <= 10 秒，与 OWW221 的超时判断方向相反。
            try {
                Class<?> record = XposedHelpers.findClass("c.f.b.e.f.i.c", lp.classLoader);
                gate(lp, "c.f.b.e.f.h.r", "b", "fixow_ntf_stale", true, false, record);
            } catch (Throwable t) {
                XposedBridge.log(t);
            }
            return;
        }
        gate(lp, "com.heytap.wearable.systemui.notification.data.local.LocalNotificationService",
                "f", "fixow_ntf_canpost", true, false, StatusBarNotification.class);
        gate(lp, "p5.g", "b", "fixow_ntf_nomode", new boolean[]{true, true, true}, false,
                Notification.class, String.class);
        gate(lp, "x4.g", "x", "fixow_ntf_nomute", false, false, Notification.class);
        gate(lp, "y2.b", "c", "fixow_ntf_offwrist", false, false);
        try {
            Class<?> item = XposedHelpers.findClass(
                    "com.heytap.wearable.systemui.notification.sdk.bean.NotificationItem", lp.classLoader);
            gate(lp, "com.heytap.wearable.systemui.notification.manager.r", "l",
                    "fixow_ntf_stale", false, false, item);
        } catch (Throwable t) {
            XposedBridge.log("FixOw: stale gate skipped");
        }
    }

    private void hookSysuiMisc(XC_LoadPackage.LoadPackageParam lp) {
        gate(lp, P.a142 ? "c.f.b.e.f.b.k" : "g4.e", P.a142 ? "e" : "h", "fixow_ntf_keepopen", null, true);
        gate(lp, P.a142 ? "c.f.a.a.b.a" : "r1.a", P.a142 ? "a" : "e", "fixow_aod_color", true, false, Context.class);
        try {
            XposedHelpers.findAndHookMethod(
                    "com.heytap.wearable.keyguard.charge.LowBatteryAutoSwitchRsModeView",
                    lp.classLoader, "onAttachedToWindow", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam p) {
                            if (!off("fixow_norlowbatt")) return;
                            try {
                                ((View) p.thisObject).setVisibility(View.GONE);
                                XposedBridge.log("FixOw: low battery prompt hidden");
                            } catch (Throwable t) {
                                XposedBridge.log(t);
                            }
                        }
                    });
            XposedBridge.log("FixOw: low battery view hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: low battery hook failed");
            XposedBridge.log(t);
        }
    }

    /** mode: 0=跟随系统 1=仅解锁显示 2=仅锁屏显示 3=始终隐藏 */
    private static boolean show(int mode, boolean locked) {
        switch (mode) {
            case 1:
                return !locked;
            case 2:
                return locked;
            case 3:
                return false;
            default:
                return true;
        }
    }

    private static void applyPowerMenu(View root) {
        if (root == null) return;
        int off = cfg("fixow_pm_shutdown", 0), rst = cfg("fixow_pm_restart", 0);
        int smt = cfg("fixow_pm_smart", 0), sos = cfg("fixow_pm_sos", 0);
        if ((off | rst | smt | sos) == 0 && HIDDEN_ROWS.isEmpty()) return;   // 全默认：完全不碰
        boolean locked = sLocked;
        setRow(root, P.shutdown, show(off, locked));
        setRow(root, P.reboot, show(rst, locked));
        setRow(root, P.wristband, show(smt, locked));
        setRow(root, P.sos, show(sos, locked));
        XposedBridge.log("FixOw: power menu rows off=" + off + " rst=" + rst + " smt=" + smt
                + " sos=" + sos + " locked=" + locked);
    }

    // 每个条目都有固定高度的外层壳，只藏里面的按钮和图标会留下空位，所以收起 slide 的父容器
    private static void setRow(View root, int slideId, boolean visible) {
        View s = root.findViewById(slideId);
        if (s == null) return;
        ViewParent par = s.getParent();
        if (!(par instanceof View)) return;
        View row = (View) par;
        if (visible) {
            Integer orig = HIDDEN_ROWS.remove(row);
            if (orig != null && row.getVisibility() == View.GONE) row.setVisibility(orig);
        } else if (row.getVisibility() != View.GONE) {
            HIDDEN_ROWS.put(row, row.getVisibility());
            row.setVisibility(View.GONE);
        }
    }

    private static final WeakHashMap<View, Integer> HIDDEN_ROWS = new WeakHashMap<>();

    /** 按开关改写目标方法的返回值；before=true 时连原方法一起跳过（void 方法传 forced=null）。 */
    private void gate(XC_LoadPackage.LoadPackageParam lp, String cls, String method, final String key,
                      final Object forced, final boolean before, Class<?>... params) {
        Object[] args = new Object[params.length + 1];
        System.arraycopy(params, 0, args, 0, params.length);
        args[params.length] = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam p) {
                if (before && off(key)) p.setResult(forced);
            }

            @Override
            protected void afterHookedMethod(MethodHookParam p) {
                if (!before && off(key)) p.setResult(forced);
            }
        };
        try {
            XposedHelpers.findAndHookMethod(cls, lp.classLoader, method, args);
            XposedBridge.log("FixOw: gate " + key + " -> " + cls + "." + method);
        } catch (Throwable t) {
            XposedBridge.log("FixOw: gate " + key + " failed (" + cls + "." + method + ")");
        }
    }

    private void hookDetailCard(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> cls = XposedHelpers.findClass(P.a142 ? "c.f.b.e.f.l.d.K" : "e5.c", lp.classLoader);
            XposedHelpers.findAndHookMethod(cls, P.a142 ? "a" : "G", Context.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam p) {
                    try {
                        Object self = p.thisObject;
                        View card = P.a142 ? ((View) self).findViewById(0x7f090105)
                                : (View) XposedHelpers.getObjectField(self, "u");
                        if (card == null) return;
                        GlassSurfaces.observe(card, Hook::styleDetail);
                        styleDetail(card);
                    } catch (Throwable t) {
                        XposedBridge.log(t);
                    }
                }
            });
            XposedBridge.log("FixOw: detail card hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: detail card hook failed");
            XposedBridge.log(t);
        }
    }

    private static void styleDetail(View card) {
        boolean enabled = on("fixow_sw_detail");
        styleGlass(card, 30, enabled);
        View background = card.findViewById(P.detailBackground);
        if (background != null) {
            if (enabled) clearGlass(background);
            else restoreBg(background);
        }
        for (int id : P.detailButtons) styleGlass(card.findViewById(id), 24, enabled);
    }

    private void hookIcon(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> item = XposedHelpers.findClass(P.a142
                    ? "com.heytap.wearable.systemui.notification.sdk.aidl.HistoryRecord"
                    : "com.heytap.wearable.systemui.notification.sdk.bean.NotificationItem", lp.classLoader);
            XposedHelpers.findAndHookMethod(
                    "com.heytap.wearable.systemui.notification.sdk.internal.HistoryNotificationImpl",
                    lp.classLoader, "handleHistoryUpdate", item, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam p) {
                            if (on("fixow_icon")) fillIcon(p.args[0]);
                        }
                    });
            XposedBridge.log("FixOw: launcher icon fallback hooked");
        } catch (Throwable t) {
            XposedBridge.log("FixOw: icon hook failed");
            XposedBridge.log(t);
        }
    }

    private static void fillIcon(Object item) {
        try {
            Notification n = (Notification) XposedHelpers.callMethod(item, "getNotification");
            if (n == null || n.getLargeIcon() != null) return;
            String pkg = (String) XposedHelpers.callMethod(item, P.a142 ? "getPkgName" : "getPackageName");
            Bitmap b = appIcon(pkg);
            if (b != null) XposedHelpers.setObjectField(n, "mLargeIcon", Icon.createWithBitmap(b));
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    private static Bitmap appIcon(String pkg) {
        Bitmap c = ICONS.get(pkg);
        if (c != null) return c;
        Context app = app();
        if (app == null || pkg == null) return null;
        try {
            Drawable d = app.getPackageManager().getApplicationIcon(pkg);
            Bitmap b = toBitmap(d);
            if (b != null) ICONS.put(pkg, b);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap toBitmap(Drawable d) {
        if (d instanceof BitmapDrawable) return ((BitmapDrawable) d).getBitmap();
        int w = Math.max(1, d.getIntrinsicWidth());
        int h = Math.max(1, d.getIntrinsicHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return b;
    }

    private static Bitmap snapshot(View v) {
        try {
            int w = v.getWidth(), h = v.getHeight();
            if (w <= 0 || h <= 0) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(b));
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap wallpaperBlur() {
        try {
            Context app = app();
            if (app == null) return null;
            Drawable d = WallpaperManager.getInstance(app).getDrawable();
            return d == null ? null : blur(toBitmap(d), 24);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int blurRadius() {
        return Math.max(0, Math.min(24, cfg("fixow_blur", 16)));
    }

    private static int glassStyle() {
        return cfg("fixow_style", 0);
    }

    private static synchronized Bitmap photoBase() {
        Context app = app();
        if (app == null) return null;
        try {
            ContentResolver resolver = app.getContentResolver();
            synchronized (CFG) {
                CFG.computeIfAbsent("fixow_bg", photo -> new Setting(resolver, photo));
            }
            String s = Settings.Secure.getString(resolver, "fixow_bg");
            if (s == null || s.isEmpty()) {
                sPhotoKey = null;
                sPhotoCache = null;
                return null;
            }
            if (sPhotoCache != null && s.equals(sPhotoKey)) return sPhotoCache;
            byte[] d = Base64.decode(s, Base64.DEFAULT);
            Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length);
            sPhotoCache = b;
            sPhotoKey = s;
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isMostlyDark(Bitmap b) {
        try {
            int w = b.getWidth(), h = b.getHeight();
            int sx = Math.max(1, w / 8), sy = Math.max(1, h / 8);
            long sum = 0;
            int n = 0;
            for (int y = 0; y < h; y += sy) {
                for (int x = 0; x < w; x += sx) {
                    int c = b.getPixel(x, y);
                    sum += (((c >> 16) & 0xff) + ((c >> 8) & 0xff) + (c & 0xff)) / 3;
                    n++;
                }
            }
            return n > 0 && (sum / n) < 24;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Bitmap fallbackBase(int radius) {
        Bitmap b = photoBase();
        if (b != null) return blur(b, radius);
        return frostBase();
    }

    private static Bitmap frostBase() {
        try {
            int w = 96, h = 126;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(0xFF12151B);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new android.graphics.RadialGradient(w * 0.15f, h * 0.12f, w * 1.0f,
                    new int[]{0xAA2E7CF6, 0x00000000}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(new android.graphics.RadialGradient(w * 0.95f, h * 0.55f, w * 0.9f,
                    new int[]{0x887A5CFF, 0x00000000}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(new android.graphics.RadialGradient(w * 0.5f, h * 1.0f, w * 0.8f,
                    new int[]{0x6617C3B2, 0x00000000}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            return blur(b, 16);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap blur(Bitmap src, int radius) {
        if (src == null || radius == 0) return src;
        try {
            int w = Math.max(1, src.getWidth() / 2);
            int h = Math.max(1, src.getHeight() / 2);
            Bitmap s = Bitmap.createScaledBitmap(src, w, h, true);
            int[] px = new int[w * h];
            s.getPixels(px, 0, w, 0, 0, w, h);
            int r = Math.max(1, radius / 2);
            boxBlur(px, w, h, r);
            boxBlur(px, w, h, r);
            boxBlur(px, w, h, r);
            s.setPixels(px, 0, w, 0, 0, w, h);
            return s;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void boxBlur(int[] p, int w, int h, int r) {
        int[] tmp = new int[p.length];
        for (int y = 0; y < h; y++) {
            int idx = y * w, n = 0;
            long a = 0, rr = 0, gg = 0, bb = 0;
            for (int x = -r; x <= r; x++) {
                if (x >= 0 && x < w) {
                    int c = p[idx + x];
                    a += c >>> 24; rr += (c >> 16) & 0xff; gg += (c >> 8) & 0xff; bb += c & 0xff; n++;
                }
            }
            for (int x = 0; x < w; x++) {
                tmp[idx + x] = ((int) (a / n) << 24) | ((int) (rr / n) << 16) | ((int) (gg / n) << 8) | (int) (bb / n);
                int xo = x - r, xi = x + r + 1;
                if (xo >= 0) { int c = p[idx + xo]; a -= c >>> 24; rr -= (c >> 16) & 0xff; gg -= (c >> 8) & 0xff; bb -= c & 0xff; n--; }
                if (xi < w) { int c = p[idx + xi]; a += c >>> 24; rr += (c >> 16) & 0xff; gg += (c >> 8) & 0xff; bb += c & 0xff; n++; }
            }
        }
        for (int x = 0; x < w; x++) {
            int n = 0;
            long a = 0, rr = 0, gg = 0, bb = 0;
            for (int y = -r; y <= r; y++) {
                if (y >= 0 && y < h) {
                    int c = tmp[y * w + x];
                    a += c >>> 24; rr += (c >> 16) & 0xff; gg += (c >> 8) & 0xff; bb += c & 0xff; n++;
                }
            }
            for (int y = 0; y < h; y++) {
                p[y * w + x] = ((int) (a / n) << 24) | ((int) (rr / n) << 16) | ((int) (gg / n) << 8) | (int) (bb / n);
                int yo = y - r, yi = y + r + 1;
                if (yo >= 0) { int c = tmp[yo * w + x]; a -= c >>> 24; rr -= (c >> 16) & 0xff; gg -= (c >> 8) & 0xff; bb -= c & 0xff; n--; }
                if (yi < h) { int c = tmp[yi * w + x]; a += c >>> 24; rr += (c >> 16) & 0xff; gg += (c >> 8) & 0xff; bb += c & 0xff; n++; }
            }
        }
    }


    private static Object tileState() {
        try {
            Context app = app();
            android.content.res.Resources r = app.getPackageManager()
                    .getResourcesForApplication("cn.classfruit.fixow");
            android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
            s.addState(new int[]{android.R.attr.state_checked}, r.getDrawable(R.drawable.x2_tile_select, null));
            s.addState(new int[]{}, r.getDrawable(R.drawable.x2_tile_normal, null));
            return s;
        } catch (Throwable t) {
            XposedBridge.log(t);
            return null;
        }
    }

    private static final WeakHashMap<View, BackgroundChange> ORIG_BG = new WeakHashMap<>();
    private static final WeakHashMap<View, int[]> ORIG_CD = new WeakHashMap<>();

    private static final class BackgroundChange {
        final Drawable original;
        final Drawable applied;

        BackgroundChange(Drawable original, Drawable applied) {
            this.original = original;
            this.applied = applied;
        }
    }

    private static final class ClearGlass extends ColorDrawable {
        ClearGlass() { super(0); }
    }

    private static void setGlassBg(View v, Drawable d) {
        Drawable current = v.getBackground();
        if (current == d) return;
        BackgroundChange last = ORIG_BG.get(v);
        Drawable original = last != null && last.applied == current ? last.original : current;
        ORIG_BG.put(v, new BackgroundChange(original, d));
        v.setBackground(d);
    }

    private static void clearGlass(View view) {
        if (!(view.getBackground() instanceof ClearGlass)) setGlassBg(view, new ClearGlass());
    }

    private static void styleGlass(View view, float radius, boolean enabled) {
        if (view == null) return;
        if (enabled) ensureGlass(view, radius);
        else restoreBg(view);
    }

    // onDraw 里调用：已经是同风格玻璃就不要再 setBackground，否则会不断触发重绘
    private static void ensureGlass(View v, float radius) {
        int st = glassStyle();
        Drawable bg = v.getBackground();
        if (bg instanceof GlassDrawable) {
            GlassDrawable glass = (GlassDrawable) bg;
            if (glass.style == st && glass.radius == radius && glass.translucent) return;
        }
        setGlassBg(v, new GlassDrawable(null, radius, st, true));
    }

    private static void restoreBg(View v) {
        BackgroundChange last = ORIG_BG.remove(v);
        if (last != null && v.getBackground() == last.applied) v.setBackground(last.original);
    }

    private static void restoreSubtree(View root) {
        restoreBg(root);
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) restoreSubtree(g.getChildAt(i));
        }
    }

    private static void collectAll(View v, List<View> out) {
        out.add(v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectAll(g.getChildAt(i), out);
        }
    }

    private static int applyHealthButtons(View pager) {
        int n = 0;
        for (int id : P.healthButtons) {
            List<View> l = new ArrayList<>();
            collectById(pager, id, l);
            for (View b : l) {
                ensureGlass(b, 24);
                n++;
            }
        }
        List<View> all = new ArrayList<>();
        collectAll(pager, all);
        for (View v : all) {
            if (v instanceof android.widget.TextView) {
                CharSequence t = ((android.widget.TextView) v).getText();
                if (t == null) continue;
                String s = t.toString().trim();
                for (String want : HEALTH_BTN_TEXTS) {
                    if (s.equals(want)) {
                        ensureGlass(v, 24);
                        n++;
                        break;
                    }
                }
            }
        }
        return n;
    }

    private static void collectById(View v, int id, List<View> out) {
        if (v.getId() == id) out.add(v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectById(g.getChildAt(i), id, out);
        }
    }

    static class GlassDrawable extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rf = new RectF();
        private final float radius;
        private final int style;
        private final boolean translucent;
        private BitmapShader shader;
        private int baseW, baseH;
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();

        GlassDrawable(Bitmap base, float radius, int style) {
            this(base, radius, style, false);
        }

        GlassDrawable(Bitmap base, float radius, int style, boolean translucent) {
            this.radius = radius;
            this.style = style;
            this.translucent = translucent;
            fill.setFilterBitmap(true);
            fill.setDither(true);
            if (base != null) {
                baseW = base.getWidth();
                baseH = base.getHeight();
                shader = new BitmapShader(base, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                fill.setShader(shader);
            } else {
                fill.setColor(translucent
                        ? (style == 1 ? 0x8010141B : style == 2 ? 0x0FFFFFFF : 0x36FFFFFF)
                        : (style == 1 ? 0xCC0E1116 : 0xCC161A21));
            }
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(translucent ? 1.5f : 2f);
            stroke.setColor(translucent ? (style == 2 ? 0x18FFFFFF : 0x40FFFFFF)
                    : (style == 2 ? 0x33FFFFFF : 0x66FFFFFF));
        }

        @Override
        protected void onBoundsChange(Rect b) {
            rf.set(b);
            path.reset();
            if (b.isEmpty()) return;
            path.addRoundRect(rf, radius, radius, Path.Direction.CW);
            if (shader != null && baseW > 0 && baseH > 0) {
                matrix.setScale(b.width() / (float) baseW, b.height() / (float) baseH);
                matrix.postTranslate(b.left, b.top);
                shader.setLocalMatrix(matrix);
            }
            tint.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    translucent
                            ? new int[]{0x10FFFFFF, 0x05FFFFFF, 0x00000000, 0x08000000}
                            : style == 1
                            ? new int[]{0x22000000, 0x0A000000, 0x00000000, 0x33000000}
                            : style == 2
                            ? new int[]{0x14FFFFFF, 0x08FFFFFF, 0x00000000, 0x11000000}
                            : new int[]{0x3DFFFFFF, 0x14FFFFFF, 0x0AFFFFFF, 0x22000000},
                    new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            if (rf.isEmpty()) return;
            c.save();
            c.clipPath(path);
            c.drawRect(rf, fill);
            c.drawRect(rf, tint);
            c.restore();
            c.drawRoundRect(rf, radius, radius, stroke);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }


}
