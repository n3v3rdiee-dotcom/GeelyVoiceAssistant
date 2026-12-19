package com.geely.voiceassistant;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.command.CommandModule;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import java.util.ArrayList;
import java.util.List;

/** Home screen. It draws status and modules. It does not recognize speech or call the car. */
public final class MainActivity extends Activity {
    private static final int ON_ACCENT = 0xFF071014;
    /** Same default interface scale as the Atlas settings screen on this head unit. */
    private static final int HOME_SCALE_TENTHS = 15;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refreshStatus = this::refreshStatus;
    private SettingsStore settings;
    private TextView status;
    private TextView result;
    private LinearLayout modules;
    private Spinner carModel;
    private boolean bindingCarModel;
    private Switch assistantSwitch;
    private boolean bindingAssistant;

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        int densityDpi = configuration.densityDpi;
        if (densityDpi == Configuration.DENSITY_DPI_UNDEFINED) {
            densityDpi = base.getResources().getDisplayMetrics().densityDpi;
        }
        configuration.densityDpi = Math.round(densityDpi * HOME_SCALE_TENTHS / 10f);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        LinearLayout page = page();

        LinearLayout session = card(page, "Сессия", "Состояние помощника и последний ответ.");
        status = Graphite.text(this, "", 16, Graphite.TEXT, true);
        session.addView(status);
        result = Graphite.text(this, "", 14, Graphite.MUTED, false);
        result.setPadding(0, dp(6), 0, 0);
        session.addView(result);
        session.addView(accentButton("Говорить", v -> startListen()), top(12));

        LinearLayout assistant = card(page, "Помощник",
                "Выключение останавливает слушание. Виджет сообщает, что помощник недоступен.");
        assistantSwitch = new Switch(this);
        assistantSwitch.setText("Включён");
        assistantSwitch.setTextColor(Graphite.TEXT);
        assistantSwitch.setTextSize(15);
        assistantSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingAssistant) {
                return;
            }
            AssistantService.setAssistantEnabled(this, checked);
            refreshStatus();
        });
        assistant.addView(assistantSwitch, top(4));
        bindAssistantSwitch();

        LinearLayout car = card(page, "Модель автомобиля",
                "Команды климата и кузова идут по выбранной модели.");
        carModel = new Spinner(this);
        carModel.setAdapter(carModelAdapter());
        carModel.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (view instanceof TextView) {
                    ((TextView) view).setTextColor(Graphite.TEXT);
                }
                if (bindingCarModel) {
                    return;
                }
                settings.setCarModel(carModelId(position));
            }

            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        car.addView(carModel, top(4));
        bindCarModel();

        LinearLayout app = group(page, "Приложение");
        app.addView(menuRow("Настройки", "Слушание, ответ, служба и копия",
                () -> startActivity(new Intent(this, SettingsActivity.class))));
        app.addView(menuRow("Диагностика микрофона", "Проверка записи и распознавания",
                () -> startActivity(new Intent(this, MicAsrDiagnosticActivity.class))));
        app.addView(menuRow("О приложении", versionName(), this::showAbout));

        TextView modulesLabel = Graphite.text(this, "Модули", 14, Graphite.MUTED, true);
        modulesLabel.setPadding(0, dp(8), 0, dp(8));
        page.addView(modulesLabel);
        modules = new LinearLayout(this);
        modules.setOrientation(LinearLayout.VERTICAL);
        page.addView(modules);
        requestNeeded();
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
        bindCarModel();
        bindAssistantSwitch();
        startServiceSafe();
        main.removeCallbacks(refreshStatus);
        main.postDelayed(refreshStatus, 400);
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refreshStatus);
        super.onPause();
    }

    private void refreshStatus() {
        if (status == null) {
            return;
        }
        status.setText(screenStatus());
        main.postDelayed(refreshStatus, 400);
    }

    private void refresh() {
        status.setText(screenStatus());
        String last = settings.lastResult();
        result.setText(last == null || last.isEmpty() ? "Последнего ответа ещё нет" : last);
        modules.removeAllViews();
        CommandRouter router = new CommandRouter(this, settings, new UserLibrary(this), new CarAdapter(this));
        for (CommandModule module : router.homeModules()) {
            modules.addView(moduleCard(module.title(), module.description(), module.id(), true));
        }
        modules.addView(moduleCard("Яндекс Навигация",
                "Скрытый модуль маршрутов домой и на работу", "yandex", false));
    }

    private LinearLayout moduleCard(String title, String description, String id, boolean canToggle) {
        LinearLayout card = cardShell();
        card.addView(Graphite.text(this, title, 18, Graphite.TEXT, true));
        TextView detail = Graphite.text(this, description, 13, Graphite.MUTED, false);
        detail.setPadding(0, dp(4), 0, dp(4));
        card.addView(detail);
        if (canToggle) {
            Switch toggle = new Switch(this);
            toggle.setText("Включён");
            toggle.setTextColor(Graphite.TEXT);
            toggle.setTextSize(15);
            toggle.setChecked(settings.moduleEnabled(id));
            toggle.setPadding(0, dp(6), 0, dp(4));
            toggle.setOnCheckedChangeListener((button, checked) -> settings.setModuleEnabled(id, checked));
            card.addView(toggle);
        }
        card.addView(menuRow("Настройки модуля", "Открыть параметры этого модуля", () -> openModule(id)));
        return card;
    }

    private void bindCarModel() {
        if (carModel == null) {
            return;
        }
        bindingCarModel = true;
        carModel.setSelection(carModelPosition(settings.carModel()));
        carModel.post(() -> bindingCarModel = false);
    }

    private ArrayAdapter<String> carModelAdapter() {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item,
                new String[] {"Geely Atlas", "Geely Preface", "Geely Monjaro", "Другая модель"}) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return tint(super.getView(position, convertView, parent));
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                return tint(super.getDropDownView(position, convertView, parent));
            }

            private View tint(View view) {
                if (view instanceof TextView) {
                    TextView text = (TextView) view;
                    text.setTextColor(Graphite.TEXT);
                    text.setTextSize(16);
                    text.setPadding(dp(8), dp(10), dp(8), dp(10));
                }
                view.setBackgroundColor(Graphite.RAISED);
                return view;
            }
        };
    }

    private static int carModelPosition(String model) {
        if ("preface".equals(model)) {
            return 1;
        }
        if ("monjaro".equals(model)) {
            return 2;
        }
        if ("other".equals(model)) {
            return 3;
        }
        return 0;
    }

    private static String carModelId(int position) {
        if (position == 1) {
            return "preface";
        }
        if (position == 2) {
            return "monjaro";
        }
        if (position == 3) {
            return "other";
        }
        return "atlas";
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

    private String screenStatus() {
        if (!settings.assistantEnabled()) {
            return "Помощник недоступен";
        }
        return AssistantState.snapshot().screenLine(settings.wakeEnabled(), settings.wakePhrase());
    }

    private void bindAssistantSwitch() {
        if (assistantSwitch == null) {
            return;
        }
        bindingAssistant = true;
        assistantSwitch.setChecked(settings.assistantEnabled());
        bindingAssistant = false;
    }

    private void startListen() {
        if (!settings.assistantEnabled()) {
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestNeeded();
            return;
        }
        AssistantService.startIfAllowed(this, AssistantService.ACTION_LISTEN);
    }

    private void startServiceSafe() {
        BootReceiver.clearPrompt(this);
        AssistantService.startIfAllowed(this);
    }

    private void requestNeeded() {
        List<String> needed = new ArrayList<String>();
        List<String> permissions = new ArrayList<String>();
        permissions.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 33) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        permissions.add(Manifest.permission.READ_CONTACTS);
        permissions.add(Manifest.permission.CALL_PHONE);
        permissions.add(Manifest.permission.READ_PHONE_STATE);
        for (String permission : permissions) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                needed.add(permission);
            }
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), 11);
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception error) {
            return BuildConfig.VERSION_NAME;
        }
    }

    private void showAbout() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("О приложении")
                .setMessage("GeelyVoiceAssistant " + versionName()
                        + "\nПакет com.geely.voiceassistant\nРаспознавание: sherpa-onnx.\nЛицензия исходного кода: MIT.")
                .setPositiveButton("Закрыть", null)
                .show();
    }

    private LinearLayout page() {
        getWindow().getDecorView().setBackgroundColor(Graphite.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Graphite.BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(24), dp(16), dp(24), dp(12));
        header.addView(Graphite.text(this, "GeelyVoiceAssistant", 24, Graphite.TEXT, true));
        TextView subtitle = Graphite.text(this, "Голосовой помощник", 13, Graphite.MUTED, false);
        subtitle.setPadding(0, dp(4), 0, 0);
        header.addView(subtitle);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(4), dp(24), dp(150));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        return column;
    }

    private LinearLayout group(LinearLayout page, String title) {
        TextView label = Graphite.text(this, title, 14, Graphite.MUTED, true);
        label.setPadding(0, dp(8), 0, dp(8));
        page.addView(label);
        LinearLayout card = cardShell();
        page.addView(card);
        return card;
    }

    private LinearLayout card(LinearLayout page, String title, String description) {
        LinearLayout card = cardShell();
        card.addView(Graphite.text(this, title, 20, Graphite.TEXT, true));
        if (description != null) {
            TextView hint = Graphite.text(this, description, 13, Graphite.MUTED, false);
            hint.setPadding(0, dp(6), 0, dp(8));
            card.addView(hint);
        }
        page.addView(card);
        return card;
    }

    private LinearLayout cardShell() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setBackground(rounded(Graphite.CARD, 8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    private View menuRow(String title, String subtitle, Runnable open) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        row.setBackground(rounded(Graphite.RAISED, 8));
        row.setClickable(true);
        row.setOnClickListener(v -> open.run());
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Graphite.text(this, title, 16, Graphite.TEXT, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView detail = Graphite.text(this, subtitle, 13, Graphite.MUTED, false);
            detail.setPadding(0, dp(2), 0, 0);
            texts.addView(detail);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Graphite.text(this, "›", 22, Graphite.ACCENT, false));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        row.setLayoutParams(params);
        return row;
    }

    private TextView accentButton(String label, View.OnClickListener click) {
        TextView button = Graphite.text(this, label, 17, ON_ACCENT, true);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(0, dp(14), 0, dp(14));
        button.setBackground(rounded(Graphite.ACCENT, 10));
        button.setClickable(true);
        button.setOnClickListener(click);
        return button;
    }

    private LinearLayout.LayoutParams top(int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(marginDp);
        return params;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
    }

    private int dp(int value) {
        return Graphite.dp(this, value);
    }
}
