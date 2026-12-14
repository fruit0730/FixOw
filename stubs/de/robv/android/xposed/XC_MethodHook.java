package de.robv.android.xposed;

public class XC_MethodHook {
    public static class Unhook {
    }

    public static class MethodHookParam {
        public Object[] args;
        public Object thisObject;

        private Object result;
        private final java.util.Map<String, Object> extras = new java.util.HashMap<>();

        public void setResult(Object result) {
            this.result = result;
        }

        public Object getResult() {
            return result;
        }

        public boolean hasThrowable() { return false; }

        public Object getObjectExtra(String key) { return extras.get(key); }

        public void setObjectExtra(String key, Object value) { extras.put(key, value); }
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }
}
