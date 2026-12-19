package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import com.geely.voiceassistant.ui.Graphite;

public final class PlayerSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Graphite.page(this, "Плеер");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.text(this,
                NotificationAccess.enabled(this)
                        ? "Доступ к уведомлениям включён."
                        : "Доступ к уведомлениям выключен.",
                14, Graphite.MUTED, false));
        page.addView(Graphite.text(this,
                "Пауза, треки и удержание чужой музыки на паузе работают через доступ к уведомлениям.",
                14, Graphite.MUTED, false));
        page.addView(Graphite.button(this, "Открыть доступ к уведомлениям",
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
    }
}
