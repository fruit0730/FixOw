package de.robv.android.xposed;

public class XC_MethodHook {
    public static class Unhook {
    }

    public static class MethodHookParam {
        public Object[] args;
        public Object thisObject;

        private Object result;

        public void setResult(Object result) {
            this.result = result;
        }

        public Object getResult() {
            return result;
        }
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }
}