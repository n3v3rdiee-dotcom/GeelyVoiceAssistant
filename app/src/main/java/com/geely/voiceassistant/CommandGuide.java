package com.geely.voiceassistant;

import android.content.Context;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarCatalog;
import com.geely.voiceassistant.command.CommandModule;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Read-only index. No handler or script is run to generate examples. */
final class CommandGuide {
    private final Map<String, Set<String>> groups = new LinkedHashMap<>();

    // Built once on the guide worker. Search runs on the UI thread for each keystroke.
    private final Map<String, String> normalized = new LinkedHashMap<>();

    static CommandGuide load(Context context) {
        SettingsStore settings = new SettingsStore(context);
        UserLibrary library = new UserLibrary(context);
        CommandRouter router = new CommandRouter(context, settings, library, new CarAdapter(context));
        CommandGuide guide = new CommandGuide();
        if (settings.moduleEnabled("car")) {
            String model = settings.effectiveCarModel();
            Set<String> disabled = settings.disabledFunctions();
            Map<String, String> titles = new LinkedHashMap<>();
            for (CarCatalog.Family family : CarCatalog.families(model)) {
                titles.put(family.id, "preface".equals(model) && "windows".equals(family.id)
                        ? "Окна и багажник" : family.title);
            }
            for (String phrase : CarCatalog.spokenPhrases()) {
                CarCatalog.Action action = CarCatalog.match(phrase, settings);
                if (allowed(action, model, disabled)) {
                    String family = action.preparation ? "prepare" : action.family;
                    guide.add(titles.getOrDefault(family, "Автомобиль"), phrase);
                }
            }
        }
        for (String id : new String[]{"screen", "player", "navigation", "yandex", "calls", "browser", "scripts", "shortcuts"}) {
            if (!settings.moduleEnabled(id)) continue;
            CommandModule module = router.module(id);
            String home = "yandex".equals(id) ? library.homeAddress() : null;
            String work = "yandex".equals(id) ? library.workAddress() : null;
            for (String phrase : module.vocabulary()) {
                if ("yandex".equals(id)) {
                    String address = phrase.contains("домой") ? home : work;
                    if (address == null || address.trim().isEmpty()) continue;
                }
                String title = switch (id) {
                    case "player" -> "Музыка";
                    case "scripts" -> "Мои сценарии";
                    default -> module.title();
                };
                if ("позвони".equals(phrase) || "набери".equals(phrase)) phrase += " [имя контакта]";
                if ("найди".equals(phrase) || "поищи".equals(phrase)) phrase += " [запрос]";
                guide.add(title, phrase);
            }
        }
        if (settings.moduleEnabled("shortcuts")) {
            for (String phrase : ((com.geely.voiceassistant.command.ShortcutsModule)
                    router.module("shortcuts")).aliases()) guide.add("Названия приложений", phrase);
        }
        for (String alias : com.geely.voiceassistant.command.CommandAliases.read(settings).keySet())
            guide.add("Мои синонимы", alias);
        return guide;
    }

    static boolean allowed(CarCatalog.Action action, String model, Set<String> disabled) {
        if (action == null || CarCatalog.unavailableOnModel(action, model)
                || disabled.contains(action.family) || (action.preparation && disabled.contains("prepare"))) {
            return false;
        }
        if (action.then != null) {
            for (CarCatalog.Action step : action.then) {
                if (!allowed(step, model, disabled)) return false;
            }
        }
        return true;
    }

    void add(String category, String phrase) {
        if (phrase != null && !phrase.trim().isEmpty()) {
            String value = phrase.trim();
            groups.computeIfAbsent(category, key -> new LinkedHashSet<>()).add(value);
            normalized.computeIfAbsent(category, PhraseSplit::normalize);
            normalized.computeIfAbsent(value, PhraseSplit::normalize);
        }
    }

    String suggestion(String text) {
        String input = PhraseSplit.normalize(text);
        if (input.length() < 4 || input.length() > 100 || PhraseSplit.containsNormalizedPhrase(input, "не")) return "";
        int best = Math.min(5, input.length() / 3);
        String candidate = "";
        for (Set<String> phrases : groups.values()) {
            for (String phrase : phrases) {
                String key = normalized.get(phrase);
                if (phrase.contains("[") || Math.abs(input.length() - key.length()) > best) continue;
                int distance = com.geely.voiceassistant.voice.PhraseCorrect.distance(input, key);
                if (distance == 0) return "";
                if (distance <= best) {
                    candidate = phrase;
                    best = distance - 1;
                }
            }
        }
        return candidate;
    }

    Map<String, Set<String>> search(String query) {
        String key = PhraseSplit.normalize(query);
        if (key.isEmpty()) return groups;
        Map<String, Set<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> entry : groups.entrySet()) {
            boolean category = normalized.get(entry.getKey()).contains(key);
            for (String phrase : entry.getValue()) {
                if (category || normalized.get(phrase).contains(key)) {
                    result.computeIfAbsent(entry.getKey(), k -> new LinkedHashSet<>()).add(phrase);
                }
            }
        }
        return result;
    }
}
