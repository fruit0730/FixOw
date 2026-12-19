package cn.classfruit.fixow;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Executes the built-in root_hot_point-derived engine on behalf of the Settings UI. */
public class HotspotCommandReceiver extends BroadcastReceiver {
    public static final String ACTION = "cn.classfruit.fixow.action.HOTSPOT_CMD";
    static final String STATE_KEY = "fixow_hotspot_state";
    static final String ERROR_KEY = "fixow_hotspot_error";
    static final String SSID_KEY = "fixow_hotspot_ssid";
    private static final String DIR = "/data/local/tmp/fixow_hotspot";
    private static final String SCRIPT = DIR + "/hotspot.sh";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(final Context context, final Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())
                || !WatchProfile.CURRENT.supportsNativeCompat()) return;
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try { handle(app, intent); }
                catch (Throwable t) { putState(app, "error", String.valueOf(t)); }
                finally { pending.finish(); }
            }
        }, "FixOwHotspotCmd").start();
    }

    private static void handle(Context ctx, Intent intent) {
        if (!WatchProfile.CURRENT.supportsNativeCompat()) return;
        String cmd = intent == null ? null : intent.getStringExtra("cmd");
        if (cmd == null) return;
        if ("status".equals(cmd)) {
            String raw = null;
            try { raw = su("sh " + SCRIPT + " status", null, 15000); } catch (Throwable ignored) {}
            String state = "off";
            String ssid = "";
            try {
                if (raw != null) {
                    String line = lastJson(raw);
                    if (line != null) {
                        JSONObject j = new JSONObject(line);
                        if (j.optInt("alive", 0) == 1 && "ENABLED".equals(j.optString("state"))) state = "on";
                        ssid = j.optString("ssid", "");
                    }
                }
            } catch (Throwable ignored) {}
            putState(ctx, state, "");
            putString(ctx, SSID_KEY, ssid);
            return;
        }
        if ("start".equals(cmd)) {
            putState(ctx, "starting", "");
            String ssid = intent.getStringExtra("ssid");
            String pass = intent.getStringExtra("pass");
            int sec = intent.getIntExtra("sec", 1);
            int chan = intent.getIntExtra("chan", 6);
            int hidden = intent.getIntExtra("hidden", 0);
            int maxsta = intent.getIntExtra("maxsta", 8);
            if (ssid == null || ssid.isEmpty()) ssid = "FixOw-Hotspot";
            if (pass == null) pass = "";
            if (!deploy(ctx)) { putState(ctx, "error", "deploy assets failed"); return; }
            String command = "sh " + SCRIPT + " start " + q(ssid) + " " + sec + " " + q(pass) + " " + chan + " " + hidden + " " + maxsta;
            String out = su(command, null, 60000);
            JSONObject j = parse(out);
            if (j != null && j.optBoolean("ok", false)) {
                // HOTSPOT_SETTLE: keep the native page in "starting" until the fresh AP is ready
                try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
                putState(ctx, "on", "");
                putString(ctx, SSID_KEY, ssid);
            } else {
                String err = j != null ? j.optString("error", "start failed") : (out == null ? "su timeout/denied" : out.trim());
                if (err.length() > 200) err = err.substring(0, 200);
                putState(ctx, "error", err);
            }
            return;
        }
        if ("stop".equals(cmd)) {
            putState(ctx, "stopping", "");
            boolean ok = false;
            try { ok = stopEngine(); } catch (Throwable ignored) {}
            putState(ctx, ok ? "off" : "error", ok ? "" : "stop failed");
        }
    }

    private static State parseState(String raw) {
        State s = new State();
        if (raw == null) { s.error = "su timeout/denied"; return s; }
        String line = lastJson(raw);
        if (line == null) { s.error = raw.trim(); return s; }
        try {
            JSONObject j = new JSONObject(line);
            s.ok = j.optBoolean("ok", false);
            s.error = j.optString("error", "");
            s.alive = j.optInt("alive", 0) == 1;
            s.state = j.optString("state", "DISABLED");
            s.ssid = j.optString("ssid", "");
        } catch (Throwable t) { s.error = String.valueOf(t.getMessage()); }
        return s;
    }
    private static JSONObject parse(String raw) {
        if (raw == null) return null;
        String line = lastJson(raw);
        if (line == null) return null;
        try { return new JSONObject(line); } catch (Throwable t) { return null; }
    }
    private static String lastJson(String raw) {
        String line = null;
        for (String l : raw.split("\n")) { l = l.trim(); if (l.startsWith("{") && l.endsWith("}")) line = l; }
        return line;
    }
    private static class State { boolean ok, alive; String error="", state="DISABLED", ssid=""; }

    private static boolean deploy(Context ctx) {
        try {
            String out = su("mkdir -p " + DIR + " && cat > " + SCRIPT + " && chmod 755 " + SCRIPT, readAsset(ctx, "hotspot.sh"), 15000);
            if (out == null) return false;
            out = su("cat > " + DIR + "/wiphy && chmod 755 " + DIR + "/wiphy", readAsset(ctx, "wiphy"), 25000);
            return out != null;
        } catch (Throwable t) { return false; }
    }
    private static boolean stopEngine() {
        String out = su("sh " + SCRIPT + " stop", null, 25000);
        return out != null && out.contains("\"ok\":true");
    }
    private static byte[] readAsset(Context ctx, String name) throws Exception {
        InputStream is = ctx.getAssets().open(name);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close(); return bos.toByteArray();
    }
    private static String su(String cmd, byte[] stdin, long timeoutMs) {
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", cmd);
            pb.redirectErrorStream(true);
            p = pb.start();
            OutputStream os = p.getOutputStream();
            if (stdin != null) os.write(stdin);
            os.close();
            final Process fp = p;
            Future<String> f = IO.submit(new Callable<String>() {
                @Override public String call() throws Exception {
                    InputStream is = fp.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096]; int n;
                    while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                    return bos.toString("UTF-8");
                }
            });
            String out = f.get(timeoutMs, TimeUnit.MILLISECONDS);
            fp.waitFor();
            return out;
        } catch (Throwable t) {
            if (p != null) try { p.destroyForcibly(); } catch (Throwable ignored) {}
            return null;
        }
    }
    private static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }
    private static void putState(Context ctx, String state, String error) {
        putString(ctx, STATE_KEY, state);
        putString(ctx, ERROR_KEY, error == null ? "" : error);
    }
    private static void putString(Context ctx, String key, String val) {
        try { Settings.Secure.putString(ctx.getContentResolver(), key, val); } catch (Throwable ignored) {}
    }
}
