package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.Arrays;
import java.util.List;

public final class YandexModule implements CommandModule {
    private final Context context;
    private final UserLibrary library;

    public YandexModule(Context context, UserLibrary library) {
        this.context = context.getApplicationContext();
        this.library = library;
    }

    @Override public String id() { return "yandex"; }
    @Override public String title() { return "Яндекс Навигация"; }
    @Override public String description() { return "Маршрут домой и на работу"; }
    @Override public boolean hiddenOnHome() { return true; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        boolean home = text.equals("домой") || text.equals("поехали домой") || text.equals("маршрут домой");
        boolean work = text.equals("на работу") || text.equals("поехали на работу") || text.equals("маршрут на работу");
        if (!home && !work) {
            return CommandResult.miss();
        }
        String address = home ? library.homeAddress() : library.workAddress();
        if (address == null || address.trim().isEmpty()) {
            return CommandResult.fail(home ? "Домашний адрес не сохранён" : "Рабочий адрес не сохранён");
        }
        try {
            Uri uri = Uri.parse("yandexnavi://map_search?text=" + Uri.encode(address));
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return CommandResult.ok(home ? "Строю маршрут домой" : "Строю маршрут на работу", "Маршрут");
        } catch (RuntimeException error) {
            return CommandResult.fail("Яндекс Навигатор не открылся");
        }
    }

    @Override
    public List<String> vocabulary() {
        return Arrays.asList("домой", "поехали домой", "маршрут домой", "на работу", "поехали на работу", "маршрут на работу");
    }
}
