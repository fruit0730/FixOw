package cn.classfruit.fixow;

import android.app.Notification;
import android.content.Context;

import java.util.AbstractSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** HeySystemUI 2.0.0_713bc8f_240429。仅在 OWW212 包名和版本均匹配后安装。 */
final class NotificationRules212 {
    private static final String COLLECTOR =
            "com.heytap.wearable.systemui.notification.service.NotificationCollectorService";
    private static final String MANAGER = "c.f.b.e.f.d.e";
    private static final String RECORD = "c.f.b.e.f.i.c";
    private static final String MODES = "c.f.b.e.a.g.t";
    private static final String WEAR = "c.f.b.e.a.e.b";

    static final int WRIST = 1, DISTURB = 2, SLEEP = 4, SWIMMING = 8, HISTORY = 16;
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();

    static void install(ClassLoader loader) {
        hook(loader, COLLECTOR, "onCreate", new XC_MethodHook() {
            @Override @SuppressWarnings("unchecked")
            protected void afterHookedMethod(MethodHookParam p) {
                Object set = XposedHelpers.getObjectField(p.thisObject, "c");
                if (set instanceof Set && !(set instanceof ForbiddenPackages)) {
                    XposedHelpers.setObjectField(p.thisObject, "c",
                            new ForbiddenPackages((Set<String>) set));
                }
            }
        });

        // 三个入口分别负责通知振动、微信来电卡片和普通通知入队。
        hook(loader, MANAGER, "a", int.class, boolean.class, RECORD, new Scope(WRIST | DISTURB));
        hook(loader, "c.f.b.e.f.g.i", "e", byte[].class, new Scope(SLEEP | DISTURB));
        hook(loader, MANAGER, "c", RECORD, new Scope(HISTORY | SWIMMING));

        hook(loader, WEAR, "b", new Ignore(WRIST, "fixow_ntf_offwrist"));
        hook(loader, MODES, "a", Context.class, new Ignore(DISTURB, "fixow_ntf_nomode"));
        hook(loader, MODES, "c", Context.class, new Ignore(SLEEP, "fixow_ntf_nomode"));
        hook(loader, "c.f.b.e.f.m.i", "e", new Ignore(SWIMMING, "fixow_ntf_nomode"));
        // A.142 没有 OWW221 的 notification_flag。p 读仅历史标记，x 读已读状态。
        hook(loader, "c.f.b.e.f.m.l", "p", Notification.class, new Ignore(HISTORY, "fixow_ntf_nomute"));
    }

    private static void hook(ClassLoader loader, String owner, String method, Object... args) {
        try {
            XposedHelpers.findAndHookMethod(owner, loader, method, args);
        } catch (Throwable t) {
            XposedBridge.log("FixOw: OWW212 notification hook failed " + owner + "." + method);
            XposedBridge.log(t);
        }
    }

    // 仅代理收集服务自己的 notification_forbidden_list。系统刷新时仍更新同一集合，
    // 不清空设置，也不对进程内所有 Set.contains 做 Hook。
    static final class ForbiddenPackages extends AbstractSet<String> {
        private final Set<String> original;

        ForbiddenPackages(Set<String> original) {
            this.original = original;
        }

        @Override public boolean contains(Object pkg) {
            return original.contains(pkg) && !Hook.off("fixow_ntf_canpost");
        }

        @Override public Iterator<String> iterator() { return original.iterator(); }
        @Override public int size() { return original.size(); }
        @Override public boolean add(String pkg) { return original.add(pkg); }
        @Override public boolean addAll(Collection<? extends String> pkgs) { return original.addAll(pkgs); }
        @Override public boolean remove(Object pkg) { return original.remove(pkg); }
        @Override public void clear() { original.clear(); }
    }

    private static final class Frame {
        final Frame parent;
        int pending;

        Frame(int mask) {
            parent = CURRENT.get();
            pending = mask;
        }
    }

    // 厂商的摘腕、勿扰判断还被锁屏等组件共用。只在对应通知回调内各使用一次，
    // 不跨线程。Xposed 在原方法抛异常时也会回调 after，嵌套通知恢复到上一层。
    static final class Scope extends XC_MethodHook {
        private final int mask;

        Scope(int mask) { this.mask = mask; }

        @Override protected void beforeHookedMethod(MethodHookParam p) {
            CURRENT.set(new Frame(mask));
        }

        @Override protected void afterHookedMethod(MethodHookParam p) {
            Frame f = CURRENT.get();
            if (f == null || f.parent == null) CURRENT.remove();
            else CURRENT.set(f.parent);
        }
    }

    static final class Ignore extends XC_MethodHook {
        private final int check;
        private final String key;

        Ignore(int check, String key) {
            this.check = check;
            this.key = key;
        }

        @Override protected void afterHookedMethod(MethodHookParam p) {
            Frame f = CURRENT.get();
            if (f == null || (f.pending & check) == 0) return;
            f.pending &= ~check;
            if (Boolean.TRUE.equals(p.getResult()) && Hook.off(key)) p.setResult(false);
        }
    }
}
