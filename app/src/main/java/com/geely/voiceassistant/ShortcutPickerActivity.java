package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.List;

public final class ShortcutPickerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Graphite.page(this, "Выбор ярлыка");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        EditText phrase = new EditText(this);
        boolean alias = getIntent().getBooleanExtra("alias", false);
        phrase.setHint(alias ? "Название, например «радио плюс»" : "Фраза запуска");
        phrase.setTextColor(Graphite.TEXT);
        phrase.setHintTextColor(Graphite.MUTED);
        page.addView(phrase);
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager packages = getPackageManager();
        List<ResolveInfo> apps = packages.queryIntentActivities(launcher, 0);
        UserLibrary library = new UserLibrary(this);
        for (ResolveInfo info : apps) {
            String label = String.valueOf(info.loadLabel(packages));
            String packageName = info.activityInfo.packageName;
            page.addView(Graphite.button(this, label, v -> {
                List<UserLibrary.Shortcut> shortcuts = library.shortcuts();
                UserLibrary.Shortcut shortcut = new UserLibrary.Shortcut();
                shortcut.alias = alias;
                shortcut.phrase = com.geely.voiceassistant.voice.PhraseSplit.normalize(phrase.getText().toString());
                if (shortcut.phrase.isEmpty() || alias && !com.geely.voiceassistant.command.ShortcutsModule.validName(shortcut.phrase)) {
                    phrase.setError("Введите короткое название без связок и системных команд");
                    return;
                }
                for (UserLibrary.Shortcut other : shortcuts) {
                    if (other.alias == alias && shortcut.phrase.equals(
                            com.geely.voiceassistant.voice.PhraseSplit.normalize(other.phrase))) {
                        phrase.setError("Уже используется для " + other.label);
                        return;
                    }
                }
                shortcut.packageName = packageName;
                shortcut.label = label;
                PhraseWarning.save(this, shortcut.phrase, alias, null, () -> {
                    shortcuts.add(shortcut);
                    library.saveShortcuts(shortcuts);
                    finish();
                });
            }));
        }
    }
}
