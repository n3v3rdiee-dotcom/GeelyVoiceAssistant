package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.List;
import java.util.UUID;

public final class ScriptEditActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UserLibrary library = new UserLibrary(this);
        String id = getIntent().getStringExtra("id");
        UserLibrary.Script current = null;
        List<UserLibrary.Script> scripts = library.scripts();
        for (UserLibrary.Script script : scripts) {
            if (id != null && id.equals(script.id)) {
                current = script;
            }
        }
        LinearLayout page = Graphite.page(this, "Скрипт");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        EditText phrase = new EditText(this);
        phrase.setHint("Фраза");
        phrase.setTextColor(Graphite.TEXT);
        phrase.setHintTextColor(Graphite.MUTED);
        EditText steps = new EditText(this);
        steps.setHint("Шаги, каждый с новой строки. Можно писать команду, activity:пакет или broadcast:действие");
        steps.setTextColor(Graphite.TEXT);
        steps.setHintTextColor(Graphite.MUTED);
        steps.setMinLines(4);
        if (current != null) {
            phrase.setText(current.phrase);
            StringBuilder builder = new StringBuilder();
            for (String step : current.steps) {
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(step);
            }
            steps.setText(builder.toString());
        }
        page.addView(phrase);
        page.addView(steps);
        UserLibrary.Script editing = current;
        page.addView(Graphite.button(this, "Сохранить", v -> {
            List<UserLibrary.Script> next = library.scripts();
            if (editing != null) {
                next.removeIf(script -> editing.id.equals(script.id));
            }
            UserLibrary.Script script = new UserLibrary.Script();
            script.id = editing == null ? UUID.randomUUID().toString() : editing.id;
            script.phrase = phrase.getText().toString();
            for (String line : steps.getText().toString().split("\n")) {
                if (!line.trim().isEmpty()) {
                    script.steps.add(line.trim());
                }
            }
            if (com.geely.voiceassistant.voice.PhraseSplit.normalize(script.phrase).isEmpty()) {
                phrase.setError("Введите фразу запуска");
                return;
            }
            PhraseWarning.save(this, script.phrase, false, script.id, () -> {
                next.add(script);
                library.saveScripts(next);
                finish();
            });
        }));
    }
}
