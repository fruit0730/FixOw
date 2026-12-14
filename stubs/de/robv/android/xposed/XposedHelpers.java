package de.robv.android.xposed;

public class XposedHelpers {
    // Test-only capture for simulated callbacks. Nothing under stubs/ goes into classes.dex.
    public static final java.util.Map<String, XC_MethodHook> hooks = new java.util.HashMap<>();

    public static XC_MethodHook.Unhook findAndHookMethod(String className, ClassLoader classLoader,
            String methodName, Object... parameterTypesAndCallback) {
        hooks.put(className + "." + methodName,
                (XC_MethodHook) parameterTypesAndCallback[parameterTypesAndCallback.length - 1]);
        return null;
    }

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName,
            Object... parameterTypesAndCallback) {
        return null;
    }

    public static Class<?> findClass(String className, ClassLoader classLoader) {
        return null;
    }

    public static void setObjectField(Object obj, String fieldName, Object value) {
    }

    public static Object callMethod(Object obj, String methodName, Object... args) {
        return null;
    }

    public static Object callStaticMethod(Class<?> owner, String methodName, Object... args) {
        return null;
    }

    public static boolean getBooleanField(Object obj, String fieldName) {
        return false;
    }

    public static Object getObjectField(Object obj, String fieldName) {
        return null;
    }

    public static int getIntField(Object obj, String fieldName) {
        return 0;
    }

    public static void setIntField(Object obj, String fieldName, int value) {
    }
}
