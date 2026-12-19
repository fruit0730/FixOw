package cn.classfruit.fixow;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    private static final int REQ_PICK = 1;
    private static final String K_BG = "fixow_bg";
    private static final String K_BLUR = "fixow_blur";
    private static final String K_STYLE = "fixow_style";
    private Button btnStyle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Switch swBypass = findViewById(R.id.sw_bypass);
        Switch swIcon = findViewById(R.id.sw_icon);
        Switch swTiles = findViewById(R.id.sw_tiles);
        Switch swBg = findViewById(R.id.sw_bg);
        Switch swNotif = findViewById(R.id.sw_notif);
        Switch swDetail = findViewById(R.id.sw_detail);
        Switch swVol = findViewById(R.id.sw_vol);
        Switch swGlassHc = findViewById(R.id.sw_glass_hc);
        Switch swLock = findViewById(R.id.sw_lock);
        Switch swLockBg = findViewById(R.id.sw_lock_bg);
        swBypass.setChecked(read("fixow_bypass"));
        swIcon.setChecked(read("fixow_icon"));
        swTiles.setChecked(read("fixow_sw_tiles"));
        swBg.setChecked(read("fixow_sw_bg"));
        swNotif.setChecked(read("fixow_sw_notif"));
        swDetail.setChecked(read("fixow_sw_detail"));
        swVol.setChecked(read("fixow_sw_vol"));
        swGlassHc.setChecked(read("fixow_glass_hc"));
        swLock.setChecked(read("fixow_sw_lock"));
        swLockBg.setChecked(Settings.Secure.getInt(getContentResolver(), "fixow_sw_lock_bg", 0) == 1);
        swBypass.setOnCheckedChangeListener((b, v) -> write("fixow_bypass", v));
        swIcon.setOnCheckedChangeListener((b, v) -> write("fixow_icon", v));
        swTiles.setOnCheckedChangeListener((b, v) -> write("fixow_sw_tiles", v));
        swBg.setOnCheckedChangeListener((b, v) -> write("fixow_sw_bg", v));
        swNotif.setOnCheckedChangeListener((b, v) -> write("fixow_sw_notif", v));
        swDetail.setOnCheckedChangeListener((b, v) -> write("fixow_sw_detail", v));
        swVol.setOnCheckedChangeListener((b, v) -> write("fixow_sw_vol", v));
        swGlassHc.setOnCheckedChangeListener((b, v) -> write("fixow_glass_hc", v));
        swLock.setOnCheckedChangeListener((b, v) -> write("fixow_sw_lock", v));
        swLockBg.setOnCheckedChangeListener((b, v) -> write("fixow_sw_lock_bg", v));

        bind0(R.id.sw_ntf_canpost, "fixow_ntf_canpost");
        bind0(R.id.sw_ntf_nomode, "fixow_ntf_nomode");
        bind0(R.id.sw_ntf_nomute, "fixow_ntf_nomute");
        bind0(R.id.sw_ntf_offwrist, "fixow_ntf_offwrist");
        if (WatchProfile.CURRENT.a142) {
            ((Switch) findViewById(R.id.sw_ntf_nomode)).setText(R.string.sw_ntf_nomode_212);
            ((Switch) findViewById(R.id.sw_ntf_nomute)).setText(R.string.sw_ntf_nomute_212);
            ((Switch) findViewById(R.id.sw_ntf_offwrist)).setText(R.string.sw_ntf_offwrist_212);
        }
        bind0(R.id.sw_ntf_keepopen, "fixow_ntf_keepopen");
        bind0(R.id.sw_ntf_stale, "fixow_ntf_stale");
        bind0(R.id.sw_ntf_nosellclear, "fixow_ntf_nosellclear");
        bind0(R.id.sw_pm_nopoweroff, "fixow_pm_nopoweroff");
        bindCycle(R.id.btn_pm_shutdown, "fixow_pm_shutdown", getString(R.string.btn_pm_shutdown));
        bindCycle(R.id.btn_pm_restart, "fixow_pm_restart", getString(R.string.btn_pm_restart));
        bindCycle(R.id.btn_pm_smart, "fixow_pm_smart", getString(R.string.btn_pm_smart));
        bindCycle(R.id.btn_pm_sos, "fixow_pm_sos", getString(R.string.btn_pm_sos));
        bind0(R.id.sw_aod_color, "fixow_aod_color");
        bind0(R.id.sw_norlowbatt, "fixow_norlowbatt");
        Switch swPms = findViewById(R.id.sw_pms);
        swPms.setChecked(Settings.Secure.getInt(getContentResolver(), AppListPermission212.KEY, 1) == 1);
        swPms.setOnCheckedChangeListener((b, v) -> write(AppListPermission212.KEY, v));
        Switch swTheme = findViewById(R.id.sw_theme);
        swTheme.setChecked(NativeSettingsTheme212.enabled(this));
        swTheme.setOnCheckedChangeListener((b, v) -> write(NativeSettingsTheme212.KEY, v));
        Switch swSettings = findViewById(R.id.sw_settings);
        swSettings.setChecked(FuckSettings212.enabled(this));
        swSettings.setOnCheckedChangeListener((b, v) -> write(FuckSettings212.KEY, v));
        Switch swTemp = findViewById(R.id.sw_temp);
        swTemp.setChecked(FuckTemp212.enabled(this));
        swTemp.setOnCheckedChangeListener((b, v) -> write(FuckTemp212.KEY, v));
        Switch swWlan = findViewById(R.id.sw_wlan);
        swWlan.setChecked(FuckWlan212.enabled(this));
        swWlan.setOnCheckedChangeListener((b, v) -> write(FuckWlan212.KEY, v));
        if (!WatchProfile.CURRENT.supportsNativeCompat()) {
            swPms.setVisibility(android.view.View.GONE);
            swTheme.setVisibility(android.view.View.GONE);
            swSettings.setVisibility(android.view.View.GONE);
            swTemp.setVisibility(android.view.View.GONE);
            swWlan.setVisibility(android.view.View.GONE);
            findViewById(R.id.tv_hdr_vendor).setVisibility(android.view.View.GONE);
        }

        seedBg();

        Button btnBg = findViewById(R.id.btn_bg);
        btnBg.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(Intent.createChooser(i, null), REQ_PICK);
            } catch (Throwable t) {
                Toast.makeText(this, "没有可用的图片选择器", Toast.LENGTH_SHORT).show();
            }
        });

        SeekBar sb = findViewById(R.id.sb_blur);
        sb.setProgress(Settings.Secure.getInt(getContentResolver(), K_BLUR, 16));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                try {
                    Settings.Secure.putInt(getContentResolver(), K_BLUR, s.getProgress());
                } catch (SecurityException e) {
                    toastPerm();
                }
            }
        });

        btnStyle = findViewById(R.id.btn_style);
        updateStyleLabel();
        btnStyle.setOnClickListener(v -> {
            int st = (Settings.Secure.getInt(getContentResolver(), K_STYLE, 0) + 1) % 3;
            try {
                Settings.Secure.putInt(getContentResolver(), K_STYLE, st);
            } catch (SecurityException e) {
                toastPerm();
            }
            updateStyleLabel();
        });

        Button test = findViewById(R.id.btn_test);
        test.setOnClickListener(v -> fireTest(this, false));
        if (WatchProfile.CURRENT.a142) {
            // 延时只保留应用上下文，锁屏或退出页面后不持有 Activity。
            Context app = getApplicationContext();
            Handler handler = new Handler(Looper.getMainLooper());
            Runnable delayedTest = () -> fireTest(app, false);
            test.setOnLongClickListener(v -> {
                handler.removeCallbacks(delayedTest);
                handler.postDelayed(delayedTest, 10_000);
                Toast.makeText(app, "10 秒后发通知，现在可以摘表", Toast.LENGTH_SHORT).show();
                return true;
            });
            Button history = findViewById(R.id.btn_test_history);
            history.setVisibility(android.view.View.VISIBLE);
            history.setOnClickListener(v -> fireTest(this, true));
        }

        TextView status = findViewById(R.id.tv_status);
        String profile = WatchProfile.CURRENT.supportsNativeCompat()
                ? WatchProfile.CURRENT.label() + "\n"
                + versionStatus("HeySystemUI", WatchProfile.SYSUI)
                + versionStatus("Launcher", WatchProfile.LAUNCHER)
                + versionStatus("健康中心", WatchProfile.HEALTH)
                + "无线调试弹窗与 FuckTheme/FuckSettings 需勾选「设置」；FuckPMS 需勾选「系统框架」并整机重启；FuckSettings 的入口点击还需「系统框架」；FuckTemp 需「系统框架」+ HeySystemUI；FuckWLAN 需「系统框架」+「设置」。\n"
                + (WatchProfile.CURRENT.a142 ? "模式开关影响勿扰时的振动、游泳时的弹窗和睡眠时的微信来电卡片。\n" : "OWW221 保留原通知模式、静音和摘腕规则映射。\n")
                + "两次通知测试请间隔 4 秒。\n"
                : WatchProfile.CURRENT.label() + "\n"
                + versionStatus("HeySystemUI", WatchProfile.SYSUI)
                + versionStatus("Launcher", WatchProfile.LAUNCHER)
                + versionStatus("健康中心", WatchProfile.HEALTH);
        status.setText(profile + "请在 LSPosed 勾选三个作用域。HeySystemUI 对应通知规则、详情、音量和锁屏，Launcher 对应面板和磁贴，健康中心对应健康页面。\n"
                + "SystemUI 行为默认关闭。玻璃 UI 除锁屏背景模糊外默认开启。\n"
                + "首次勾选作用域或覆盖安装后重启手表。调整玻璃设置后重新打开对应界面即可查看。\n"
                + "测试通知不带 largeIcon，用于验证图标兜底。");
    }

    private String versionStatus(String label, String pkg) {
        try {
            String version = getPackageManager().getPackageInfo(pkg, 0).versionName;
            return label + " " + version + (WatchProfile.CURRENT.matchesVersion(pkg, version)
                    ? " · 版本匹配\n" : " · 版本不同，Hook 已跳过\n");
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return label + " · 找不到系统应用\n";
        }
    }

    private static final String[] PM_MODES = {"跟随系统", "仅解锁显示", "仅锁屏显示", "始终隐藏"};

    private void bindCycle(int id, final String key, final String label) {
        final Button b = findViewById(id);
        b.setText(label + PM_MODES[readMode(key)]);
        b.setOnClickListener(v -> {
            int m = (readMode(key) + 1) % PM_MODES.length;
            writeInt(key, m);
            b.setText(label + PM_MODES[readMode(key)]);
        });
    }

    private int readMode(String key) {
        try {
            int value = Settings.Secure.getInt(getContentResolver(), key, 0);
            return value >= 0 && value < PM_MODES.length ? value : 0;
        } catch (SecurityException e) {
            return 0;
        }
    }

    private void writeInt(String key, int v) {
        try {
            Settings.Secure.putInt(getContentResolver(), key, v);
        } catch (SecurityException e) {
            toastPerm();
        }
    }

    private void bind0(int id, String key) {
        Switch sw = findViewById(id);
        sw.setChecked(Settings.Secure.getInt(getContentResolver(), key, 0) == 1);
        sw.setOnCheckedChangeListener((b, v) -> write(key, v));
    }

    private void updateStyleLabel() {
        int st = Settings.Secure.getInt(getContentResolver(), K_STYLE, 0);
        String[] names = {"浅色玻璃", "深色玻璃", "极简"};
        if (btnStyle != null) btnStyle.setText("风格：" + names[st >= 0 && st < names.length ? st : 0]);
    }

    private void seedBg() {
        try {
            if (Settings.Secure.getString(getContentResolver(), K_BG) != null) return;
            Bitmap b = BitmapFactory.decodeResource(getResources(), R.drawable.bg_default);
            if (b == null) return;
            saveBg(centerCrop(b, 189, 248));
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            // 手表内存小：先量尺寸，按需降采样再解码
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                BitmapFactory.decodeStream(in, null, o);
            }
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= 189 && o.outHeight / (o.inSampleSize * 2) >= 248) {
                o.inSampleSize *= 2;
            }
            o.inJustDecodeBounds = false;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                b = BitmapFactory.decodeStream(in, null, o);
            }
            if (b == null) {
                Toast.makeText(this, "图片解码失败", Toast.LENGTH_SHORT).show();
                return;
            }
            saveBg(centerCrop(b, 189, 248));
            Toast.makeText(this, "背景已更新", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "设置失败: " + t, Toast.LENGTH_LONG).show();
        }
    }

    private void saveBg(Bitmap b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (!b.compress(Bitmap.CompressFormat.JPEG, 85, o)) {
            throw new IllegalStateException("无法压缩背景照片");
        }
        String s = Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        if (!Settings.Secure.putString(getContentResolver(), K_BG, s)) {
            throw new IllegalStateException("无法保存背景照片");
        }
    }

    private static Bitmap centerCrop(Bitmap s, int tw, int th) {
        int w = s.getWidth(), h = s.getHeight();
        // 直接把中央区域绘到目标尺寸，避免全景照片产生很宽的中间位图。
        float scale = Math.min((float) w / tw, (float) h / th);
        int cw = Math.max(1, Math.round(tw * scale)), ch = Math.max(1, Math.round(th * scale));
        int left = (w - cw) / 2, top = (h - ch) / 2;
        Rect src = new Rect(left, top, left + cw, top + ch);
        Bitmap result = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
        new Canvas(result).drawBitmap(s, src, new Rect(0, 0, tw, th), new Paint(Paint.FILTER_BITMAP_FLAG));
        return result;
    }

    private void toastPerm() {
        Toast.makeText(this, "未授予 WRITE_SECURE_SETTINGS，设置无效", Toast.LENGTH_LONG).show();
    }

    private boolean read(String key) {
        return Settings.Secure.getInt(getContentResolver(), key, 1) == 1;
    }

    private void write(String key, boolean on) {
        try {
            Settings.Secure.putInt(getContentResolver(), key, on ? 1 : 0);
        } catch (SecurityException e) {
            toastPerm();
        }
    }

    private static void fireTest(Context context, boolean historyOnly) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "fixow_test", "FixOwTest", NotificationManager.IMPORTANCE_DEFAULT));
        Notification.Builder builder = new Notification.Builder(context, "fixow_test")
                .setSmallIcon(R.drawable.ic_fixow)
                .setContentTitle(historyOnly ? "FixOw 仅历史测试" : "FixOw 测试通知")
                .setContentText("非白名单包 cn.classfruit.fixow");
        if (historyOnly) {
            Bundle extras = new Bundle();
            extras.putBoolean("key_extra_just_in_history", true);
            builder.addExtras(extras);
        }
        nm.notify(historyOnly ? 3 : 2, builder.build());
        Toast.makeText(context, "已投递，下拉通知中心查看", Toast.LENGTH_SHORT).show();
    }
}
