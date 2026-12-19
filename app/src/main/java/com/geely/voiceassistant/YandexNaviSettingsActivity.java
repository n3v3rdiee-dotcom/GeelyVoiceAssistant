package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;

public final class YandexNaviSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UserLibrary library = new UserLibrary(this);
        LinearLayout page = Graphite.page(this, "Яндекс Навигация");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        EditText home = field(library.homeAddress(), "Домашний адрес");
        EditText work = field(library.workAddress(), "Рабочий адрес");
        page.addView(home);
        page.addView(work);
        page.addView(Graphite.button(this, "Сохранить адреса", v -> {
            library.saveAddress(true, home.getText().toString());
            library.saveAddress(false, work.getText().toString());
            finish();
        }));
    }

    private EditText field(String value, String hint) {
        EditText edit = new EditText(this);
        edit.setText(value);
        edit.setHint(hint);
        edit.setTextColor(Graphite.TEXT);
        edit.setHintTextColor(Graphite.MUTED);
        return edit;
    }
}
