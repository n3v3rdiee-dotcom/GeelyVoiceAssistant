package com.geely.voiceassistant.command;

import com.geely.voiceassistant.Diagnostics;
import com.geely.voiceassistant.Diagnostics.Event;
import android.content.Context;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarCatalog;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.List;

public final class CarModule implements CommandModule {
    private final SettingsStore settings;
    private final CarAdapter car;
    private final java.util.Set<String> writes = new java.util.HashSet<>();
    private boolean uncertain;
    private boolean inTurn;

    void beginTurn(String utterance) {
        uncertain = CarCatalog.uncertain(com.geely.voiceassistant.voice.PhraseSplit.normalize(utterance));
        writes.clear();
        inTurn = true;
    }

    void endTurn() {
        inTurn = uncertain = false;
        writes.clear();
    }

    static boolean repeatedWrite(java.util.Set<String> seen, CarCatalog.Action action) {
        // Preserve deliberate relative adjustments and read-only queries.
        if (action.kind != CarCatalog.Kind.WRITE || action.adjust != 0 || action.then != null) return false;
        return !seen.add(action.property + "/" + action.area + "/" + action.intTarget + "/" + action.floatTarget);
    }

    public CarModule(Context context, SettingsStore settings, CarAdapter car) {
        this.settings = settings;
        this.car = car;
    }

    @Override public String id() { return "car"; }
    @Override public String title() { return "Управление автомобилем"; }
    @Override public String description() { return "Климат, кузов, режимы и состояние"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        CarCatalog.Action action = CarCatalog.match(phrase, settings);
        if (action == null) {
            return CommandResult.miss();
        }
        if (blocked(action)) {
            return blockedResult(action);
        }
        if (action.then != null) {
            for (CarCatalog.Action step : action.then) {
                if (blocked(step)) {
                    return blockedResult(step);
                }
            }
        }
        if (inTurn && action.kind == CarCatalog.Kind.WRITE && (uncertain || repeatedWrite(writes, action))) {
            Diagnostics.record(Event.CAR_BLOCKED);
            return CommandResult.fail(uncertain ? "Уточните команду автомобиля" : "Повтор команды пропущен");
        }
        CarAdapter.Outcome outcome = car.apply(action);
        if (!outcome.ok) {
            return CommandResult.fail(outcome.message);
        }
        return CommandResult.ok(outcome.message, outcome.message);
    }

    @Override
    public List<String> vocabulary() {
        return CarCatalog.spokenPhrases();
    }

    boolean blocked(CarCatalog.Action action) {
        return CarCatalog.unavailableOnModel(action, settings.effectiveCarModel())
                || (action.preparation && settings.functionDisabled("prepare"))
                || settings.functionDisabled(action.family);
    }

    private CommandResult blockedResult(CarCatalog.Action action) {
        Diagnostics.record(Event.CAR_BLOCKED);
        if (CarCatalog.unavailableOnModel(action, settings.effectiveCarModel())) {
            return CommandResult.fail("Эта функция недоступна на выбранной модели");
        }
        return CommandResult.fail("Эта функция автомобиля отключена");
    }
}
