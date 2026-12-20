package com.geely.voiceassistant.command;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import com.geely.voiceassistant.voice.SessionAudio;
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
import java.util.function.BooleanSupplier;

/** Scripts and shortcuts answer first. Screens never call this during layout. */
public final class CommandRouter {
    private static final String TAG = "GvaRouter";

    private final SettingsStore settings;
    private final BooleanSupplier cancelled;
    private final Map<String, CommandModule> modules = new LinkedHashMap<String, CommandModule>();
    private final ScriptsModule scripts;
    private final ShortcutsModule shortcuts;

    public CommandRouter(Context context, SettingsStore settings, UserLibrary library, CarAdapter car) {
        this(context, settings, library, car, () -> false, new SessionAudio(context, car));
    }

    public CommandRouter(Context context, SettingsStore settings, UserLibrary library, CarAdapter car,
            BooleanSupplier cancelled, SessionAudio sound) {
        this.cancelled = cancelled;
        this.settings = settings;
        scripts = new ScriptsModule(context, library);
        shortcuts = new ShortcutsModule(context, library);
        modules.put("screen", new ScreenModule(context, settings));
        modules.put("car", new CarModule(context, settings, car));
        modules.put("calls", new CallsModule(context, settings, library));
        modules.put("browser", new BrowserModule(context, settings, library));
        modules.put("player", new PlayerModule(context, settings, sound));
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
        if (settings.moduleEnabled("shortcuts")) phrases.addAll(shortcuts.aliases());
        return phrases;
    }

    public CommandResult route(String phrase, boolean nested) {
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
        if (!nested && !cancelled()) {
            boolean enabled = settings.moduleEnabled("shortcuts");
            CommandResult alias = shortcuts.alias(phrase, enabled);
            if (alias.handled) {
                Diagnostics.record(Event.SHORTCUTS);
                Diagnostics.record(!enabled ? Event.MODULE_DISABLED : alias.ok ? Event.COMMAND_OK : Event.COMMAND_FAILED);
                return alias;
            }
        }
        Diagnostics.record(Event.NO_MATCH);
        Log.i(TAG, "no module for phrase");
        return CommandResult.fail("Команда не распознана");
    }

    public String executeChain(String utterance) {
        return execute(utterance).reply;
    }

    public ChainOutcome execute(String utterance) {
        List<String> commands = PhraseSplit.split(utterance);
        if (commands.isEmpty()) {
            return new ChainOutcome("Ничего не услышал", false, false);
        }
        StringBuilder spoken = new StringBuilder();
        boolean recognized = false;
        boolean successful = true;
        for (int i = 0; i < commands.size(); i++) {
            if (cancelled()) {
                break;
            }
            CommandResult result = route(commands.get(i), false);
            successful &= result.ok;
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
        return new ChainOutcome(spoken.toString(), recognized, successful);
    }

    public static final class ChainOutcome {
        public final String reply;
        public final boolean recognized;

        public final boolean successful;

        ChainOutcome(String reply, boolean recognized, boolean successful) {
            this.successful = successful;
            this.reply = reply == null ? "" : reply;
            this.recognized = recognized;
        }
    }

    boolean cancelled() {
        return cancelled.getAsBoolean() || Thread.currentThread().isInterrupted();
    }

    private CommandResult dispatch(CommandModule module, String phrase) {
        if (cancelled()) {
            return CommandResult.fail("Отменено");
        }
        boolean enabled = settings.moduleEnabled(module.id());
        CommandResult result = dispatchIfEnabled(module, phrase, enabled);
        if (result.handled) {
            Diagnostics.record(switch (module.id()) {
                case "car" -> Event.CAR;
                case "calls" -> Event.CALLS;
                case "browser" -> Event.BROWSER;
                case "navigation" -> Event.NAVIGATION;
                case "yandex" -> Event.YANDEX;
                case "player" -> Event.PLAYER;
                case "scripts" -> Event.SCRIPTS;
                case "shortcuts" -> Event.SHORTCUTS;
                default -> Event.OTHER_MODULE;
            });
            Diagnostics.record(!enabled ? Event.MODULE_DISABLED : result.ok ? Event.COMMAND_OK : Event.COMMAND_FAILED);
        }
        return result;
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
