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
    private int currentPage;
    private static final int[] PAGES = {R.id.page_home, R.id.page_notifications,
            R.id.page_appearance, R.id.page_power, R.id.page_system, R.id.page_tests,
            R.id.page_compatibility};
    private static final int[] TITLES = {R.string.app_name, R.string.hdr_notif,
            R.string.hdr_glass, R.string.hdr_sysui, R.string.hdr_vendor,
            R.string.nav_tests, R.string.nav_compatibility};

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
        Switch chargeTap = findViewById(R.id.sw_charge_tap);
        if (WatchProfile.CURRENT.supportsChargeTap()) {
            chargeTap.setChecked(ChargeTap.enabled(this));
            chargeTap.setOnCheckedChangeListener((b, v) -> write(ChargeTap.KEY, v));
        } else {
            chargeTap.setVisibility(android.view.View.GONE);
        }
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

        findViewById(R.id.tv_vendor_unavailable).setVisibility(
                WatchProfile.CURRENT.supportsNativeCompat() ? android.view.View.GONE : android.view.View.VISIBLE);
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
        updateBlurLabel(sb.getProgress());
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                updateBlurLabel(p);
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

        ((TextView) findViewById(R.id.tv_status)).setText(CompatibilityStatus.report(this));
        ((TextView) findViewById(R.id.tv_device)).setText(getString(R.string.home_device,
                android.os.Build.MODEL, android.os.Build.VERSION.RELEASE));
        int[] navigation = {R.id.nav_notifications, R.id.nav_appearance, R.id.nav_power,
                R.id.nav_system, R.id.nav_tests, R.id.nav_compatibility};
        for (int i = 0; i < navigation.length; i++) {
            final int page = i + 1;
            findViewById(navigation[i]).setOnClickListener(v -> showPage(page));
        }
        findViewById(R.id.nav_about).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));
        findViewById(R.id.btn_back).setOnClickListener(v -> onBackPressed());
        showPage(savedInstanceState == null ? 0 : savedInstanceState.getInt("fixow.page", 0));
        if (savedInstanceState != null) {
            final int scroll = savedInstanceState.getInt("fixow.scroll", 0);
            findViewById(R.id.watch_scroll).post(() ->
                    ((android.widget.ScrollView) findViewById(R.id.watch_scroll)).scrollTo(0, scroll));
        }
    }

    private void showPage(int page) {
        currentPage = page >= 0 && page < PAGES.length ? page : 0;
        for (int i = 0; i < PAGES.length; i++) {
            findViewById(PAGES[i]).setVisibility(i == currentPage
                    ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        ((TextView) findViewById(R.id.tv_page_title)).setText(TITLES[currentPage]);
        setTitle(TITLES[currentPage]);
        findViewById(R.id.btn_back).setVisibility(currentPage == 0
                ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
        ((android.widget.ScrollView) findViewById(R.id.watch_scroll)).scrollTo(0, 0);
    }

    @Override public void onBackPressed() {
        if (currentPage != 0) showPage(0);
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("fixow.page", currentPage);
        out.putInt("fixow.scroll", ((android.widget.ScrollView) findViewById(R.id.watch_scroll)).getScrollY());
        super.onSaveInstanceState(out);
    }

    private void updateBlurLabel(int value) {
        ((TextView) findViewById(R.id.tv_blur_value)).setText(getString(R.string.blur_value, value));
    }

    private static final String[] PM_MODES = {"跟随系统", "仅解锁显示", "仅锁屏显示", "始终隐藏"};

    private void bindCycle(int id, final String key, final String label) {
        final Button b = findViewById(id);
        b.setText(label + "\n" + PM_MODES[readMode(key)]);
        b.setOnClickListener(v -> {
            int m = (readMode(key) + 1) % PM_MODES.length;
            writeInt(key, m);
            b.setText(label + "\n" + PM_MODES[readMode(key)]);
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
        if (btnStyle != null) btnStyle.setText("玻璃风格\n" + names[st >= 0 && st < names.length ? st : 0]);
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
