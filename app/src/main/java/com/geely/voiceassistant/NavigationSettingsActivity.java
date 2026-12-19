package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import com.geely.voiceassistant.ui.Graphite;

public final class NavigationSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Graphite.page(this, "Навигация");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.button(this, "Выбрать навигатор", v -> {
            Intent intent = new Intent(this, AppPickerActivity.class);
            intent.putExtra("category", "navigation");
            startActivity(intent);
        }));
    }
}
