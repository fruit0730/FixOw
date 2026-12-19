package cn.classfruit.fixow;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.widget.Switch;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodHook.MethodHookParam;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowBuild;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowNotificationManager;
import org.robolectric.shadows.ShadowSystemClock;

import java.lang.reflect.*;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ThreadPoolExecutor;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30)
public class FixOwTest {
    private ContentResolver resolver;

    @Before public void setup() throws Exception {
        ShadowBuild.setModel(System.getProperty("fixow.test.model", "OWW221"));
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class, "DISPLAY", "OWW221".equals(android.os.Build.MODEL) ? "OWW221_11_A.291" : android.os.Build.MODEL + "_11_A.142");
        resolver = RuntimeEnvironment.getApplication().getContentResolver();
        ((Map<?, ?>) field(Hook.class, "CFG").get(null)).clear();
        field(Hook.class, "sBackdrop").set(null, null);
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object call(String name, Object... args) throws Exception {
        for (Method m : Hook.class.getDeclaredMethods()) {
            if (name.equals(m.getName())) {
                m.setAccessible(true);
                return m.invoke(null, args);
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static ShadowLooper mainLooperShadow() {
        return Shadow.extract(Looper.getMainLooper());
    }

    private void set(String key, int value) {
        Settings.Secure.putInt(resolver, key, value);
        resolver.notifyChange(Settings.Secure.getUriFor(key), null);
        mainLooperShadow().idle();
    }

    @Test public void watchProfileAndResourceIsolation() {
        WatchProfile p = WatchProfile.CURRENT;
        boolean is212 = "OWW211".equals(android.os.Build.MODEL) || "OWW212".equals(android.os.Build.MODEL);
        assertEquals(is212, p.a142);
        assertEquals(is212 ? 0x7f090260 : 0x7f0a02b7, p.watchFace);
        assertEquals(is212 ? 0x7f090178 : 0x7f0a01af, p.notificationPanel);
        assertEquals(is212 ? 0x7f09018f : 0x7f0901e3, p.shutdown);
        assertEquals(is212 ? "c" : "e", p.icon);
        assertEquals(is212 ? "h" : "i", p.progress);
        assertEquals(is212 ? "d" : "e", p.brightnessIcon);
        if (is212) {
            for (int id : p.healthButtons) {
                assertNotEquals(0x7f0a0067, id);
                assertNotEquals(0x7f0a0079, id);
                assertNotEquals(0x7f0a007d, id);
                assertNotEquals(0x7f0a0080, id);
            }
        }
    }

    @Test public void exactBuildChecks() {
        assertTrue(WatchProfile.isA142Family("OWW212", "", null));
        assertTrue(WatchProfile.isA142Family("Monaco for arm", "OWW212", ""));
        assertTrue(WatchProfile.isA142Family("", "", "OWW212_11_A.142"));
        assertFalse(WatchProfile.isA142Family("OWW221", "OWW221", "OWW221_11"));
        assertTrue(WatchProfile.isA142Family("OWW211", "", null));
        assertTrue(WatchProfile.isA142Family("", "oww211", null));
        assertTrue(WatchProfile.isA142Family("", "", "OWW211_11_A.142"));
        assertTrue(WatchProfile.matchesA142(WatchProfile.SYSUI, "2.0.0_713bc8f_240429"));
        assertTrue(WatchProfile.matchesA142(WatchProfile.LAUNCHER, "3.0.0_96fb15e_260203"));
        assertTrue(WatchProfile.matchesA142(WatchProfile.HEALTH, "3.0.2_e753748_240513"));
        assertFalse(WatchProfile.matchesA142(WatchProfile.SYSUI, "3.0.0_96fb15e_260203"));
        assertFalse(WatchProfile.matchesA142(WatchProfile.HEALTH, "3.0.2"));
        assertFalse(WatchProfile.matchesA142(WatchProfile.LAUNCHER, null));
    }

    @Test public void a291BuildAndVersionsAreIsolated() {
        assertTrue(WatchProfile.isA291Build("OWW221_11_A.291"));
        assertTrue(WatchProfile.isA291Build("OWW221_11_A.291_20260914"));
        assertFalse(WatchProfile.isA291Build("OWW221_11_Ax291"));
        assertFalse(WatchProfile.isA291Build("OWW221_11_A.292"));
        assertFalse(WatchProfile.isA291Build("OWW211_11_A.291"));
        assertFalse(WatchProfile.isA291Build(null));
        WatchProfile a291 = new WatchProfile(false, true);
        assertTrue(a291.supportsNativeCompat());
        assertTrue(a291.matchesVersion(WatchProfile.SYSUI, "3.0.0_5b0396d_260914"));
        assertTrue(a291.matchesVersion(WatchProfile.LAUNCHER, "2.0.2_7141fbb_260930"));
        assertTrue(a291.matchesVersion(WatchProfile.HEALTH, "4.0.3_35707a9_240617"));
        assertFalse(a291.matchesVersion(WatchProfile.SYSUI, WatchProfile.expectedVersion(WatchProfile.SYSUI)));
        assertFalse(a291.matchesVersion(WatchProfile.SYSUI, null));
        assertFalse(a291.matchesVersion("unknown", ""));
        assertFalse(new WatchProfile(false).supportsNativeCompat());
        assertTrue(new WatchProfile(true).supportsNativeCompat());
    }

    @Test public void notificationSwitchesAndTestButtons() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        int[] ids = {R.id.sw_ntf_canpost, R.id.sw_ntf_nomode, R.id.sw_ntf_nomute, R.id.sw_ntf_offwrist};
        String[] keys = {"fixow_ntf_canpost", "fixow_ntf_nomode", "fixow_ntf_nomute", "fixow_ntf_offwrist"};
        for (int i = 0; i < ids.length; i++) {
            Switch sw = a.findViewById(ids[i]);
            assertTrue(sw.isEnabled());
            assertFalse(sw.isChecked());
            sw.performClick();
            assertEquals(1, Settings.Secure.getInt(resolver, keys[i], -1));
            sw.performClick();
            assertEquals(0, Settings.Secure.getInt(resolver, keys[i], -1));
        }
        Switch mute = a.findViewById(R.id.sw_ntf_nomute);
        boolean is212 = WatchProfile.CURRENT.a142;
        assertEquals(a.getString(is212 ? R.string.sw_ntf_nomute_212 : R.string.sw_ntf_nomute), mute.getText());
        NotificationManager nm = a.getSystemService(NotificationManager.class);
        View history = a.findViewById(R.id.btn_test_history);
        assertEquals(is212 ? View.VISIBLE : View.GONE, history.getVisibility());
        a.findViewById(R.id.btn_test).performClick();
        Notification normal = Shadow.<ShadowNotificationManager>extract(nm).getNotification(2);
        assertFalse(normal.extras.containsKey("key_extra_just_in_history"));
        if (is212) {
            history.performClick();
            Notification one = Shadow.<ShadowNotificationManager>extract(nm).getNotification(3);
            assertTrue(one.extras.getBoolean("key_extra_just_in_history"));
            assertFalse(one.extras.containsKey("key_extra_read"));
        }
    }

    @Test public void delayedWristTestDoesNotFireEarlyOrTwice() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View test = a.findViewById(R.id.btn_test);
        assertEquals(WatchProfile.CURRENT.a142, test.isLongClickable());
        if (!WatchProfile.CURRENT.a142) return;
        NotificationManager nm = a.getSystemService(NotificationManager.class);
        assertTrue(test.performLongClick());
        mainLooperShadow().idleFor(Duration.ofSeconds(3));
        assertTrue(test.performLongClick());
        mainLooperShadow().idleFor(Duration.ofSeconds(9));
        assertNull(Shadow.<ShadowNotificationManager>extract(nm).getNotification(2));
        mainLooperShadow().idleFor(Duration.ofSeconds(1));
        assertFalse(Shadow.<ShadowNotificationManager>extract(nm).getNotification(2).extras.containsKey("key_extra_just_in_history"));
        assertNull(Shadow.<ShadowNotificationManager>extract(nm).getNotification(3));
    }

    private static void installRules() throws Exception {
        XposedHelpers.hooks.clear();
        XC_LoadPackage.LoadPackageParam lp = new XC_LoadPackage.LoadPackageParam();
        lp.packageName = WatchProfile.SYSUI;
        lp.classLoader = FixOwTest.class.getClassLoader();
        for (String name : new String[]{"hookWhitelist", "hookNotifRules"}) {
            Method m = Hook.class.getDeclaredMethod(name, lp.getClass());
            m.setAccessible(true);
            m.invoke(new Hook(), lp);
        }
    }

    @Test public void packageRuleDoesNotEraseOrFreezeForbiddenList() throws Exception {
        installRules();
        boolean is212 = WatchProfile.CURRENT.a142;
        assertEquals(is212, XposedHelpers.hooks.containsKey("c.f.b.e.a.e.b.b"));
        assertEquals(!is212, XposedHelpers.hooks.containsKey("y2.b.c"));
        XC_MethodHook allow = XposedHelpers.hooks.get(is212 ? "c.f.b.e.f.o.b.a" : "w4.y.b");
        Method before = XC_MethodHook.class.getDeclaredMethod(is212 ? "afterHookedMethod" : "beforeHookedMethod", MethodHookParam.class);
        before.setAccessible(true);
        set("fixow_bypass", 0);
        java.util.Set<String> original = new android.util.ArraySet<>();
        original.add("old");
        NotificationRules212.ForbiddenPackages list = new NotificationRules212.ForbiddenPackages(original);
        assertTrue(list.contains("old"));
        set("fixow_ntf_canpost", 1);
        MethodHookParam p = new MethodHookParam();
        p.args = new Object[]{statusNotification(1)};
        if (is212) p.setResult(false);
        before.invoke(allow, p);
        assertEquals(is212 ? Boolean.TRUE : null, p.getResult());
        assertFalse(list.contains("old"));
        assertTrue(original.contains("old"));
        list.clear();
        list.addAll(java.util.Arrays.asList("app1", "app2"));
        assertFalse(list.contains("app1"));
        set("fixow_ntf_canpost", 0);
        assertTrue(list.contains("app1"));
        assertTrue(list.contains("app2"));
        assertFalse(list.contains("old"));
        p = new MethodHookParam();
        p.args = new Object[]{statusNotification(1)};
        if (is212) p.setResult(false);
        before.invoke(allow, p);
        assertEquals(is212 ? Boolean.FALSE : null, p.getResult());
    }

    private static NotificationRules212.Scope enter(String method) {
        NotificationRules212.Scope scope = (NotificationRules212.Scope) XposedHelpers.hooks.get(method);
        scope.beforeHookedMethod(new MethodHookParam());
        return scope;
    }

    private static boolean blocked(String method) {
        MethodHookParam p = new MethodHookParam();
        p.setResult(true);
        ((NotificationRules212.Ignore) XposedHelpers.hooks.get(method)).afterHookedMethod(p);
        return Boolean.TRUE.equals(p.getResult());
    }

    private static final String ENQUEUE = "c.f.b.e.f.d.e.c", VIBRATE = "c.f.b.e.f.d.e.a";
    private static final String WRIST = "c.f.b.e.a.e.b.b", DND = "c.f.b.e.a.g.t.a";
    private static final String SWIM = "c.f.b.e.f.m.i.e", HISTORY = "c.f.b.e.f.m.l.p";
    private static final String WECHAT = "c.f.b.e.f.g.i.e", SLEEP = "c.f.b.e.a.g.t.c";

    @Test public void wristIsOneShotAndConfinedToNotificationThread() throws Exception {
        NotificationRules212.install(getClass().getClassLoader());
        set("fixow_ntf_offwrist", 1);
        assertTrue(blocked(WRIST));
        NotificationRules212.Scope outer = enter(ENQUEUE);
        try {
            assertTrue(blocked(WRIST));
            NotificationRules212.Scope inner = enter(VIBRATE);
            try {
                java.util.concurrent.FutureTask<Boolean> other =
                        new java.util.concurrent.FutureTask<>(() -> blocked(WRIST));
                new Thread(other).start();
                assertTrue(other.get(3, java.util.concurrent.TimeUnit.SECONDS));
                assertFalse(blocked(WRIST));
                assertTrue(blocked(WRIST));
                assertTrue(blocked(DND));
            } finally {
                inner.afterHookedMethod(null);
            }
            assertTrue(blocked(WRIST));
        } finally {
            outer.afterHookedMethod(null);
        }
        set("fixow_ntf_offwrist", 0);
        NotificationRules212.Scope disabled = enter(VIBRATE);
        try {
            assertTrue(blocked(WRIST));
        } finally {
            disabled.afterHookedMethod(null);
        }
    }

    @Test public void modesAndHistoryHaveSeparateScopesAndSettings() {
        NotificationRules212.install(getClass().getClassLoader());
        set("fixow_ntf_nomode", 1);
        assertTrue(blocked(DND));
        assertTrue(blocked(SLEEP));
        NotificationRules212.Scope outer = enter(ENQUEUE);
        try {
            NotificationRules212.Scope inner = enter(VIBRATE);
            try {
                assertTrue(blocked(WRIST));
                assertTrue(blocked(SLEEP));
                assertFalse(blocked(DND));
                assertTrue(blocked(SWIM));
            } finally {
                inner.afterHookedMethod(null);
            }
            assertFalse(blocked(SWIM));
            assertTrue(blocked(HISTORY));
        } finally {
            outer.afterHookedMethod(null);
        }
        NotificationRules212.Scope card = enter(WECHAT);
        try {
            assertFalse(blocked(SLEEP));
            assertFalse(blocked(DND));
            assertTrue(blocked(WRIST));
        } finally {
            card.afterHookedMethod(null);
        }
        set("fixow_ntf_nomode", 0);
        set("fixow_ntf_nomute", 1);
        NotificationRules212.Scope history = enter(ENQUEUE);
        try {
            assertTrue(blocked(SWIM));
            assertFalse(blocked(HISTORY));
        } finally {
            history.afterHookedMethod(null);
        }
        assertTrue(blocked(HISTORY));
    }

    @Test public void withdrawalKeepsPreviouslyDeliveredNotificationsRemovable() throws Throwable {
        NotificationRules212.Withdrawal withdrawal = new NotificationRules212.Withdrawal();
        StatusBarNotification first = statusNotification(2);
        StatusBarNotification second = statusNotification(3);
        MethodHookParam remove = new MethodHookParam();
        remove.args = new Object[]{first};
        withdrawal.enqueued(first.getKey());
        assertFalse(withdrawal.permits(first.getKey(), () -> true));
        withdrawal.beforeHookedMethod(remove);
        try {
            assertTrue(withdrawal.permits(first.getKey(), () -> false));
            assertFalse(withdrawal.permits(second.getKey(), () -> true));
            ShadowSystemClock.advanceBy(Duration.ofSeconds(31));
            assertFalse(withdrawal.permits(first.getKey(), () -> false));
            assertTrue(withdrawal.permits(first.getKey(), () -> true));
        } finally {
            withdrawal.afterHookedMethod(remove);
        }
        assertFalse(withdrawal.permits(first.getKey(), () -> true));
    }

    private static StatusBarNotification statusNotification(int id) {
        return new StatusBarNotification("example.app", "example.app", id, null,
                Process.myUid(), 0, 0, new Notification(), Process.myUserHandle(), 1000);
    }

    @Test public void perKeyCache() throws Exception {
        assertEquals(16, call("blurRadius"));
        Map<?, ?> cfg = (Map<?, ?>) field(Hook.class, "CFG").get(null);
        assertEquals(1, cfg.size());
        assertEquals(0, call("glassStyle"));
        assertEquals(2, cfg.size());
        set("fixow_style", 2);
        assertEquals(2, call("glassStyle"));
        set("fixow_blur", 50);
        assertEquals(24, call("blurRadius"));
    }

    @Test public void defaultsAndPowerRules() throws Exception {
        assertEquals(true, call("on", "fixow_sw_lock"));
        assertEquals(false, call("off", "fixow_sw_lock_bg"));
        for (int mode = 0; mode <= 3; mode++) {
            assertEquals(mode == 0 || mode == 1, call("show", mode, false));
            assertEquals(mode == 0 || mode == 2, call("show", mode, true));
        }
    }

    @Test public void powerMenuPreservesOemVisibility() throws Exception {
        FrameLayout row = new FrameLayout(RuntimeEnvironment.getApplication());
        View slide = new View(row.getContext());
        slide.setId(WatchProfile.CURRENT.shutdown);
        row.addView(slide);
        row.setVisibility(View.INVISIBLE);
        set("fixow_pm_shutdown", 3);
        call("applyPowerMenu", row);
        call("applyPowerMenu", row);
        assertEquals(View.GONE, row.getVisibility());
        set("fixow_pm_shutdown", 0);
        call("applyPowerMenu", row);
        assertEquals(View.INVISIBLE, row.getVisibility());
        row.setVisibility(View.GONE);
        set("fixow_pm_restart", 3);
        call("applyPowerMenu", row);
        assertEquals(View.GONE, row.getVisibility());
    }

    @Test public void glassReusesGradientAndBackground() throws Exception {
        View view = new View(RuntimeEnvironment.getApplication());
        call("ensureGlass", view, 22f);
        Drawable first = view.getBackground();
        first.setBounds(0, 0, 200, 60);
        Paint tint = (Paint) field(first.getClass(), "tint").get(first);
        Object gradient = tint.getShader();
        assertNotNull(gradient);
        Canvas c = new Canvas(Bitmap.createBitmap(200,60,Bitmap.Config.ARGB_8888));
        for (int i = 0; i < 60; i++) {
            first.draw(c);
            call("ensureGlass", view, 22f);
            assertSame(first, view.getBackground());
            assertSame(gradient, tint.getShader());
        }
        first.setBounds(0, 0, 100, 60);
        assertNotSame(gradient, tint.getShader());
        call("ensureGlass", view, 24f);
        assertNotSame(first, view.getBackground());
        Drawable second = view.getBackground();
        set("fixow_style", 2);
        call("ensureGlass", view, 24f);
        assertNotSame(second, view.getBackground());
        call("restoreBg", view);
        assertNull(view.getBackground());
    }

    @Test public void detailRestoresTheLatestSystemBackgroundWhenDisabled() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout card = new FrameLayout(activity);
        View scrim = new View(activity);
        scrim.setId(WatchProfile.CURRENT.detailBackground);
        card.addView(scrim);
        activity.setContentView(card);
        ColorDrawable oemScrim = new ColorDrawable(0xFF000000);
        scrim.setBackground(oemScrim);
        set("fixow_sw_detail", 1);
        call("styleDetail", card);
        Drawable lightGlass = card.getBackground();
        assertTrue(lightGlass instanceof Hook.GlassDrawable);
        assertNotSame(oemScrim, scrim.getBackground());
        ColorDrawable updatedScrim = new ColorDrawable(0xFF444444);
        scrim.setBackground(updatedScrim);
        set("fixow_style", 1);
        call("styleDetail", card);
        Drawable darkGlass = card.getBackground();
        assertNotSame(lightGlass, darkGlass);
        assertNotEquals(((Paint) field(Hook.GlassDrawable.class, "fill").get(lightGlass)).getColor(),
                ((Paint) field(Hook.GlassDrawable.class, "fill").get(darkGlass)).getColor());
        set("fixow_sw_detail", 0);
        call("styleDetail", card);
        assertNull(card.getBackground());
        assertSame(updatedScrim, scrim.getBackground());
    }

    @Test public void zeroBlurLeavesTheSelectedImageUnchanged() throws Exception {
        Bitmap original = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        assertSame(original, call("blur", original, 0));
    }

    @Test public void a142TileSwitchesStayIndependentWhenVendorIdsMatch() throws Exception {
        View square = new View(RuntimeEnvironment.getApplication());
        View wide = new View(RuntimeEnvironment.getApplication());
        square.setId(0x7f090224);
        wide.setId(square.getId());
        square.layout(0, 0, 100, 100);
        wide.layout(0, 0, 180, 100);
        set("fixow_sw_tiles", 1);
        set("fixow_sw_vol", 0);
        assertEquals(true, call("glassTileEnabled", square));
        assertEquals(false, call("glassTileEnabled", wide));
        set("fixow_sw_tiles", 0);
        set("fixow_sw_vol", 1);
        assertEquals(false, call("glassTileEnabled", square));
        assertEquals(true, call("glassTileEnabled", wide));
    }

    @Test public void keyboardRestoresOnlyOwnedChanges() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout keyboard = new FrameLayout(a);
        TextView digit = new TextView(a);
        digit.setText("1");
        keyboard.addView(digit);
        a.setContentView(keyboard);
        Drawable original = new ColorDrawable(0xff000000);
        digit.setBackground(original);
        View root = keyboard.getRootView();
        Drawable rootBg = root.getBackground();
        Constructor<?> ctor = Class.forName("cn.classfruit.fixow.Hook$PinStyle")
                .getDeclaredConstructor(ViewGroup.class);
        ctor.setAccessible(true);
        Runnable pin = (Runnable) ctor.newInstance(keyboard);
        pin.run();
        assertTrue(digit.getBackground() instanceof Hook.GlassDrawable);
        assertSame(rootBg, root.getBackground());
        set("fixow_sw_lock", 0);
        pin.run();
        assertSame(original, digit.getBackground());
        set("fixow_sw_lock_bg", 1);
        pin.run();
        assertTrue(root.getBackground() instanceof Hook.GlassDrawable);
        assertSame(original, digit.getBackground());
        set("fixow_sw_lock", 1);
        pin.run();
        assertTrue(digit.getBackground() instanceof Hook.GlassDrawable);
        Drawable replacement = new ColorDrawable(0xff00ff00);
        digit.setBackground(replacement);
        set("fixow_sw_lock_bg", 0);
        set("fixow_sw_lock", 0);
        pin.run();
        assertSame(replacement, digit.getBackground());
        assertSame(rootBg, root.getBackground());
    }

    private Object active() throws Exception {
        return field(Hook.class, "sBackdrop").get(null);
    }

    private void finish(Object request, Bitmap bitmap) throws Exception {
        Method method = request.getClass().getDeclaredMethod("finish", Bitmap.class);
        method.setAccessible(true);
        method.invoke(request, bitmap);
    }

    @Test public void staleCompletionAfterDisableAndReenable() throws Exception {
        Class<?> type = Class.forName("cn.classfruit.fixow.Hook$Backdrop");
        Constructor<?> ctor = type.getDeclaredConstructor(int.class, int.class);
        ctor.setAccessible(true);
        call("on", "fixow_sw_bg");
        Object stale = ctor.newInstance(16, 0);
        field(Hook.class, "sBackdrop").set(null, stale);
        set("fixow_sw_bg", 0);
        assertNull(active());
        set("fixow_sw_bg", 1);
        Object fresh = ctor.newInstance(16, 0);
        field(Hook.class, "sBackdrop").set(null, fresh);
        finish(stale, Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888));
        assertSame(fresh, active());
        assertNull(field(type, "result").get(stale));
        set("fixow_blur", 12);
        finish(fresh, Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888));
        assertNull(active());
    }

    @Test public void panelsCoalesceAndExpire() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout parent = new FrameLayout(a);
        View panel = new View(a), other = new View(a);
        parent.addView(panel);
        parent.addView(other);
        a.setContentView(parent);
        call("on", "fixow_sw_bg");
        call("requestBackdrop", panel);
        Object first = active();
        call("requestBackdrop", other);
        assertSame(first, active());
        waitForResult();
        assertTrue(panel.getBackground() instanceof Hook.GlassDrawable);
        assertTrue(other.getBackground() instanceof Hook.GlassDrawable);
        ShadowSystemClock.advanceBy(Duration.ofSeconds(29));
        call("requestBackdrop", panel);
        assertSame(first, active());
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        call("requestBackdrop", panel);
        assertNotSame(first, active());
        waitForResult();
        resolver.notifyChange(Settings.Secure.getUriFor("fixow_bg"), null);
        mainLooperShadow().idle();
        assertNull(active());
    }

    private void waitForResult() throws Exception {
        Object request = active();
        Field result = field(request.getClass(), "result");
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (result.get(request) == null) {
            if (System.nanoTime() > deadline) fail("worker timeout");
            Thread.sleep(5);
            mainLooperShadow().idle();
            assertSame(request, active());
        }
    }

    @Test public void onlyNewestQueuedBlurRuns() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        View panel = new View(a);
        a.setContentView(panel);
        Class<?> type = Class.forName("cn.classfruit.fixow.Hook$Backdrop");
        ThreadPoolExecutor worker = (ThreadPoolExecutor) field(type, "WORKER").get(null);
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        worker.execute(() -> {
            started.countDown();
            try {
                release.await(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS));
        try {
            for (int i = 1; i <= 24; i++) {
                set("fixow_blur", i);
                call("requestBackdrop", panel);
                assertEquals(1, worker.getQueue().size());
            }
        } finally {
            release.countDown();
        }
        waitForResult();
        assertEquals(24, field(type, "radius").getInt(active()));
        assertNotNull(field(type, "result").get(active()));
        assertTrue(panel.getBackground() instanceof Hook.GlassDrawable);
    }

    private String photo(int size) {
        Bitmap b = Bitmap.createBitmap(size, 64, Bitmap.Config.ARGB_8888);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        assertTrue(b.compress(Bitmap.CompressFormat.JPEG, 85, bytes));
        return android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP);
    }

    @Test public void photosReplaceAndClear() throws Exception {
        Settings.Secure.putString(resolver, "fixow_bg", photo(64));
        Bitmap a = (Bitmap) call("photoBase");
        assertNotNull(a);
        assertSame(a, call("photoBase"));
        Settings.Secure.putString(resolver, "fixow_bg", photo(96));
        Bitmap b = (Bitmap) call("photoBase");
        assertNotSame(a, b);
        assertEquals(96, b.getWidth());
        Settings.Secure.putString(resolver, "fixow_bg", "");
        assertNull(call("photoBase"));
        assertNull(field(Hook.class, "sPhotoKey").get(null));
        assertNull(field(Hook.class, "sPhotoCache").get(null));
    }

    @Test public void expiredPanelUsesPhotoIfWatchfaceIsUnavailable() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        View panel = new View(a);
        a.setContentView(panel);
        Settings.Secure.putString(resolver, "fixow_bg", photo(96));
        mainLooperShadow().idle();
        call("on", "fixow_sw_bg");
        Class<?> type = Class.forName("cn.classfruit.fixow.Hook$Backdrop");
        Constructor<?> ctor = type.getDeclaredConstructor(int.class, int.class);
        ctor.setAccessible(true);
        Object old = ctor.newInstance(16, 0);
        field(Hook.class, "sBackdrop").set(null, old);
        finish(old, Bitmap.createBitmap(189, 248, Bitmap.Config.ARGB_8888));
        ShadowSystemClock.advanceBy(Duration.ofSeconds(31));
        call("requestBackdrop", panel);
        waitForResult();
        assertNotSame(old, active());
        Bitmap base = (Bitmap) field(type, "result").get(active());
        assertEquals(48, base.getWidth());
        assertEquals(32, base.getHeight());
    }

    @Test public void cropSmallAndPanoramicPhotos() throws Exception {
        Method crop = MainActivity.class.getDeclaredMethod("centerCrop", Bitmap.class, int.class, int.class);
        crop.setAccessible(true);
        for (int[] size : new int[][]{{4096, 32}, {24, 4096}, {1, 1}, {378, 496}}) {
            Bitmap input = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
            Bitmap out = (Bitmap) crop.invoke(null, input, 189, 248);
            assertEquals(189, out.getWidth());
            assertEquals(248, out.getHeight());
        }
    }
}
