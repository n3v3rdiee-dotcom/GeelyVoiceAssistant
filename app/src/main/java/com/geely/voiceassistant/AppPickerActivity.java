package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;
import java.util.List;

public final class AppPickerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String category = getIntent().getStringExtra("category");
        SettingsStore settings = new SettingsStore(this);
        LinearLayout page = Graphite.page(this, "Выбор приложения");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.button(this, "Автоматический выбор", v -> {
            settings.setDefaultApp(category, "");
            finish();
        }));
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager packages = getPackageManager();
        List<ResolveInfo> apps = packages.queryIntentActivities(launcher, 0);
        for (ResolveInfo info : apps) {
            String label = String.valueOf(info.loadLabel(packages));
            String packageName = info.activityInfo.packageName;
            page.addView(Graphite.button(this, label, v -> {
                settings.setDefaultApp(category, packageName);
                finish();
            }));
        }
    }
}
