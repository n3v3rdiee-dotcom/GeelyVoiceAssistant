package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;

public final class ScriptsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        LinearLayout page = Graphite.page(this, "Скрипты");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        page.addView(Graphite.button(this, "Новый скрипт", v -> startActivity(new Intent(this, ScriptEditActivity.class))));
        for (UserLibrary.Script script : new UserLibrary(this).scripts()) {
            page.addView(Graphite.button(this, script.phrase, v -> {
                Intent intent = new Intent(this, ScriptEditActivity.class);
                intent.putExtra("id", script.id);
                startActivity(intent);
            }));
        }
    }
}
