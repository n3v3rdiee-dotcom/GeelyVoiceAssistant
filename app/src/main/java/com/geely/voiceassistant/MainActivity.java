package com.geely.voiceassistant;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
    private TextView micBadge;
    private TextView engineBadge;
    private TextView carBadge;
    private TextView warning;
    private TextView talk;
    private int carGeneration;
    private int accent;
    private boolean largeText;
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
        Appearance.applyScale(base, configuration);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        accent = Appearance.accent(this);
        largeText = Appearance.large(this);
        LinearLayout page = page();

        LinearLayout session = cardShell();
        page.addView(session);
        LinearLayout headline = new LinearLayout(this);
        headline.setGravity(Gravity.CENTER_VERTICAL);
        status = Graphite.text(this, "", 19, Graphite.TEXT, true);
        headline.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        assistantSwitch = new Switch(this);
        assistantSwitch.setContentDescription("Голосовой помощник");
        assistantSwitch.setMinHeight(dp(48));
        assistantSwitch.setTextColor(Graphite.TEXT);
        assistantSwitch.setTextSize(15);
        assistantSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (bindingAssistant) {
                return;
            }
            AssistantService.setAssistantEnabled(this, checked);
            renderStatus();
            updateWarning();
        });
        headline.addView(assistantSwitch);
        session.addView(headline);
        bindAssistantSwitch();
        LinearLayout indicators = new LinearLayout(this);
        session.addView(indicators, top(8));
        micBadge = badge(indicators);
        engineBadge = badge(indicators);
        carBadge = badge(indicators);
        carBadge.setOnClickListener(v -> openSection("health"));
        warning = Graphite.text(this, "", 14, 0xffffd699, true);
        warning.setPadding(dp(14), dp(12), dp(14), dp(12));
        warning.setMinHeight(dp(48));
        warning.setBackground(rounded(0xff403326, 10));
        warning.setOnClickListener(v -> openSection("permissions"));
        session.addView(warning, top(12));
        result = Graphite.text(this, "", 15, Graphite.MUTED, false);
        session.addView(result, top(12));
        talk = accentButton("Говорить", v -> startListen());
        session.addView(talk, top(12));

        if (com.geely.voiceassistant.voice.SessionAudio.interrupted(this)) {
            TextView warning = Graphite.button(this, "Возможно, музыка осталась приглушённой. Проверьте громкость вручную. Нажмите, чтобы скрыть.",
                    v -> {
                        com.geely.voiceassistant.voice.SessionAudio.dismissWarning(this);
                        v.setVisibility(android.view.View.GONE);
                    });
            page.addView(warning);
        }
        LinearLayout shortcuts = new LinearLayout(this);
        page.addView(shortcuts);
        quickLink(shortcuts, "Что я умею", "Примеры команд", "guide");
        quickLink(shortcuts, "Проверить систему", "Состояние и доступы", "health");
        quickLink(shortcuts, "Журнал", "Отчёт о проблеме", "diagnostics");

        LinearLayout car = card(page, "Модель автомобиля", null);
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
                String selected = carModelId(position);
                if (!selected.equals(settings.carModel())) {
                    settings.setCarModel(selected);
                    checkCar();
                }
            }

            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        car.addView(carModel, top(4));
        bindCarModel();

        LinearLayout app = group(page, "Приложение");
        app.addView(menuRow("Мои команды", "Избранное, история и статистика", () -> openSection("usage")));
        app.addView(menuRow("Быстрая настройка", "Разрешения, автомобиль и микрофон", () -> openSection("setup")));
        app.addView(menuRow("Настройки", "Голос, разрешения, журнал и резервная копия",
                () -> startActivity(new Intent(this, SettingsActivity.class))));
        app.addView(menuRow("Диагностика микрофона", "Проверка записи и распознавания",
                () -> startActivity(new Intent(this, MicAsrDiagnosticActivity.class))));
        app.addView(menuRow("О приложении", "Версия " + versionName() + " · Проверить обновления", this::showAbout));

        TextView modulesLabel = Graphite.text(this, "Модули", 14, Graphite.MUTED, true);
        modulesLabel.setPadding(0, dp(8), 0, dp(8));
        page.addView(modulesLabel);
        modules = new LinearLayout(this);
        modules.setOrientation(LinearLayout.VERTICAL);
        page.addView(modules);
        if (!getSharedPreferences("setup", MODE_PRIVATE).getBoolean("seen", false)
                && settings.raw().getAll().isEmpty()) {
            openSection("setup");
        } else {
            requestNeeded();
        }
        getSharedPreferences("setup", MODE_PRIVATE).edit().putBoolean("seen", true).apply();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        startServiceSafe();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (accent != Appearance.accent(this) || largeText != Appearance.large(this)) {
            recreate();
            return;
        }
        refresh();
        checkCar();
        bindCarModel();
        bindAssistantSwitch();
        startServiceSafe();
        main.removeCallbacks(refreshStatus);
        main.postDelayed(refreshStatus, 400);
    }

    @Override
    protected void onPause() {
        carGeneration++;
        main.removeCallbacks(refreshStatus);
        super.onPause();
    }

    private void openSection(String section) {
        startActivity(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SECTION, section));
    }

    private void quickLink(LinearLayout parent, String title, String subtitle, String section) {
        LinearLayout link = cardShell();
        link.setGravity(Gravity.CENTER_VERTICAL);
        link.setPadding(dp(12), dp(14), dp(12), dp(14));
        link.addView(Graphite.text(this, title, 16, accent, true));
        link.addView(Graphite.text(this, subtitle, 13, Graphite.MUTED, false), top(5));
        link.setOnClickListener(v -> openSection(section));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (parent.getChildCount() > 0) params.leftMargin = dp(10);
        params.bottomMargin = dp(12);
        parent.addView(link, params);
    }

    private TextView badge(LinearLayout parent) {
        TextView label = Graphite.text(this, "", 14, Graphite.MUTED, true);
        label.setGravity(Gravity.CENTER);
        label.setMinHeight(dp(56));
        label.setBackground(rounded(Graphite.RAISED, 10));
        label.setPadding(dp(4), dp(8), dp(4), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        if (parent.getChildCount() > 0) params.leftMargin = dp(8);
        parent.addView(label, params);
        return label;
    }

    private void paint(TextView view, String text, int color) {
        if (!text.contentEquals(view.getText())) view.setText(text);
        if (view.getCurrentTextColor() != color) view.setTextColor(color);
    }

    private void checkCar() {
        int generation = ++carGeneration;
        displayCar(SystemHealth.Car.CHECKING);
        SystemHealth.checkCar(this, state -> {
            if (generation == carGeneration && !isDestroyed()) displayCar(state);
        });
    }

    private void displayCar(SystemHealth.Car state) {
        int color = state == SystemHealth.Car.READY ? 0xff9adbb9
                : state == SystemHealth.Car.DISABLED || state == SystemHealth.Car.CHECKING
                ? Graphite.MUTED : 0xffffc17b;
        paint(carBadge, "ECarX\n" + SystemHealth.carLabel(state), color);
    }

    private void updateWarning() {
        String missing = SystemHealth.missing(this, settings);
        warning.setVisibility(missing.isEmpty() ? View.GONE : View.VISIBLE);
        warning.setText(getString(R.string.access_warning, missing));
    }

    private void refreshStatus() {
        renderStatus();
        main.postDelayed(refreshStatus, 400);
    }

    private void renderStatus() {
        AssistantState.Snapshot state = AssistantState.snapshot();
        boolean on = settings.assistantEnabled();
        boolean ready = SystemHealth.ready(on, state);
        int ok = 0xff9adbb9;
        int pending = on ? 0xffffc17b : Graphite.MUTED;
        String message = !on ? "Помощник выключен" : state.listening ? "Слушаю…"
                : ready ? (settings.wakeEnabled() ? "Скажите «" + settings.wakePhrase() + "»" : "Активация по кнопке")
                : state.screenLine(settings.wakeEnabled(), settings.wakePhrase());
        paint(status, message, state.listening ? accent : ready ? Graphite.TEXT : pending);
        paint(micBadge, "Микрофон\n" + (!on ? "Выключен" : state.recording ? "Запись" : "Нет записи"),
                on && state.recording ? ok : pending);
        paint(engineBadge, "Распознавание\n" + (!on ? "Отключено" : state.engineReady ? "Готово" : "Не готово"),
                on && state.engineReady ? ok : pending);
        String last = settings.lastResult();
        result.setVisibility(last.isEmpty() ? View.GONE : View.VISIBLE);
        paint(result, "Последний ответ  ·  " + last, Graphite.MUTED);
        talk.setEnabled(on);
        talk.setAlpha(on ? 1f : 0.45f);
        String action = state.listening ? "Остановить" : "Говорить";
        if (!action.contentEquals(talk.getText())) talk.setText(action);
    }

    private void refresh() {
        renderStatus();
        updateWarning();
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
            toggle.setText(settings.moduleEnabled(id) ? "Включён" : "Выключен");
            toggle.setMinHeight(dp(48));
            toggle.setTextColor(Graphite.TEXT);
            toggle.setTextSize(15);
            toggle.setChecked(settings.moduleEnabled(id));
            toggle.setPadding(0, dp(6), 0, dp(4));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                settings.setModuleEnabled(id, checked);
                button.setText(checked ? "Включён" : "Выключен");
                updateWarning();
                if ("car".equals(id)) checkCar();
            });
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

    static int carModelPosition(String model) {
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

    static String carModelId(int position) {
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
        for (AppAccess access : new AppAccess[]{AppAccess.MIC, AppAccess.NOTIFICATIONS}) {
            if (access.canPrompt(this)) needed.add(access.runtimePermission());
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
        openSection("about");
    }

    private LinearLayout page() {
        getWindow().getDecorView().setBackgroundColor(Graphite.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Graphite.BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(24), dp(16), dp(24), dp(16));
        header.addView(Graphite.text(this, "Голосовой помощник", 24, Graphite.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView version = Graphite.text(this, versionName(), 14, accent, true);
        version.setBackground(rounded(Graphite.RAISED, 12));
        version.setPadding(dp(12), dp(6), dp(12), dp(6));
        version.setMinHeight(dp(48));
        version.setGravity(Gravity.CENTER);
        version.setContentDescription("О приложении и обновлениях");
        version.setOnClickListener(v -> showAbout());
        header.addView(version);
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
        card.setBackground(rounded(Graphite.CARD, 14));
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
        row.addView(Graphite.text(this, "›", 22, accent, false));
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
        button.setBackground(rounded(accent, 10));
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
        return Appearance.surface(this, color, radiusDp);
    }

    private int dp(int value) {
        return Graphite.dp(this, value);
    }
}
