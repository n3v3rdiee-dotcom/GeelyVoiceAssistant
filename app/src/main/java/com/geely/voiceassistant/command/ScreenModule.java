package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.Arrays;
import java.util.List;

public final class ScreenModule implements CommandModule {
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
        return Arrays.asList("домой", "открой рабочий стол", "открой карплей", "открой андроид авто",
                "который час", "сколько времени", "какое сегодня число", "какой сегодня день");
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

    static String clock(String text, java.time.LocalDateTime now) {
        String pattern = switch (text) {
            case "который час", "сколько времени", "скажи время", "сколько сейчас времени" -> "HH:mm";
            case "какое сегодня число", "какая сегодня дата", "какой сегодня день", "скажи дату" -> "EEEE, d MMMM yyyy";
            default -> null;
        };
        return pattern == null ? null : now.format(java.time.format.DateTimeFormatter.ofPattern(
                pattern, new java.util.Locale("ru", "RU")));
    }

    @Override public CommandResult handle(String phrase) {
        String answer = clock(PhraseSplit.normalize(phrase), java.time.LocalDateTime.now());
        if (answer != null) return CommandResult.ok(answer, answer);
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

    private static String[] packages(boolean apple) {
        return apple ? new String[]{"com.autolink.carplay", "com.autolink.carplay.app"}
                : new String[]{"com.geely.headunitrevived", "com.andrerinas.headunitrevived.geely",
                    "com.andrerinas.headunitrevived", "com.andrerinas.openheadunit", "com.autolink.androidauto",
                    "com.autolink.androidauto.app", "com.google.android.projection.gearhead"};
    }

    public static String availability(Context context, SettingsStore settings, boolean apple) {
        String preferred = settings.defaultApp(apple ? "carplay" : "androidauto");
        try {
            if (preferred != null && !preferred.isEmpty()
                    && context.getPackageManager().getLaunchIntentForPackage(preferred) != null)
                return "выбрано приложение";
            for (String pkg : packages(apple)) {
                try {
                    if (context.getPackageManager().getApplicationInfo(pkg, 0).enabled) return "приложение доступно";
                } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
            }
        } catch (RuntimeException unavailable) { return "не удалось проверить"; }
        return "приложение не найдено";
    }

    private boolean openProjection(boolean apple) {
        for (String pkg : packages(apple)) {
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
