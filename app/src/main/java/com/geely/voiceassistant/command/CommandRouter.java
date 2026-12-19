package com.geely.voiceassistant.command;

import android.content.Context;
import android.util.Log;
import com.geely.voiceassistant.BuildConfig;
import com.geely.voiceassistant.SpeechLog;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Scripts and shortcuts answer first. Screens never call this during layout. */
public final class CommandRouter {
    private static final String TAG = "GvaRouter";

    private final SettingsStore settings;
    private final Map<String, CommandModule> modules = new LinkedHashMap<String, CommandModule>();
    private final ScriptsModule scripts;
    private final ShortcutsModule shortcuts;

    public CommandRouter(Context context, SettingsStore settings, UserLibrary library, CarAdapter car) {
        this.settings = settings;
        scripts = new ScriptsModule(context, library);
        shortcuts = new ShortcutsModule(context, library);
        modules.put("car", new CarModule(context, settings, car));
        modules.put("calls", new CallsModule(context, settings, library));
        modules.put("browser", new BrowserModule(context, settings, library));
        modules.put("player", new PlayerModule(context, settings));
        modules.put("navigation", new NavigationModule(context, settings));
        modules.put("yandex", new YandexModule(context, library));
        modules.put("scripts", scripts);
        modules.put("shortcuts", shortcuts);
        scripts.bind(this);
    }

    public List<CommandModule> homeModules() {
        List<CommandModule> result = new ArrayList<CommandModule>();
        for (String id : settings.moduleOrder()) {
            CommandModule module = modules.get(id);
            if (module != null && !module.hiddenOnHome()) {
                result.add(module);
            }
        }
        return result;
    }

    public CommandModule module(String id) {
        return modules.get(id);
    }

    public List<String> vocabulary(String wakePhrase) {
        List<String> phrases = new ArrayList<String>();
        if (wakePhrase != null && !wakePhrase.isEmpty()) {
            phrases.add(wakePhrase);
        }
        for (CommandModule module : modules.values()) {
            phrases.addAll(module.vocabulary());
        }
        return phrases;
    }

    public CommandResult route(String phrase, boolean nested) {
        if (!nested) {
            CommandResult script = scripts.handle(phrase);
            if (script.handled) {
                return disabledOr(script, "scripts");
            }
            CommandResult shortcut = shortcuts.handle(phrase);
            if (shortcut.handled) {
                return disabledOr(shortcut, "shortcuts");
            }
        }
        for (CommandModule module : modules.values()) {
            if (module == scripts || module == shortcuts) {
                continue;
            }
            CommandResult result = module.handle(phrase);
            if (result.handled) {
                return disabledOr(result, module.id());
            }
        }
        Log.i(TAG, "no module for phrase");
        return CommandResult.fail("Команда не распознана");
    }

    public String executeChain(String utterance) {
        return execute(utterance).reply;
    }

    public ChainOutcome execute(String utterance) {
        List<String> commands = PhraseSplit.split(utterance);
        if (commands.isEmpty()) {
            return new ChainOutcome("Ничего не услышал", false);
        }
        StringBuilder spoken = new StringBuilder();
        boolean recognized = false;
        for (int i = 0; i < commands.size(); i++) {
            CommandResult result = route(commands.get(i), false);
            if (result.handled && !"Команда не распознана".equals(result.speech)) {
                recognized = true;
            }
            String piece = settings.shortReplies() ? result.shortSpeech : result.speech;
            if (spoken.length() > 0) {
                spoken.append(". ");
            }
            spoken.append(piece);
            if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                Log.i(TAG, "command " + commands.get(i) + " -> " + piece);
            }
            if (i + 1 < commands.size() && settings.commandGapMs() > 0) {
                try {
                    Thread.sleep(settings.commandGapMs());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return new ChainOutcome(spoken.toString(), recognized);
    }

    public static final class ChainOutcome {
        public final String reply;
        public final boolean recognized;

        ChainOutcome(String reply, boolean recognized) {
            this.reply = reply == null ? "" : reply;
            this.recognized = recognized;
        }
    }

    private CommandResult disabledOr(CommandResult result, String moduleId) {
        if (!settings.moduleEnabled(moduleId) && !"yandex".equals(moduleId)) {
            return CommandResult.fail("Модуль выключен");
        }
        if ("yandex".equals(moduleId) && !settings.moduleEnabled("yandex")) {
            return CommandResult.fail("Модуль выключен");
        }
        return result;
    }
}
