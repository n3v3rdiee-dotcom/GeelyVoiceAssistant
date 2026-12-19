package com.geely.voiceassistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import com.geely.voiceassistant.command.CommandModule;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.ArrayList;
import java.util.List;

/** Home screen. It draws status and modules. It does not recognize speech or call the car. */
public final class MainActivity extends Activity {
    private SettingsStore settings;
    private TextView status;
    private TextView result;
    private LinearLayout modules;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        LinearLayout page = Graphite.page(this, "GeelyVoiceAssistant");
        status = Graphite.text(this, "", 16, Graphite.MUTED, false);
        result = Graphite.text(this, "", 16, Graphite.TEXT, false);
        page.addView(status);
        page.addView(Graphite.button(this, "Говорить", v -> startListen()));
        page.addView(result);
        page.addView(Graphite.button(this, "Настройки", v -> startActivity(new Intent(this, SettingsActivity.class))));
        page.addView(Graphite.button(this, "О приложении", v -> showAbout()));
        modules = new LinearLayout(this);
        modules.setOrientation(LinearLayout.VERTICAL);
        page.addView(modules);
        requestNeeded();
        startServiceSafe();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        startServiceSafe();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        startServiceSafe();
    }

    private void refresh() {
        status.setText(settings.wakeEnabled()
                ? "Ожидание фразы «" + settings.wakePhrase() + "»"
                : "Активация выключена");
        String last = settings.lastResult();
        result.setText(last == null || last.isEmpty() ? "Последнего ответа ещё нет" : last);
        modules.removeAllViews();
        CommandRouter router = new CommandRouter(this, settings, new UserLibrary(this), new CarAdapter(this));
        List<CommandModule> home = router.homeModules();
        List<String> order = new ArrayList<String>(settings.moduleOrder());
        for (int i = 0; i < home.size(); i++) {
            CommandModule module = home.get(i);
            LinearLayout card = Graphite.card(this);
            card.addView(Graphite.text(this, module.title(), 20, Graphite.TEXT, true));
            card.addView(Graphite.text(this, module.description(), 14, Graphite.MUTED, false));
            Switch toggle = Graphite.toggle(this, "Включён", settings.moduleEnabled(module.id()),
                    (button, checked) -> settings.setModuleEnabled(module.id(), checked));
            card.addView(toggle);
            final int index = i;
            card.addView(Graphite.button(this, "Выше", v -> move(order, index, -1)));
            card.addView(Graphite.button(this, "Ниже", v -> move(order, index, 1)));
            card.addView(Graphite.button(this, "Настройки модуля", v -> openModule(module.id())));
            modules.addView(card);
        }
        LinearLayout hidden = Graphite.card(this);
        hidden.addView(Graphite.text(this, "Яндекс Навигация", 20, Graphite.TEXT, true));
        hidden.addView(Graphite.text(this, "Скрытый модуль маршрутов домой и на работу", 14, Graphite.MUTED, false));
        hidden.addView(Graphite.button(this, "Настройки модуля", v -> openModule("yandex")));
        modules.addView(hidden);
    }

    private void move(List<String> order, int index, int delta) {
        int target = index + delta;
        if (target < 0 || target >= order.size()) {
            return;
        }
        String item = order.remove(index);
        order.add(target, item);
        settings.setModuleOrder(order);
        refresh();
    }

    private void openModule(String id) {
        Class<?> screen = SettingsActivity.class;
        if ("car".equals(id)) screen = CarSettingsActivity.class;
        else if ("calls".equals(id)) screen = CallsSettingsActivity.class;
        else if ("browser".equals(id)) screen = BrowserSettingsActivity.class;
        else if ("player".equals(id)) screen = PlayerSettingsActivity.class;
        else if ("navigation".equals(id)) screen = NavigationSettingsActivity.class;
        else if ("scripts".equals(id)) screen = ScriptsActivity.class;
        else if ("shortcuts".equals(id)) screen = ShortcutsSettingsActivity.class;
        else if ("yandex".equals(id)) screen = YandexNaviSettingsActivity.class;
        startActivity(new Intent(this, screen));
    }

    private void startListen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestNeeded();
            return;
        }
        Intent intent = new Intent(this, AssistantService.class);
        intent.setAction(AssistantService.ACTION_LISTEN);
        startForegroundService(intent);
    }

    private void startServiceSafe() {
        AssistantService.startIfAllowed(this);
    }

    private void requestNeeded() {
        List<String> needed = new ArrayList<String>();
        String[] permissions = {
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_PHONE_STATE
        };
        for (String permission : permissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                needed.add(permission);
            }
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), 11);
        }
    }

    private void showAbout() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("О приложении")
                .setMessage("GeelyVoiceAssistant 0.1.0\nПакет com.geely.voiceassistant\nРаспознавание: sherpa-onnx, запасной движок Vosk.\nЛицензия исходного кода: MIT.")
                .setPositiveButton("Закрыть", null)
                .show();
    }
}
