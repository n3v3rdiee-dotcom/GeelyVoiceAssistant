package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;

public final class ShortcutsSettingsActivity extends Activity {
    @Override protected void onResume() {
        super.onResume();
        LinearLayout page = Graphite.page(this, "Ярлыки");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        if (!new com.geely.voiceassistant.store.SettingsStore(this).moduleEnabled("shortcuts")) {
            page.addView(Graphite.text(this, "Для запуска приложений включите модуль «Ярлыки» на главном экране.",
                    16, Graphite.MUTED, false));
        }
        page.addView(Graphite.button(this, "Добавить ярлык",
                v -> startActivity(new Intent(this, ShortcutPickerActivity.class))));
        page.addView(Graphite.button(this, "Добавить название приложения",
                v -> startActivity(new Intent(this, ShortcutPickerActivity.class).putExtra("alias", true))));
        page.addView(Graphite.text(this, "Скажите «открой» или «запусти» и название. У существующих команд приоритет.",
                16, Graphite.MUTED, false));
        UserLibrary library = new UserLibrary(this);
        java.util.List<UserLibrary.Shortcut> items = library.shortcuts();
        for (UserLibrary.Shortcut shortcut : items) {
            String title = (shortcut.alias ? "Открой / запусти " : "") + shortcut.phrase + " → " + shortcut.label;
            page.addView(Graphite.button(this, title + "   ·   Удалить", v ->
                    new android.app.AlertDialog.Builder(this).setMessage("Удалить «" + shortcut.phrase + "»?")
                            .setNegativeButton("Отмена", null).setPositiveButton("Удалить", (dialog, which) -> {
                                items.remove(shortcut);
                                library.saveShortcuts(items);
                                recreate();
                            }).show()));
        }
    }
}
