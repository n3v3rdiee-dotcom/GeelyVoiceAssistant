package com.geely.voiceassistant.command;

import android.content.Context;
import android.media.session.MediaController;
import android.util.Log;
import com.geely.voiceassistant.BuildConfig;
import com.geely.voiceassistant.SpeechLog;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseCorrect;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Scripts and shortcuts answer first. Screens never call this during layout. */
public final class CommandRouter {
    private static final String TAG = "GvaRouter";

    private final SettingsStore settings;
    private final BooleanSupplier cancelled;
    private final Map<String, CommandModule> modules = new LinkedHashMap<String, CommandModule>();
    private final ScriptsModule scripts;
    private final ShortcutsModule shortcuts;

    public CommandRouter(Context context, SettingsStore settings, UserLibrary library, CarAdapter car) {
        this(context, settings, library, car, () -> false, player -> { });
    }

    public CommandRouter(Context context, SettingsStore settings, UserLibrary library, CarAdapter car,
            BooleanSupplier cancelled, Consumer<MediaController> playbackChanged) {
        this.cancelled = cancelled;
        this.settings = settings;
        scripts = new ScriptsModule(context, library);
        shortcuts = new ShortcutsModule(context, library);
        modules.put("car", new CarModule(context, settings, car));
        modules.put("calls", new CallsModule(context, settings, library));
        modules.put("browser", new BrowserModule(context, settings, library));
        modules.put("player", new PlayerModule(context, settings, playbackChanged));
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
            if (settings.moduleEnabled(module.id())) {
                phrases.addAll(module.vocabulary());
            }
        }
        return phrases;
    }

    public CommandResult route(String phrase, boolean nested) {
        phrase = PhraseCorrect.fix(phrase, vocabulary());
        if (!nested) {
            CommandResult script = dispatch(scripts, phrase);
            if (script.handled) {
                return script;
            }
            CommandResult shortcut = dispatch(shortcuts, phrase);
            if (shortcut.handled) {
                return shortcut;
            }
        }
        for (CommandModule module : modules.values()) {
            if (module == scripts || module == shortcuts) {
                continue;
            }
            CommandResult result = dispatch(module, phrase);
            if (result.handled) {
                return result;
            }
        }
        Log.i(TAG, "no module for phrase");
        return CommandResult.fail("Команда не распознана");
    }

    public String executeChain(String utterance) {
        return execute(utterance).reply;
    }

    public ChainOutcome execute(String utterance) {
        String whole = PhraseCorrect.fix(utterance, vocabulary());
        List<String> split = PhraseSplit.split(whole);
        if (split.size() > 1 && com.geely.voiceassistant.car.CarCatalog.match(whole, settings) != null) {
            boolean everyPart = true;
            for (String part : split) {
                if (com.geely.voiceassistant.car.CarCatalog.match(part, settings) == null) {
                    everyPart = false;
                    break;
                }
            }
            if (!everyPart) {
                CommandResult single = route(whole, false);
                String piece = settings.shortReplies() ? single.shortSpeech : single.speech;
                boolean recognized = single.handled && !"Команда не распознана".equals(single.speech);
                return new ChainOutcome(piece, recognized);
            }
        }
        List<String> commands = PhraseSplit.split(utterance);
        if (commands.isEmpty()) {
            return new ChainOutcome("Ничего не услышал", false);
        }
        StringBuilder spoken = new StringBuilder();
        boolean recognized = false;
        for (int i = 0; i < commands.size(); i++) {
            if (cancelled()) {
                break;
            }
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
                    int remaining = settings.commandGapMs();
                    while (!cancelled() && remaining > 0) {
                        int delay = Math.min(remaining, 50);
                        Thread.sleep(delay);
                        remaining -= delay;
                    }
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

    private List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>();
        for (CommandModule module : modules.values()) {
            phrases.addAll(module.vocabulary());
        }
        return phrases;
    }

    boolean cancelled() {
        return cancelled.getAsBoolean() || Thread.currentThread().isInterrupted();
    }

    private CommandResult dispatch(CommandModule module, String phrase) {
        if (cancelled()) {
            return CommandResult.fail("Отменено");
        }
        return dispatchIfEnabled(module, phrase, settings.moduleEnabled(module.id()));
    }

    static CommandResult dispatchIfEnabled(CommandModule module, String phrase, boolean enabled) {
        if (enabled) {
            return module.handle(phrase);
        }
        // A disabled exact match still owns its phrase, especially a custom shortcut.
        String normalized = PhraseSplit.normalize(phrase);
        for (String entry : module.vocabulary()) {
            if (normalized.equals(PhraseSplit.normalize(entry))) {
                return CommandResult.fail("Модуль выключен");
            }
        }
        return CommandResult.miss();
    }
}
