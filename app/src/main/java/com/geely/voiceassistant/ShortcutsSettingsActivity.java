package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;

public final class ShortcutsSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Graphite.page(this, "Ярлыки");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.button(this, "Добавить ярлык",
                v -> startActivity(new Intent(this, ShortcutPickerActivity.class))));
        for (UserLibrary.Shortcut shortcut : new UserLibrary(this).shortcuts()) {
            page.addView(Graphite.text(this, shortcut.phrase + " → " + shortcut.label, 16, Graphite.TEXT, false));
        }
    }
}
