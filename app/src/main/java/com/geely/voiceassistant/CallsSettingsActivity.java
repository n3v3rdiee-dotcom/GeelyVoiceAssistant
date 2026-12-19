package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.List;

public final class CallsSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SettingsStore settings = new SettingsStore(this);
        UserLibrary library = new UserLibrary(this);
        LinearLayout page = Graphite.page(this, "Звонки");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.toggle(this, "Вторая телефонная книга", settings.phonebookProfile() == 1,
                (b, checked) -> settings.setPhonebookProfile(checked ? 1 : 0)));
        EditText spoken = field("Как произносят");
        EditText contact = field("Имя в контактах");
        page.addView(spoken);
        page.addView(contact);
        page.addView(Graphite.button(this, "Добавить синоним", v -> {
            List<UserLibrary.Synonym> synonyms = library.synonyms();
            UserLibrary.Synonym synonym = new UserLibrary.Synonym();
            synonym.spoken = spoken.getText().toString();
            synonym.contact = contact.getText().toString();
            synonyms.add(synonym);
            library.saveSynonyms(synonyms);
            recreate();
        }));
        for (UserLibrary.Synonym synonym : library.synonyms()) {
            page.addView(Graphite.text(this, synonym.spoken + " → " + synonym.contact, 16, Graphite.TEXT, false));
        }
    }

    private EditText field(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setTextColor(Graphite.TEXT);
        edit.setHintTextColor(Graphite.MUTED);
        return edit;
    }
}
