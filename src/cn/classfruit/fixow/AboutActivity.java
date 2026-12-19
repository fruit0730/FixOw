package cn.classfruit.fixow;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

public final class AboutActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_about);
        setTitle(R.string.nav_about);
        ((TextView) findViewById(R.id.tv_page_title)).setText(R.string.nav_about);
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        TextView version = findViewById(R.id.tv_version);
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            version.setText(getString(R.string.about_version, info.versionName, info.versionCode));
        } catch (PackageManager.NameNotFoundException e) {
            version.setText(R.string.about_version_unknown);
        }
        findViewById(R.id.btn_open_project).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.project_url))));
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, R.string.project_browser_missing, Toast.LENGTH_LONG).show();
            }
        });
        findViewById(R.id.btn_copy_project).setOnClickListener(v -> {
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name),
                        getString(R.string.project_url)));
                Toast.makeText(this, R.string.project_copied, Toast.LENGTH_SHORT).show();
            }
        });
    }
}
