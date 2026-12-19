package cn.classfruit.fixow;

import android.content.Context;
import android.provider.Settings;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** OWW221 A.291, installed only after checking the HeySystemUI version. */
final class ChargeTap {
    static final String KEY = "fixow_charge_tap";
    private static final int KEY_EXIT = 1;

    private ChargeTap() {}

    static boolean enabled(Context context) {
        return Settings.Secure.getInt(context.getContentResolver(), KEY, 1) == 1;
    }

    static void install(ClassLoader loader) {
        try {
            Class<?> base = Class.forName("u1.a", false, loader);
            Class<?> manager = Class.forName("u1.j", false, loader);
            XposedHelpers.findAndHookMethod(base, "onClick", View.class, new Click(base, manager));
            XposedBridge.log("FixOw: charging tap installed");
        } catch (Throwable t) {
            XposedBridge.log(t);
        }
    }

    static final class Click extends XC_MethodHook {
        private final Field root, owner, showing;
        private final Method dismiss;

        Click(Class<?> base, Class<?> manager) throws ReflectiveOperationException {
            root = base.getDeclaredField("d");
            owner = base.getDeclaredField("c");
            showing = base.getDeclaredField("h");
            dismiss = manager.getDeclaredMethod("p", int.class);
            if (root.getType() != View.class || owner.getType() != manager
                    || showing.getType() != boolean.class || dismiss.getReturnType() != void.class) {
                throw new NoSuchMethodException("Unexpected charging view mapping");
            }
            root.setAccessible(true);
            owner.setAccessible(true);
            showing.setAccessible(true);
            dismiss.setAccessible(true);
        }

        @Override protected void beforeHookedMethod(MethodHookParam param) {
            try {
                View tapped = (View) param.args[0];
                Object charge = param.thisObject;
                if (tapped == null || tapped != root.get(charge) || !showing.getBoolean(charge)
                        || !tapped.isAttachedToWindow() || !enabled(tapped.getContext())) return;
                // Same exit as BaseChargeView.onKey. Leave the five-tap flag untouched.
                dismiss.invoke(owner.get(charge), KEY_EXIT);
                param.setResult(null);
            } catch (Throwable t) {
                // Leave the stock click handler in place if the mapping fails.
                XposedBridge.log(t);
            }
        }
    }
}
