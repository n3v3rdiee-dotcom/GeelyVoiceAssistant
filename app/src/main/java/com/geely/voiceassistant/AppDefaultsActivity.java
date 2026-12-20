package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;

public final class AppDefaultsActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        SettingsStore settings = new SettingsStore(this);
        LinearLayout page = Graphite.page(this, "Приложения по умолчанию");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        add(page, settings, "browser", "Браузер");
        add(page, settings, "player", "Плеер");
        add(page, settings, "navigation", "Навигация");
        add(page, settings, "carplay", "CarPlay");
        add(page, settings, "androidauto", "Android Auto");
        add(page, settings, "calls", "Звонки");
    }

    private void add(LinearLayout page, SettingsStore settings, String category, String title) {
        String current = settings.defaultApp(category);
        page.addView(Graphite.button(this, title + ": " + (current.isEmpty() ? "система" : current), v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra("category", category);
            startActivity(intent);
        }));
    }
}
