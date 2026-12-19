package com.geely.voiceassistant.command;

import android.content.Context;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.List;

public final class ShortcutsModule implements CommandModule {
    private final Context context;
    private final UserLibrary library;

    public ShortcutsModule(Context context, UserLibrary library) {
        this.context = context.getApplicationContext();
        this.library = library;
    }

    @Override public String id() { return "shortcuts"; }
    @Override public String title() { return "Ярлыки"; }
    @Override public String description() { return "Запуск приложения своей фразой"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        for (UserLibrary.Shortcut shortcut : library.shortcuts()) {
            if (PhraseSplit.normalize(shortcut.phrase).equals(text)) {
                if (AppLaunch.open(context, shortcut.packageName)) {
                    return CommandResult.ok("Открываю " + shortcut.label, shortcut.label);
                }
                return CommandResult.fail("Приложение ярлыка не найдено");
            }
        }
        return CommandResult.miss();
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>();
        for (UserLibrary.Shortcut shortcut : library.shortcuts()) {
            phrases.add(shortcut.phrase);
        }
        return phrases;
    }
}
