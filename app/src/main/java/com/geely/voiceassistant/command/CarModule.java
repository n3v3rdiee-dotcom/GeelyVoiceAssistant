package com.geely.voiceassistant.command;

import android.content.Context;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.car.CarCatalog;
import com.geely.voiceassistant.store.SettingsStore;
import java.util.ArrayList;
import java.util.List;

public final class CarModule implements CommandModule {
    private final SettingsStore settings;
    private final CarAdapter car;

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
        CarAdapter.Outcome outcome = car.apply(action);
        if (!outcome.ok) {
            return CommandResult.fail(outcome.message);
        }
        return CommandResult.ok(outcome.message, outcome.message);
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>();
        for (CarCatalog.Family family : CarCatalog.families(settings.carModel())) {
            for (String phrase : family.phrases) {
                phrases.add(phrase);
            }
        }
        phrases.addAll(CarCatalog.spokenPhrases());
        return phrases;
    }

    private boolean blocked(CarCatalog.Action action) {
        return CarCatalog.unavailableOnModel(action, settings.effectiveCarModel())
                || settings.functionDisabled(action.family);
    }

    private CommandResult blockedResult(CarCatalog.Action action) {
        if (CarCatalog.unavailableOnModel(action, settings.effectiveCarModel())) {
            return CommandResult.fail("Эта функция недоступна на выбранной модели");
        }
        return CommandResult.fail("Эта функция автомобиля отключена");
    }
}
