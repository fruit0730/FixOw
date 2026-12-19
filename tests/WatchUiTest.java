package cn.classfruit.fixow;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowBuild;
import org.robolectric.shadows.ShadowPackageManager;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=30, qualifiers="w189dp-h248dp-xhdpi")
public class WatchUiTest {
    @Before public void setup() {
        String model = System.getProperty("fixow.test.model", "OWW221");
        ShadowBuild.setModel(model);
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class,
                "DISPLAY", model + "_11_" + ("OWW221".equals(model) ? "A.291" : "A.142"));
    }

    @Test public void navigationOpensEverySectionAndBackReturnsHome() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        int[] navigation = {R.id.nav_notifications, R.id.nav_appearance, R.id.nav_power,
                R.id.nav_system, R.id.nav_tests, R.id.nav_compatibility};
        int[] pages = {R.id.page_notifications, R.id.page_appearance, R.id.page_power,
                R.id.page_system, R.id.page_tests, R.id.page_compatibility};
        assertEquals(View.VISIBLE, a.findViewById(R.id.page_home).getVisibility());
        assertEquals(View.INVISIBLE, a.findViewById(R.id.btn_back).getVisibility());
        for (int i = 0; i < navigation.length; i++) {
            a.findViewById(navigation[i]).performClick();
            assertEquals(View.VISIBLE, a.findViewById(pages[i]).getVisibility());
            assertEquals(View.GONE, a.findViewById(R.id.page_home).getVisibility());
            a.findViewById(R.id.btn_back).performClick();
            assertEquals(View.VISIBLE, a.findViewById(R.id.page_home).getVisibility());
            assertFalse(a.isFinishing());
        }
    }

    @Test public void selectedPageSurvivesRecreationAndRejectsInvalidSavedPage() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        controller.get().findViewById(R.id.nav_appearance).performClick();
        Bundle state = new Bundle();
        controller.saveInstanceState(state).pause().stop().destroy();
        MainActivity restored = Robolectric.buildActivity(MainActivity.class)
                .create(state).start().resume().visible().get();
        assertEquals(View.VISIBLE, restored.findViewById(R.id.page_appearance).getVisibility());
        restored.onBackPressed();
        assertEquals(View.VISIBLE, restored.findViewById(R.id.page_home).getVisibility());
        state.putInt("fixow.page", 999);
        MainActivity fallback = Robolectric.buildActivity(MainActivity.class)
                .create(state).start().resume().get();
        assertEquals(View.VISIBLE, fallback.findViewById(R.id.page_home).getVisibility());
    }

    @Test public void reorganizingPagesPreservesSettingsAndUpdatesBlurLabel() {
        android.content.ContentResolver resolver = RuntimeEnvironment.getApplication().getContentResolver();
        Settings.Secure.putInt(resolver, "fixow_icon", 0);
        Settings.Secure.putInt(resolver, "fixow_blur", 9);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertFalse(((Switch) a.findViewById(R.id.sw_icon)).isChecked());
        a.findViewById(R.id.nav_appearance).performClick();
        assertTrue(((TextView) a.findViewById(R.id.tv_blur_value)).getText().toString().contains("9"));
        ((SeekBar) a.findViewById(R.id.sb_blur)).setProgress(17);
        assertTrue(((TextView) a.findViewById(R.id.tv_blur_value)).getText().toString().contains("17"));
        a.onBackPressed();
        a.findViewById(R.id.nav_notifications).performClick();
        Switch icon = a.findViewById(R.id.sw_icon);
        icon.setChecked(true);
        assertEquals(1, Settings.Secure.getInt(resolver, "fixow_icon", -1));
    }

    @Test public void chargeTapDefaultsOnOnlyForKnownA291AndCanBeDisabled() {
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        main.findViewById(R.id.nav_power).performClick();
        Switch toggle = main.findViewById(R.id.sw_charge_tap);
        assertFalse(new WatchProfile(false, false).supportsChargeTap());
        assertFalse(new WatchProfile(true, true).supportsChargeTap());
        if (!"OWW221".equals(System.getProperty("fixow.test.model", "OWW221"))) {
            assertEquals(View.GONE, toggle.getVisibility());
            return;
        }
        assertTrue(toggle.isShown());
        assertTrue(toggle.isChecked());
        toggle.performClick();
        assertFalse(ChargeTap.enabled(main));
        toggle.performClick();
        assertTrue(ChargeTap.enabled(main));
    }

    static class FakeManager {
        int trigger = -1;
        private void p(int reason) { trigger = reason; }
    }

    static class FakeCharge {
        FakeManager c = new FakeManager();
        View d;
        boolean h = true;
    }

    @Test public void chargeTapUsesNativeKeyExitOnlyForVisibleRootAndRespectsLiveSetting()
            throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        FakeCharge charge = new FakeCharge();
        charge.d = new View(a);
        ChargeTap.Click click = new ChargeTap.Click(FakeCharge.class, FakeManager.class);
        de.robv.android.xposed.XC_MethodHook.MethodHookParam param =
                new de.robv.android.xposed.XC_MethodHook.MethodHookParam();
        param.thisObject = charge;
        param.args = new Object[]{charge.d};
        param.setResult("stock");
        click.beforeHookedMethod(param);
        assertEquals(-1, charge.c.trigger);
        a.setContentView(charge.d);
        param.args[0] = a.getWindow().getDecorView();
        click.beforeHookedMethod(param);
        assertEquals(-1, charge.c.trigger);
        param.args[0] = charge.d;
        charge.h = false;
        click.beforeHookedMethod(param);
        assertEquals(-1, charge.c.trigger);
        charge.h = true;
        Settings.Secure.putInt(a.getContentResolver(), ChargeTap.KEY, 0);
        click.beforeHookedMethod(param);
        assertEquals(-1, charge.c.trigger);
        assertEquals("stock", param.getResult());
        Settings.Secure.putInt(a.getContentResolver(), ChargeTap.KEY, 1);
        click.beforeHookedMethod(param);
        assertEquals(1, charge.c.trigger);
        assertNull(param.getResult());
    }

    @Test public void powerMenuCyclesAllFourExistingModes() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.findViewById(R.id.nav_power).performClick();
        Button shutdown = a.findViewById(R.id.btn_pm_shutdown);
        for (int i = 1; i <= 4; i++) {
            shutdown.performClick();
            assertEquals(i % 4, Settings.Secure.getInt(a.getContentResolver(), "fixow_pm_shutdown", -1));
        }
        assertTrue(shutdown.getText().toString().contains("\n"));
    }

    @Test public void aboutHasVersionVerifiedCreditsAndWorkingProjectActions() {
        MainActivity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        main.findViewById(R.id.nav_about).performClick();
        Intent about = Shadow.<ShadowActivity>extract(main).getNextStartedActivity();
        assertEquals(AboutActivity.class.getName(), about.getComponent().getClassName());
        AboutActivity a = Robolectric.buildActivity(AboutActivity.class).setup().get();
        assertTrue(((TextView) a.findViewById(R.id.tv_version)).getText().toString().contains("3.0"));
        assertTrue(((TextView) a.findViewById(R.id.tv_maintainer)).getText().toString().contains("fruit0730"));
        assertTrue(((TextView) a.findViewById(R.id.tv_contributor)).getText().toString().contains("Furruka"));
        a.findViewById(R.id.btn_copy_project).performClick();
        ClipboardManager clipboard = a.getSystemService(ClipboardManager.class);
        assertEquals(a.getString(R.string.project_url),
                clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        a.findViewById(R.id.btn_open_project).performClick();
        Intent browser = Shadow.<ShadowActivity>extract(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, browser.getAction());
        assertEquals(a.getString(R.string.project_url), browser.getDataString());
        a.findViewById(R.id.btn_back).performClick();
        assertTrue(a.isFinishing());
    }

    @Test public void aboutActivityIsPrivateAndUsesWatchTheme() throws Exception {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        android.content.pm.ActivityInfo info = activity.getPackageManager().getActivityInfo(
                new android.content.ComponentName(activity, AboutActivity.class), 0);
        assertFalse(info.exported);
        assertEquals(R.style.Theme_FixOw_Watch, info.theme);
    }

    @Test public void compatibilityReportShowsMissingMatchingAndChangedPackages() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        WatchProfile profile = WatchProfile.CURRENT;
        assertTrue(CompatibilityStatus.report(a, profile).contains("未找到系统应用"));
        ShadowPackageManager packages = Shadow.extract(a.getPackageManager());
        for (String name : new String[]{WatchProfile.SYSUI, WatchProfile.LAUNCHER, WatchProfile.HEALTH}) {
            PackageInfo info = new PackageInfo();
            info.packageName = name;
            info.versionName = profile.versionFor(name);
            info.applicationInfo = new ApplicationInfo();
            info.applicationInfo.packageName = name;
            packages.installPackage(info);
        }
        String matching = CompatibilityStatus.report(a, profile);
        assertEquals(3, matching.split("版本匹配，允许加载", -1).length - 1);
        PackageInfo changed = new PackageInfo();
        changed.packageName = WatchProfile.SYSUI;
        changed.versionName = "changed-by-ota";
        changed.applicationInfo = new ApplicationInfo();
        changed.applicationInfo.packageName = changed.packageName;
        packages.installPackage(changed);
        String mismatch = CompatibilityStatus.report(a, profile);
        assertTrue(mismatch.contains("changed-by-ota\n版本不符，跳过此应用的 Hook"));
        assertEquals(2, mismatch.split("版本匹配，允许加载", -1).length - 1);
        assertTrue(CompatibilityStatus.report(a, new WatchProfile(false, false))
                .contains("当前固件未确认，系统兼容关闭"));
    }

    @Test public void allPagesFitActualWatchBoundsWithLargeFontAndUsableTouchTargets() {
        RuntimeEnvironment.setFontScale(1.3f);
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(1.3f, a.getResources().getConfiguration().fontScale, 0.01f);
        assertEquals(Math.round(14 * a.getResources().getDisplayMetrics().density * 1.3f),
                ((TextView) a.findViewById(R.id.sw_icon)).getTextSize(), 0.1f);
        layoutAndCheck(a);
        int[] navigation = {R.id.nav_notifications, R.id.nav_appearance, R.id.nav_power,
                R.id.nav_system, R.id.nav_tests, R.id.nav_compatibility};
        for (int id : navigation) {
            a.onBackPressed();
            a.findViewById(id).performClick();
            layoutAndCheck(a);
        }
        AboutActivity about = Robolectric.buildActivity(AboutActivity.class).setup().get();
        layoutAndCheck(about);
    }

    private static void layoutAndCheck(Activity activity) {
        View root = activity.findViewById(R.id.watch_root);
        root.measure(View.MeasureSpec.makeMeasureSpec(378, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(496, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 378, 496);
        assertEquals(378, root.getMeasuredWidth());
        checkVisible(root, activity.getResources().getDisplayMetrics().density);
    }

    private static void checkVisible(View view, float density) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof Button || view instanceof Switch || view instanceof ImageButton) {
            assertTrue("touch width " + view.getId(), view.getWidth() >= 44 * density);
            assertTrue("touch height " + view.getId(), view.getHeight() >= 44 * density);
        }
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Layout layout = text.getLayout();
            assertNotNull("text must be laid out " + text.getId(), layout);
            int available = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
            for (int i = 0; i < layout.getLineCount(); i++) {
                assertEquals("text ellipsis " + text.getText(), 0, layout.getEllipsisCount(i));
                assertTrue("text overflow " + text.getText(),
                        layout.getLineWidth(i) <= available + 1);
            }
            assertTrue("text vertical clipping " + text.getText(),
                    layout.getHeight() <= text.getHeight() - text.getCompoundPaddingTop()
                            - text.getCompoundPaddingBottom());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) checkVisible(group.getChildAt(i), density);
        }
    }
}
