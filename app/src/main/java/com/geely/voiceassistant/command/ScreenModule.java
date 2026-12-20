package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.Arrays;
import java.util.List;

final class ScreenModule implements CommandModule {
    enum Screen { HOME, CARPLAY, ANDROID_AUTO, NONE }

    private final Context context;
    private final SettingsStore settings;

    ScreenModule(Context context, SettingsStore settings) {
        this.context = context;
        this.settings = settings;
    }

    @Override public String id() { return "screen"; }
    @Override public String title() { return "Рабочий стол и телефон"; }
    @Override public String description() { return title(); }
    @Override public boolean hiddenOnHome() { return true; }
    @Override public List<String> vocabulary() {
        return Arrays.asList("домой", "открой рабочий стол", "открой карплей", "открой андроид авто");
    }

    static Screen match(String phrase) {
        return switch (PhraseSplit.normalize(phrase)) {
            case "домой", "открой рабочий стол", "открой домашний экран" -> Screen.HOME;
            case "открой карплей", "открой кар плей", "открой карплэй", "открой кар плэй",
                    "открой carplay", "открой car play" -> Screen.CARPLAY;
            case "открой андроид авто", "открой андроидавто", "открой android auto" -> Screen.ANDROID_AUTO;
            default -> Screen.NONE;
        };
    }

    @Override public CommandResult handle(String phrase) {
        Screen screen = match(phrase);
        if (screen == Screen.NONE) return CommandResult.miss();
        if (screen == Screen.HOME) {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            return AppLaunch.openCategory(context, "", home)
                    ? CommandResult.ok("Домашний экран", "Домой")
                    : CommandResult.fail("Не удалось открыть домашний экран");
        }
        boolean apple = screen == Screen.CARPLAY;
        String name = apple ? "CarPlay" : "Android Auto";
        String preferred = settings.defaultApp(apple ? "carplay" : "androidauto");
        if (AppLaunch.open(context, preferred) || openProjection(apple)) {
            return CommandResult.ok("Открываю " + name, name);
        }
        return CommandResult.fail("Выберите " + name + " в настройках приложений по умолчанию");
    }

    private boolean openProjection(boolean apple) {
        String[] packages = apple ? new String[]{"com.autolink.carplay", "com.autolink.carplay.app"}
                : new String[]{"com.geely.headunitrevived", "com.andrerinas.headunitrevived.geely",
                    "com.andrerinas.headunitrevived", "com.andrerinas.openheadunit", "com.autolink.androidauto",
                    "com.autolink.androidauto.app", "com.google.android.projection.gearhead"};
        for (String pkg : packages) {
            if (apple) {
                try {
                    context.getPackageManager().getApplicationInfo(pkg, 0);
                    context.sendBroadcast(new Intent("com.autolink.requestUI").setPackage(pkg).putExtra("ui", 0));
                    return true;
                } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException ignored) { }
            }
            if (AppLaunch.open(context, pkg)) return true;
        }
        return false;
    }
}
