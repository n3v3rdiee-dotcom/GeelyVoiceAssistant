package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class BrowserModule implements CommandModule {
    private final Context context;
    private final SettingsStore settings;
    private final UserLibrary library;

    public BrowserModule(Context context, SettingsStore settings, UserLibrary library) {
        this.context = context.getApplicationContext();
        this.settings = settings;
        this.library = library;
    }

    @Override public String id() { return "browser"; }
    @Override public String title() { return "Браузер"; }
    @Override public String description() { return "Поиск, погода и закладки"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (text.equals("открой браузер")) {
            return openUrl("https://www.google.com", "Открываю браузер", "Браузер");
        }
        if (text.equals("какая погода") || text.equals("покажи погоду")) {
            return openUrl("https://yandex.ru/pogoda", "Открываю погоду", "Погода");
        }
        if (text.startsWith("найди ") || text.startsWith("поищи ")) {
            String query = text.replaceFirst("^(найди|поищи)\\s+", "");
            return openUrl("https://yandex.ru/search/?text=" + Uri.encode(query), "Ищу " + query, "Поиск");
        }
        for (UserLibrary.Bookmark bookmark : library.bookmarks()) {
            if (PhraseSplit.containsPhrase(text, bookmark.phrase) || text.equals("закладка " + PhraseSplit.normalize(bookmark.phrase))) {
                return openUrl(bookmark.url, "Открываю закладку", "Закладка");
            }
        }
        return CommandResult.miss();
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>(Arrays.asList(
                "открой браузер", "какая погода", "покажи погоду", "найди", "поищи"));
        for (UserLibrary.Bookmark bookmark : library.bookmarks()) {
            phrases.add(bookmark.phrase);
        }
        return phrases;
    }

    private CommandResult openUrl(String url, String speech, String shortSpeech) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            String preferred = settings.defaultApp("browser");
            if (preferred != null && !preferred.isEmpty()) {
                intent.setPackage(preferred);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return CommandResult.ok(speech, shortSpeech);
        } catch (RuntimeException error) {
            return CommandResult.fail("Браузер сейчас не открывается");
        }
    }
}
