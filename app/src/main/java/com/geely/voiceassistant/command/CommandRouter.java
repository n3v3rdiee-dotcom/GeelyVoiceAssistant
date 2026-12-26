package com.geely.voiceassistant.command;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import com.geely.voiceassistant.voice.SessionAudio;
import android.util.Log;
import com.geely.voiceassistant.BuildConfig;
import com.geely.voiceassistant.SpeechLog;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarCatalog;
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
    private final UserLibrary library;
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
        this.library = library;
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
        phrases.addAll(CommandAliases.read(settings).keySet());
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
        // A user synonym is an exact, one-hop fallback. Existing commands always win.
        if (!nested && !cancelled() && settings.raw().contains(CommandAliases.KEY)) {
            String target = CommandAliases.read(settings).get(PhraseSplit.normalize(phrase));
            if (target != null) {
                String id = builtIn(target);
                if (CommandAliases.allowedTarget(id)) {
                    CommandResult result = dispatch(modules.get(id), target);
                    if (result.handled) return result;
                    if (!settings.moduleEnabled(id)) return CommandResult.fail("Модуль выключен");
                }
            }
        }
        Diagnostics.record(Event.NO_MATCH);
        Log.i(TAG, "no module for phrase");
        return CommandResult.fail("Команда не распознана");
    }

    // Read-only classification. Never call handle(), route() or execute() from a preview.
    private boolean listed(String id, String text) {
        for (String entry : modules.get(id).vocabulary()) {
            if (text.equals(PhraseSplit.normalize(entry))) return true;
        }
        return false;
    }

    private String builtIn(String text) {
        if (ScreenModule.match(text) != ScreenModule.Screen.NONE
                || ScreenModule.clock(text, java.time.LocalDateTime.now()) != null) return "screen";
        if (CarCatalog.match(text, settings) != null) return "car";
        if (text.startsWith("позвони ") || text.startsWith("набери ")
                || text.equals("открой контакты") || text.equals("покажи контакты")) return "calls";
        if (text.startsWith("найди ") || text.startsWith("поищи ") || text.equals("открой браузер")
                || text.equals("какая погода") || text.equals("покажи погоду")) return "browser";
        for (UserLibrary.Bookmark item : library.bookmarks()) {
            if (PhraseSplit.containsPhrase(text, item.phrase)) return "browser";
        }
        if (listed("player", text) || text.equals("назад трек") || MediaLevel.parse(text) != null) return "player";
        if (listed("navigation", text)) return "navigation";
        if (listed("yandex", text)) return "yandex";
        return null;
    }

    private String owner(String text) {
        if (listed("scripts", text)) return "scripts";
        if (listed("shortcuts", text)) return "shortcuts";
        String id = builtIn(text);
        if (id != null && (settings.moduleEnabled(id) || listed(id, text))) return id;
        if (shortcuts.aliases().contains(text)) return "shortcuts";
        return null;
    }

    public String conflict(String phrase, String editingId) {
        String text = PhraseSplit.normalize(phrase);
        if (text.isEmpty()) return "пустая фраза";
        if (text.equals(PhraseSplit.normalize(settings.wakePhrase()))) return "фраза активации";
        if (com.geely.voiceassistant.voice.StopListen.matches(text)) return "отмена слушания";
        for (UserLibrary.Script script : library.scripts()) {
            if (sameScript(text, editingId, script.id, script.phrase)) return "другой скрипт";
        }
        if (listed("shortcuts", text) || shortcuts.aliases().contains(text)) return "ярлык";
        if (CommandAliases.read(settings).containsKey(text)) return "синоним";
        String id = builtIn(text);
        return id == null ? null : modules.get(id).title();
    }

    static boolean sameScript(String normalized, String editing, String id, String phrase) {
        return (editing == null || !editing.equals(id)) && normalized.equals(PhraseSplit.normalize(phrase));
    }

    public String aliasError(String name, String target) {
        if (!CommandAliases.single(name) || !CommandAliases.single(target) || name.equals(target))
            return "Введите две разные одиночные фразы без связок и отрицаний.";
        if (owner(name) != null || name.equals(PhraseSplit.normalize(settings.wakePhrase())))
            return "Эта фраза уже используется.";
        String id = builtIn(target);
        if (!CommandAliases.allowedTarget(id) || !id.equals(owner(target)) || !settings.moduleEnabled(id))
            return "Выберите команду включённого модуля из справочника. Звонки, скрипты и ярлыки не поддерживаются.";
        if (blockedCar(id, target)) return "Функция недоступна для выбранной модели или отключена.";
        return null;
    }

    private boolean blockedCar(String id, String text) {
        if (!"car".equals(id)) return false;
        CarCatalog.Action action = CarCatalog.match(text, settings);
        CarModule car = (CarModule) modules.get(id);
        if (action == null || car.blocked(action)) return true;
        if (action.then != null) for (CarCatalog.Action step : action.then) if (car.blocked(step)) return true;
        return false;
    }

    public String preview(String input) {
        if (com.geely.voiceassistant.voice.StopListen.matches(input)) return "Отмена прослушивания";
        List<String> lines = new ArrayList<>();
        for (String text : PhraseSplit.checked(input)) {
            String id = owner(text);
            String target = text;
            if (id == null) {
                target = CommandAliases.read(settings).get(text);
                if (target == null || !CommandAliases.allowedTarget(id = builtIn(target))) {
                    lines.add("Не распознано — " + text);
                    continue;
                }
            }
            String detail = modules.get(id).title() + " · " + target;
            if (!settings.moduleEnabled(id)) detail += " (модуль выключен)";
            else if (blockedCar(id, target)) detail += " (недоступно)";
            else if ("car".equals(id)) {
                CarCatalog.Action action = CarCatalog.match(target, settings);
                if (action.success != null && !action.success.isEmpty()) detail += " → " + action.success;
            }
            lines.add(detail);
        }
        return lines.isEmpty() ? "Введите команду" : String.join("\n", lines);
    }

    public String executeChain(String utterance) {
        return execute(utterance).reply;
    }

    public ChainOutcome execute(String utterance) {
        CarModule car = (CarModule) modules.get("car");
        car.beginTurn(utterance);
        try {
            return executeTurn(utterance);
        } finally {
            car.endTurn();
        }
    }

    private ChainOutcome executeTurn(String utterance) {
        List<String> commands = PhraseSplit.checked(utterance);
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
