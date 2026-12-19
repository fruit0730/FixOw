package cn.classfruit.fixow;

import static org.junit.Assert.*;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Switch;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodHook.MethodHookParam;
import de.robv.android.xposed.XposedHelpers;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class AppListPermissionTest {
    private ContentResolver resolver;

    @Before
    public void setup() throws Exception {
        ShadowBuild.setModel(System.getProperty("fixow.test.model", "OWW221"));
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.class, "DISPLAY", "OWW221".equals(android.os.Build.MODEL) ? "OWW221_11_A.291" : android.os.Build.MODEL + "_11_A.142");
        resolver = RuntimeEnvironment.getApplication().getContentResolver();
        XposedHelpers.hooks.clear();
        Field context = AppListPermission212.class.getDeclaredField("sContext");
        context.setAccessible(true);
        context.set(null, null);
        Field enabled = AppListPermission212.class.getDeclaredField("sEnabled");
        enabled.setAccessible(true);
        enabled.setBoolean(null, true);
        Field expires = AppListPermission212.class.getDeclaredField("sExpires");
        expires.setAccessible(true);
        expires.setLong(null, 0);
    }

    private static void invoke(XC_MethodHook hook, MethodHookParam param) throws Exception {
        Method before = XC_MethodHook.class.getDeclaredMethod(
                "beforeHookedMethod", MethodHookParam.class);
        before.setAccessible(true);
        before.invoke(hook, param);
    }

    @Test
    public void bypassIsScopedToTheVendorPermissionAndCanBeDisabled() throws Exception {
        AppListPermission212.install(null);
        String service = "com.android.server.pm.permission.PermissionManagerService";
        boolean a142 = WatchProfile.CURRENT.supportsNativeCompat();
        assertEquals(a142, XposedHelpers.hooks.containsKey(service + ".checkUidPermission"));
        assertEquals(a142, XposedHelpers.hooks.containsKey(service + ".checkPermission"));
        if (!a142) return;

        Field context = AppListPermission212.class.getDeclaredField("sContext");
        context.setAccessible(true);
        context.set(null, RuntimeEnvironment.getApplication());

        XC_MethodHook hook = XposedHelpers.hooks.get(service + ".checkUidPermission");
        MethodHookParam grant = new MethodHookParam();
        grant.args = new Object[]{AppListPermission212.PERMISSION, 10123};
        invoke(hook, grant);
        assertEquals(PackageManager.PERMISSION_GRANTED, ((Integer) grant.getResult()).intValue());

        MethodHookParam other = new MethodHookParam();
        other.args = new Object[]{"android.permission.READ_EXTERNAL_STORAGE", 10123};
        invoke(hook, other);
        assertNull(other.getResult());

        Settings.Secure.putInt(resolver, AppListPermission212.KEY, 0);
        Field expires = AppListPermission212.class.getDeclaredField("sExpires");
        expires.setAccessible(true);
        expires.setLong(null, 0);
        XC_MethodHook permissionHook = XposedHelpers.hooks.get(service + ".checkPermission");
        MethodHookParam denied = new MethodHookParam();
        denied.args = new Object[]{AppListPermission212.PERMISSION, "cn.classfruit.fixow", 10123};
        invoke(permissionHook, denied);
        assertNull(denied.getResult());
    }

    @Test
    public void nativeAllFilesPagesAreReopenedOnlyForTheirIntents() {
        assertTrue(AllFilesAccess212.allows(allFilesArgs(
                "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                "com.android.settings", "com.android.settings.Settings$AppManageExternalStorageActivity")));
        assertTrue(AllFilesAccess212.allows(allFilesArgs(
                "android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION",
                "com.android.settings", "com.android.settings.Settings$ManageExternalStorageActivity")));
        assertFalse(AllFilesAccess212.allows(allFilesArgs(
                "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                "com.android.settings", "com.android.settings.Settings$ManageExternalStorageActivity")));
        assertFalse(AllFilesAccess212.allows(allFilesArgs(
                "android.settings.APPLICATION_DETAILS_SETTINGS",
                "com.android.settings", "com.android.settings.Settings$AppManageExternalStorageActivity")));
        assertFalse(AllFilesAccess212.allows(allFilesArgs(
                "android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                "com.example", "com.android.settings.Settings$AppManageExternalStorageActivity")));
        assertFalse(AllFilesAccess212.allows(null));
    }

    private static Object[] allFilesArgs(String action, String pkg, String name) {
        Intent intent = new Intent(action);
        ActivityInfo info = new ActivityInfo();
        info.packageName = pkg;
        info.name = name;
        return new Object[]{intent, info};
    }

    @Test
    public void mediaProjectionRedirectMatcherIsExact() {
        assertTrue(MediaProjection212.isMissingComponent(new ComponentName(
                "com.android.systemui",
                "com.android.systemui.media.MediaProjectionPermissionActivity")));
        assertFalse(MediaProjection212.isMissingComponent(new ComponentName(
                "com.android.systemui",
                "com.android.systemui.media.OtherActivity")));
        assertFalse(MediaProjection212.isMissingComponent(new ComponentName(
                "com.heytap.wearable.systemui",
                "com.android.systemui.media.MediaProjectionPermissionActivity")));
        assertFalse(MediaProjection212.isMissingComponent(null));
    }

    @Test
    public void projectionRewriteAddsResolvableActionAndKeepsExtras() throws Exception {
        Field target = MediaProjection212.class.getDeclaredField("sTarget");
        target.setAccessible(true);
        ComponentName component = new ComponentName("cn.classfruit.fixow.preview",
                "cn.classfruit.fixow.MediaProjectionPermissionActivity");
        target.set(null, component);
        Intent intent = new Intent().setComponent(new ComponentName("com.android.systemui",
                "com.android.systemui.media.MediaProjectionPermissionActivity"));
        intent.putExtra("request-test", 7);
        Method rewrite = MediaProjection212.class.getDeclaredMethod("rewrite", Intent.class);
        rewrite.setAccessible(true);
        rewrite.invoke(null, intent);
        assertEquals(component, intent.getComponent());
        assertEquals("cn.classfruit.fixow.action.MEDIA_PROJECTION_PERMISSION", intent.getAction());
        assertEquals(7, intent.getIntExtra("request-test", -1));
    }

    @Test
    public void projectionTargetUsesInstalledMetadataAndRetriesAfterBoot() throws Exception {
        String pkg = "cn.classfruit.fixow.preview";
        android.content.pm.PackageInfo info = new android.content.pm.PackageInfo();
        info.packageName = pkg;
        info.applicationInfo = new android.content.pm.ApplicationInfo();
        info.applicationInfo.packageName = pkg;
        info.applicationInfo.uid = 19001;
        ActivityInfo activity = new ActivityInfo();
        activity.packageName = pkg;
        activity.name = "cn.classfruit.fixow.MediaProjectionPermissionActivity";
        activity.applicationInfo = info.applicationInfo;
        activity.enabled = true;
        activity.exported = true;
        info.activities = new ActivityInfo[]{activity};
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()
                .getPackageManager()).installPackage(info);
        assertTrue(MediaProjection212.resolveTarget(RuntimeEnvironment.getApplication()));
        Field target = MediaProjection212.class.getDeclaredField("sTarget");
        target.setAccessible(true);
        assertEquals(new ComponentName(pkg, activity.name), target.get(null));
        Method uid = MediaProjection212.class.getDeclaredMethod("isFixowUid", int.class);
        uid.setAccessible(true);
        assertTrue((Boolean) uid.invoke(null, 19001));
        assertFalse((Boolean) uid.invoke(null, 0));
    }

    @Test
    public void switchDefaultsOnAndOnlyShowsForA142() {
        Settings.Secure.putInt(resolver, AppListPermission212.KEY, 1);
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        Switch sw = activity.findViewById(R.id.sw_pms);
        boolean a142 = WatchProfile.CURRENT.supportsNativeCompat();
        assertEquals(a142 ? View.VISIBLE : View.GONE, sw.getVisibility());
        assertEquals(a142 ? View.VISIBLE : View.GONE,
                activity.findViewById(R.id.tv_hdr_vendor).getVisibility());
        if (!a142) return;
        assertTrue(sw.isChecked());
        sw.performClick();
        assertEquals(0, Settings.Secure.getInt(resolver, AppListPermission212.KEY, -1));
        sw.performClick();
        assertEquals(1, Settings.Secure.getInt(resolver, AppListPermission212.KEY, -1));
    }
}
