package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.List;

public final class ScriptsModule implements CommandModule {
    private final Context context;
    private final UserLibrary library;
    private CommandRouter router;

    public ScriptsModule(Context context, UserLibrary library) {
        this.context = context.getApplicationContext();
        this.library = library;
    }

    public void bind(CommandRouter router) {
        this.router = router;
    }

    @Override public String id() { return "scripts"; }
    @Override public String title() { return "Скрипты"; }
    @Override public String description() { return "Свои фразы и цепочки действий"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        for (UserLibrary.Script script : library.scripts()) {
            if (!PhraseSplit.normalize(script.phrase).equals(text)) {
                continue;
            }
            String last = "Скрипт выполнен";
            for (String step : script.steps) {
                if (router != null && router.cancelled()) {
                    return CommandResult.fail("Отменено");
                }
                last = runStep(step);
            }
            return CommandResult.ok(last, "Готово");
        }
        return CommandResult.miss();
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>();
        for (UserLibrary.Script script : library.scripts()) {
            phrases.add(script.phrase);
        }
        return phrases;
    }

    private String runStep(String step) {
        if (step == null) {
            return "Пустой шаг";
        }
        String trimmed = step.trim();
        if (trimmed.startsWith("broadcast:")) {
            Intent intent = new Intent(trimmed.substring("broadcast:".length()).trim());
            context.sendBroadcast(intent);
            return "Отправлено сообщение";
        }
        if (trimmed.startsWith("activity:")) {
            if (AppLaunch.open(context, trimmed.substring("activity:".length()).trim())) {
                return "Открыто приложение";
            }
            return "Активность не найдена";
        }
        if (router != null) {
            CommandResult nested = router.route(trimmed, true);
            if (nested.handled) {
                return nested.speech;
            }
        }
        return "Шаг не выполнен: " + trimmed;
    }
}
