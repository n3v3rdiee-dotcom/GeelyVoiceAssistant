package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;

public final class ShareAddressActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String text = extract(getIntent());
        LinearLayout page = Graphite.page(this, "Сохранить адрес");
        page.addView(Graphite.text(this, text.isEmpty() ? "Адрес не найден" : text, 16, Graphite.TEXT, false));
        if (text.isEmpty()) {
            page.addView(Graphite.button(this, "Закрыть", v -> finish()));
            return;
        }
        UserLibrary library = new UserLibrary(this);
        page.addView(Graphite.button(this, "Это дом", v -> {
            library.saveAddress(true, text);
            finish();
        }));
        page.addView(Graphite.button(this, "Это работа", v -> {
            library.saveAddress(false, text);
            finish();
        }));
        page.addView(Graphite.button(this, "Отмена", v -> finish()));
    }

    private static String extract(Intent intent) {
        if (intent == null) {
            return "";
        }
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
            return shared == null ? "" : shared;
        }
        Uri data = intent.getData();
        if (data == null || !data.isHierarchical()) {
            return "";
        }
        String query = data.getQueryParameter("text");
        if (query != null && !query.isEmpty()) {
            return query;
        }
        String ll = data.getQueryParameter("ll");
        return ll == null ? data.toString() : ll;
    }
}
