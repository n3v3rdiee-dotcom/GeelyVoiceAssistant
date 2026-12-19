package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.List;

public final class BrowserSettingsActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UserLibrary library = new UserLibrary(this);
        LinearLayout page = Graphite.page(this, "Браузер");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        EditText phrase = field("Фраза закладки");
        EditText url = field("Адрес");
        page.addView(phrase);
        page.addView(url);
        page.addView(Graphite.button(this, "Добавить закладку", v -> {
            List<UserLibrary.Bookmark> bookmarks = library.bookmarks();
            UserLibrary.Bookmark bookmark = new UserLibrary.Bookmark();
            bookmark.phrase = phrase.getText().toString();
            bookmark.url = url.getText().toString();
            bookmarks.add(bookmark);
            library.saveBookmarks(bookmarks);
            recreate();
        }));
        for (UserLibrary.Bookmark bookmark : library.bookmarks()) {
            page.addView(Graphite.text(this, bookmark.phrase + "\n" + bookmark.url, 16, Graphite.TEXT, false));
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
