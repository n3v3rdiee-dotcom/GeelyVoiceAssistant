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
            if (!shortcut.alias && PhraseSplit.normalize(shortcut.phrase).equals(text)) {
                if (AppLaunch.open(context, shortcut.packageName)) {
                    return CommandResult.ok("Открываю " + shortcut.label, shortcut.label);
                }
                return CommandResult.fail("Приложение ярлыка не найдено");
            }
        }
        return CommandResult.miss();
    }

    public static boolean validName(String name) {
        String normalized = PhraseSplit.normalize(name);
        return !normalized.isEmpty() && normalized.length() <= 48
                && !normalized.matches("(?:.* )?(?:и|потом|затем|после этого)(?: .*)?")
                && ScreenModule.match("открой " + normalized) == ScreenModule.Screen.NONE;
    }

    CommandResult alias(String phrase, boolean enabled) {
        String text = PhraseSplit.normalize(phrase);
        if (!text.startsWith("открой ") && !text.startsWith("запусти ")) return CommandResult.miss();
        String name = text.substring(text.indexOf(' ') + 1);
        for (UserLibrary.Shortcut item : library.shortcuts()) {
            if (item.alias && name.equals(PhraseSplit.normalize(item.phrase)) && validName(name)) {
                if (!enabled) return CommandResult.fail("Включите модуль «Ярлыки»");
                return AppLaunch.open(context, item.packageName)
                        ? CommandResult.ok("Открываю " + item.label, item.label)
                        : CommandResult.fail("Приложение не найдено");
            }
        }
        return CommandResult.miss();
    }

    public List<String> aliases() {
        List<String> phrases = new ArrayList<>();
        for (UserLibrary.Shortcut item : library.shortcuts()) {
            if (item.alias && validName(item.phrase)) {
                phrases.add("открой " + item.phrase);
                phrases.add("запусти " + item.phrase);
            }
        }
        return phrases;
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>();
        for (UserLibrary.Shortcut shortcut : library.shortcuts()) {
            if (!shortcut.alias) phrases.add(shortcut.phrase);
        }
        return phrases;
    }
}
