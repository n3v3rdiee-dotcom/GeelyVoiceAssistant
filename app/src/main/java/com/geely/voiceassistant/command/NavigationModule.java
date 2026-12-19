package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.Arrays;
import java.util.List;

public final class NavigationModule implements CommandModule {
    private final Context context;
    private final SettingsStore settings;

    public NavigationModule(Context context, SettingsStore settings) {
        this.context = context.getApplicationContext();
        this.settings = settings;
    }

    @Override public String id() { return "navigation"; }
    @Override public String title() { return "Навигация"; }
    @Override public String description() { return "Открыть выбранный навигатор"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (!text.equals("открой навигацию") && !text.equals("открой навигатор") && !text.equals("открой карту")) {
            return CommandResult.miss();
        }
        String preferred = settings.defaultApp("navigation");
        Intent fallback = new Intent(Intent.ACTION_MAIN);
        fallback.addCategory(Intent.CATEGORY_APP_MAPS);
        if (AppLaunch.openCategory(context, preferred, fallback)) {
            return CommandResult.ok("Открываю навигацию", "Навигация");
        }
        return CommandResult.fail("Навигатор не найден");
    }

    @Override
    public List<String> vocabulary() {
        return Arrays.asList("открой навигацию", "открой навигатор", "открой карту");
    }
}
