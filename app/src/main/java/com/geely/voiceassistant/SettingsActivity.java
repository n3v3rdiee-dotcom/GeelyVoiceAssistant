package com.geely.voiceassistant;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import com.geely.voiceassistant.command.CommandAliases;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.voice.Earcons;
import com.geely.voiceassistant.store.AtomicFiles;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.JSONObject;

/** Grouped settings menu in the Atlas graphite layout. Every earlier control stays reachable. */
public final class SettingsActivity extends Activity {
    private static final int REQUEST_ACCESS = 23;
    private final java.util.EnumMap<AppAccess, TextView> accessButtons = new java.util.EnumMap<>(AppAccess.class);
    private boolean restartAfterGrant;
    private static final int REQUEST_LOG = 22;
    private static final int REQUEST_BACKUP = 21;
    private static final String BACKUP_NAME = "geely-voice-assistant-backup.json";
    static final String EXTRA_SECTION = "section";
    private static final int ON_ACCENT = 0xFF071014;
    /** Atlas settings on this head unit use the same default interface scale. */
    private static final int SETTINGS_SCALE_TENTHS = 15;

    private SettingsStore settings;
    private boolean notificationAccess;
    private String section;
    private OnBackInvokedCallback backCallback;
    private TextToSpeech speechProbe;
    private int speechProbeGeneration;
    private int healthGeneration;
    private boolean healthNeedsRefresh;
    private boolean refreshPersonalPage;
    private TextView journalInfo;
    private Switch logging;
    private TextView microphoneInfo;
    private final Runnable refreshEffects = new Runnable() {
        @Override public void run() {
            TextView info = microphoneInfo;
            if (info == null || !"recognition".equals(section) || isFinishing() || isDestroyed()) return;
            info.removeCallbacks(this);
            String value = com.geely.voiceassistant.voice.MicCapture.effectStatus();
            if (BuildConfig.DEBUG) value += com.geely.voiceassistant.speech.DecodeStats.summary();
            if (!value.contentEquals(info.getText())) info.setText(value);
            info.postDelayed(this, 1500);
        }
    };

    private final Runnable refreshJournal = this::refreshJournal;

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        int densityDpi = configuration.densityDpi;
        if (densityDpi == Configuration.DENSITY_DPI_UNDEFINED) {
            densityDpi = base.getResources().getDisplayMetrics().densityDpi;
        }
        configuration.densityDpi = Math.round(densityDpi * SETTINGS_SCALE_TENTHS / 10f);
        Appearance.applyScale(base, configuration);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        notificationAccess = NotificationAccess.enabled(this);
        section = savedInstanceState != null ? savedInstanceState.getString(EXTRA_SECTION)
                : getIntent() == null ? null : getIntent().getStringExtra(EXTRA_SECTION);
        if (section == null || section.isEmpty()) {
            showMenu();
        } else {
            showSection(section);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::leaveOrBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(EXTRA_SECTION, section);
    }

    @Override protected void onPause() {
        healthNeedsRefresh = "health".equals(section);
        refreshPersonalPage = "setup".equals(section) || "usage".equals(section);
        if (journalInfo != null) journalInfo.removeCallbacks(refreshJournal);
        if (microphoneInfo != null) microphoneInfo.removeCallbacks(refreshEffects);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopSpeechProbe();
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
            backCallback = null;
        }
        super.onDestroy();
    }

    @Override
    @SuppressLint("GestureBackNavigation")
    public void onBackPressed() {
        if (!navigateBack()) {
            super.onBackPressed();
        }
    }

    private boolean navigateBack() {
        if (section != null && !section.isEmpty()) {
            if (section.equals(getIntent().getStringExtra(EXTRA_SECTION))) return false;
            section = null;
            showMenu();
            return true;
        }
        return false;
    }

    private void leaveOrBack() {
        if (!navigateBack()) {
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (microphoneInfo != null) refreshEffects.run();
        if ("diagnostics".equals(section)) refreshJournal();
        if (refreshPersonalPage) {
            refreshPersonalPage = false;
            showSection(section);
        }
        if ("health".equals(section) && healthNeedsRefresh) {
            healthNeedsRefresh = false;
            showHealth();
        }
        if ("permissions".equals(section)) {
            refreshPermissions();
            // Android can finish binding an accessibility service after this activity resumes.
            getWindow().getDecorView().postDelayed(() -> {
                if (!isDestroyed() && "permissions".equals(section)) refreshPermissions();
            }, 900);
            notificationAccess = NotificationAccess.enabled(this);
            if (restartAfterGrant && AppAccess.MIC.status(this) == AppAccess.Status.GRANTED) {
                AssistantService.startIfAllowed(this);
            }
            restartAfterGrant = false;
        } else if (notificationAccess != NotificationAccess.enabled(this)) {
            recreate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_LOG) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Diagnostics.save(data.getData());
            }
            return;
        }
        if (requestCode != REQUEST_BACKUP || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        importUri(data.getData());
    }

    private void showMenu() {
        stopSpeechProbe();
        if (journalInfo != null) journalInfo.removeCallbacks(refreshJournal);
        journalInfo = null;
        if (microphoneInfo != null) microphoneInfo.removeCallbacks(refreshEffects);
        microphoneInfo = null;
        logging = null;
        accessButtons.clear();
        LinearLayout page = page("Настройки");
        page.addView(menuRow("Что я умею", "Найти голосовую команду", () -> openSection("guide")));

        LinearLayout listening = group(page, "Слушание");
        listening.addView(menuRow("Активация", wakeSummary(), () -> openSection("wake")));
        listening.addView(menuRow("Распознавание", "Таймаут, пауза и обработка звука", () -> openSection("recognition")));

        LinearLayout reply = group(page, "Ответ");
        reply.addView(menuRow("Речь", ReplyDisplay.summary(settings.replyMode(), settings.ttsEnabled()),
                () -> openSection("speech")));
        reply.addView(menuRow("Звук", audioSummary(), () -> openSection("sound")));

        LinearLayout system = group(page, "Система");
        system.addView(menuRow("Проверить систему", "Микрофон, речь, ECarX и разрешения",
                () -> openSection("health")));
        system.addView(menuRow("Разрешения", "Микрофон, звонки, уведомления и специальные доступы",
                () -> openSection("permissions")));
        system.addView(menuRow("Сервис", settings.autostart() ? "Запуск после загрузки включён" : "Запуск после загрузки выключен",
                () -> openSection("service")));
        system.addView(menuRow("Приложения по умолчанию", "Браузер, плеер, навигация, звонки, CarPlay и Android Auto",
                () -> startActivity(new Intent(this, AppDefaultsActivity.class))));
        system.addView(menuRow("Оформление", "Текст, цвет и облако прослушивания", () -> openSection("appearance")));

        system.addView(menuRow("Виджет рабочего стола", "Вид карточки и быстрая кнопка",
                () -> startActivity(new Intent(this, com.geely.voiceassistant.widget.VoiceWidgetConfigActivity.class))));

        LinearLayout data = group(page, "Данные");
        data.addView(menuRow("Журнал диагностики", Diagnostics.enabled() ? "Запись включена" : "Запись выключена",
                () -> openSection("diagnostics")));
        data.addView(menuRow("Резервная копия", "Настройки, скрипты, личные данные и привязки",
                () -> openSection("backup")));
    }

    private void showSection(String id) {
        if (!"speech".equals(id)) {
            stopSpeechProbe();
        }
        if ("phrases".equals(id)) {
            showPhrases();
        } else if ("setup".equals(id)) {
            showSetup();
        } else if ("usage".equals(id)) {
            showUsage();
        } else if ("history".equals(id) || "unknown".equals(id)) {
            showHistory();
        } else if ("about".equals(id)) {
            showAbout();
        } else if ("guide".equals(id)) {
            showGuide();
        } else if ("health".equals(id)) {
            showHealth();
        } else if ("permissions".equals(id)) {
            showPermissions();
        } else if ("wake".equals(id)) {
            showWake();
        } else if ("recognition".equals(id)) {
            showRecognition();
        } else if ("speech".equals(id)) {
            showSpeech();
        } else if ("sound".equals(id)) {
            showSound();
        } else if ("service".equals(id)) {
            showService();
        } else if ("appearance".equals(id)) {
            showAppearance();
        } else if ("diagnostics".equals(id)) {
            showDiagnostics();
        } else if ("backup".equals(id)) {
            showBackup();
        } else {
            section = null;
            showMenu();
        }
    }

    private void showAbout() {
        LinearLayout page = page("О приложении");
        LinearLayout app = card(page, "GeelyVoiceAssistant", "Версия " + BuildConfig.VERSION_NAME
                + "  ·  " + BuildConfig.BUILD_TYPE + "\nПакет " + getPackageName() + "\nРаспознавание речи — sherpa-onnx. Лицензия кода — MIT.");
        app.addView(button("Скопировать сведения об устройстве", v -> copyInfo()), top(8));

        LinearLayout updates = card(page, "Обновления",
                "Проверка выполняется по нажатию через GitHub. Установка только вручную.");
        android.content.SharedPreferences prefs = getSharedPreferences("updates", MODE_PRIVATE);
        ReleaseCheck.Version current = ReleaseCheck.Version.parse(BuildConfig.VERSION_NAME);
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        Switch previews = toggle("Учитывать бета-версии",
                prefs.getBoolean("previews", current != null && current.preview()), checked -> {
                    prefs.edit().putBoolean("previews", checked).apply();
                    result.removeAllViews();
                });
        updates.addView(previews);
        TextView check = button("Проверить обновления", v -> checkUpdates(v, previews, result, current));
        check.setBackground(rounded(Appearance.accent(this), 10));
        check.setTextColor(ON_ACCENT);
        updates.addView(check, top(8));
        updates.addView(result, top(8));
    }

    private void checkUpdates(View check, Switch previews, LinearLayout result, ReleaseCheck.Version current) {
        boolean includeBeta = previews.isChecked();
        check.setEnabled(false);
        previews.setEnabled(false);
        result.removeAllViews();
        result.addView(hint("Проверяем версии на GitHub…"));
        new Thread(() -> {
            ReleaseCheck found = null;
            String error = null;
            try {
                found = ReleaseCheck.fetch(includeBeta);
            } catch (ReleaseCheck.RateLimited limited) {
                error = "Достигнут лимит запросов GitHub. Повторите позже.";
            } catch (java.net.SocketTimeoutException timeout) {
                error = "GitHub не ответил вовремя. Повторите проверку.";
            } catch (java.io.IOException | org.json.JSONException | RuntimeException failure) {
                error = "Не удалось получить список версий. Проверьте подключение к интернету.";
            }
            ReleaseCheck release = found;
            String problem = error;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || !"about".equals(section)) return;
                check.setEnabled(true);
                previews.setEnabled(true);
                result.removeAllViews();
                if (problem != null) {
                    result.addView(hint(problem));
                } else if (release == null) {
                    result.addView(hint(includeBeta ? "Подходящих релизов с APK пока нет."
                            : "Стабильных релизов с APK пока нет. Можно включить бета-версии."));
                } else if (current == null) {
                    result.addView(hint("Не удалось сравнить версии. Последняя на GitHub — " + release.tag));
                } else {
                    showRelease(result, release, release.version.compareTo(current));
                }
            });
        }, "gva-update-check").start();
    }

    private void showRelease(LinearLayout result, ReleaseCheck release, int comparison) {
        String message = comparison > 0 ? "Доступна версия " + release.tag
                : comparison == 0 ? "Установлена актуальная версия " + release.tag
                : "Установленная версия новее доступной " + release.tag;
        result.addView(Graphite.text(this, message, 17, Appearance.accent(this), true), top(8));
        if (comparison >= 0 && !release.notes.trim().isEmpty()) {
            String full = release.notes.replace("**", "").replace("## ", "").trim();
            TextView notes = hint(full);
            result.addView(notes);
            if (full.length() > 320) {
                int end = full.lastIndexOf(' ', 320);
                if (end < 160) end = Character.isHighSurrogate(full.charAt(319)) ? 319 : 320;
                String preview = full.substring(0, end).trim() + "…";
                notes.setText(preview);
                result.addView(button("Показать полностью", v -> {
                    boolean collapsed = preview.contentEquals(notes.getText());
                    notes.setText(collapsed ? full : preview);
                    ((TextView) v).setText(collapsed ? "Свернуть" : "Показать полностью");
                }), top(8));
            }
        }
        if (comparison > 0 || (BuildConfig.DEBUG && comparison == 0)) {
            if (BuildConfig.DEBUG) {
                result.addView(hint("Установлена отладочная сборка. Подпись APK на GitHub отличается."));
            }
            TextView status = hint("");
            TextView action = button("Скачать APK", v -> downloadApk(release, (TextView) v, status));
            result.addView(action, top(8));
            result.addView(status);
        }
        result.addView(button("Скопировать ссылку на APK", v -> copyLink(release.download)), top(8));
    }

    private void downloadApk(ReleaseCheck release, TextView button, TextView status) {
        button.setEnabled(false);
        status.setText(R.string.apk_loading);
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            try {
                Uri uri = ApkDownload.save(app, release, percent -> runOnUiThread(() -> {
                    if (status.isAttachedToWindow()) status.setText(getString(R.string.apk_progress, percent));
                }));
                runOnUiThread(() -> {
                    if (!button.isAttachedToWindow()) {
                        Toast.makeText(app, R.string.apk_complete, Toast.LENGTH_LONG).show();
                        return;
                    }
                    status.setText(android.os.Build.VERSION.SDK_INT >= 29
                            ? R.string.apk_public : R.string.apk_private);
                    if (BuildConfig.DEBUG) {
                        button.setText(R.string.apk_complete);
                        return;
                    }
                    button.setEnabled(true);
                    button.setText(R.string.apk_install);
                    button.setOnClickListener(v -> installApk(uri, status));
                });
            } catch (java.io.IOException | RuntimeException failure) {
                runOnUiThread(() -> {
                    button.setEnabled(true);
                    status.setText(R.string.apk_failed);
                });
            }
        }, "gva-apk").start();
    }

    private void installApk(Uri uri, TextView status) {
        try {
            if (!getPackageManager().canRequestPackageInstalls()) {
                status.setText(R.string.apk_allow);
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, ApkDownload.MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (android.content.ActivityNotFoundException | SecurityException failure) {
            status.setText(R.string.apk_manual);
        }
    }

    private void copyLink(String url) {
        getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(android.content.ClipData.newPlainText("GeelyVoiceAssistant", url));
        Toast.makeText(this, "Ссылка скопирована", Toast.LENGTH_SHORT).show();
    }

    private void confirm(String title, String message, String action, Runnable confirmed) {
        showDialogBox(new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setNegativeButton("Отмена", null)
                .setPositiveButton(action, (dialog, which) -> confirmed.run()));
    }

    private void showSetup() {
        LinearLayout page = page("Быстрая настройка");
        boolean granted = AppAccess.MIC.status(this) == AppAccess.Status.GRANTED;
        LinearLayout access = card(page, "1. Доступ к микрофону",
                granted ? "Микрофон разрешён. Дополнительные доступы можно выдать по необходимости."
                        : "Разрешите запись звука, чтобы пользоваться голосовыми командами.");
        access.addView(button("Открыть разрешения", v -> openChild("permissions")), top(8));
        LinearLayout car = card(page, "2. Автомобиль", "Выберите профиль своего автомобиля.");
        car.addView(choice(new String[]{"Atlas", "Preface", "Monjaro", "Другая"},
                MainActivity.carModelPosition(settings.carModel()),
                index -> settings.setCarModel(MainActivity.carModelId(index))), top(8));
        LinearLayout test = card(page, "3. Проверка голоса", settings.wakeEnabled()
                ? "После проверки скажите «" + settings.wakePhrase() + "», затем «Какая температура?»."
                : "Голосовая активация выключена. Для команды нажмите «Говорить» на главном экране.");
        if (granted) test.addView(button("Проверить микрофон",
                v -> startActivity(new Intent(this, MicAsrDiagnosticActivity.class))), top(8));
        test.addView(button("Проверить систему и ECarX", v -> openChild("health")), top(8));
        LinearLayout sound = card(page, "4. Звук", "Проверьте сигнал активации и выберите громкость.");
        sound.addView(button("Прослушать сигнал", v -> Earcons.playCue(settings, SettingsStore.Cue.START, true)), top(6));
        sound.addView(button("Настроить звук", v -> openChild("sound")), top(6));
        page.addView(button("Завершить настройку", v -> finish()), top(10));
    }

    private org.json.JSONArray favorites() {
        return UsageData.list(settings.raw().getString("favorite_phrases", "[]"));
    }

    private void favorite(String phrase) {
        org.json.JSONArray previous = favorites();
        int count = previous.length();
        org.json.JSONArray next = UsageData.toggle(previous, phrase);
        if (count != next.length()) {
            settings.raw().edit().putString("favorite_phrases", next.toString()).apply();
        }
        String message = next.length() > count ? "Добавлено в избранное"
                : next.length() < count ? "Удалено из избранного" : "В избранном уже 50 фраз";
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void showUsage() {
        Usage usage = new Usage(this);
        LinearLayout page = page("Мои команды");
        page.addView(button("Проверка фраз и синонимы", v -> openChild("phrases")), top(6));
        LinearLayout saved = card(page, "Избранное", "Фразы для подсказки. Нажатие не выполняет команду.");
        org.json.JSONArray phrases = favorites();
        saved.addView(button("Выбрать из справочника", v -> openChild("guide")), top(6));
        for (int i = 0; i < phrases.length(); i++) {
            String phrase = phrases.optString(i);
            saved.addView(button("★  " + phrase, v -> confirm("Убрать фразу из избранного?",
                    "Фраза останется доступной для распознавания.", "Убрать", () -> {
                        favorite(phrase);
                        showUsage();
                    })), top(6));
        }
        LinearLayout history = card(page, "История команд",
                "До 50 последних фраз и ответов на этом устройстве. Могут содержать личные данные. Аудио не сохраняется.");
        history.addView(toggle("Сохранять историю", usage.enabled("remember"),
                checked -> usage.enable("remember", checked)));
        history.addView(button("Открыть историю", v -> openChild("history")), top(6));
        LinearLayout missed = card(page, "Нераспознанные команды",
                "Отдельный журнал до 50 текстов на этом устройстве. Фразы могут содержать личные данные. Без аудио и резервного копирования.");
        missed.addView(toggle("Записывать нераспознанные фразы", usage.enabled("rememberUnknown"),
                checked -> usage.enable("rememberUnknown", checked)));
        missed.addView(button("Открыть нераспознанные фразы", v -> openChild("unknown")), top(6));
        LinearLayout stats = card(page, "Статистика и время", usage.summary());
        stats.addView(toggle("Собирать статистику", usage.enabled("measure"),
                checked -> usage.enable("measure", checked)));
        stats.addView(hint("Подготовка — от начала сеанса до готовности слушать. Время до текста включает речь и паузы. "
                + "Выполнение измеряется до получения ответа без озвучивания. Значения до текста и выполнения усреднены по фразам."));
        stats.addView(button("Обновить показатели", v -> showUsage()), top(6));
        stats.addView(button("Сбросить статистику", v -> confirm("Сбросить статистику?",
                "Счётчики и замеры будут удалены.", "Сбросить", () -> {
                    usage.clear("stats");
                    showUsage();
                })), top(6));
        LinearLayout widget = card(page, "Ответ на виджете", "В режиме «Облако или виджет» ответ будет виден пассажирам. Если выключить, останется облако. Время показа задаётся в разделе «Речь», по умолчанию 8 секунд.");
        widget.addView(toggle("Показывать последний ответ", usage.enabled("widgetReply"), checked -> {
            usage.enable("widgetReply", checked);
            if (!checked) VoiceWidgetProvider.clearReply(this);
        }));
    }

    private void showHistory() {
        Usage usage = new Usage(this);
        boolean unknown = "unknown".equals(section);
        LinearLayout page = page(unknown ? "Нераспознанные команды" : "История команд");
        org.json.JSONArray items = unknown ? usage.unknown() : usage.history();
        if (items.length() == 0) {
            page.addView(hint(usage.enabled(unknown ? "rememberUnknown" : "remember") ? "Здесь появятся следующие команды."
                    : "Запись выключена. Включите её в разделе «Мои команды»."));
            return;
        }
        page.addView(button("Очистить историю", v -> confirm("Удалить все записи?",
                unknown ? "Обычная история сохранится." : "Последний ответ также будет удалён. Избранное и статистика сохранятся.", "Очистить", () -> {
                    if (unknown) usage.clear("unknown");
                    else {
                        usage.clear("history");
                        settings.setLastResult("");
                        VoiceWidgetProvider.clearReply(this);
                    }
                    showHistory();
                })), top(8));
        org.json.JSONArray saved = unknown ? null : favorites();
        java.text.DateFormat format = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT, java.text.DateFormat.MEDIUM);
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String phrase = item.optString("text");
            String detail = format.format(new java.util.Date(item.optLong("time"))) + " · " + item.optString("result")
                    + "\nДо текста " + item.optLong("listen") + " мс · выполнение " + item.optLong("route") + " мс";
            LinearLayout row = card(page, phrase, detail);
            row.addView(label(item.optString("reply")));
            if (unknown && !phrase.isEmpty()) row.addView(button("Найти похожую команду",
                    v -> startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_SECTION, "phrases")
                            .putExtra("sample", phrase))), top(6));
            if (!unknown && !phrase.isEmpty()) row.addView(favoriteButton(phrase, saved), top(6));
        }
    }

    private TextView favoriteButton(String phrase, org.json.JSONArray initial) {
        TextView item = button("", null);
        String clipped = UsageData.clip(phrase);
        java.util.function.Consumer<org.json.JSONArray> draw = saved -> {
            boolean found = false;
            for (int i = 0; i < saved.length(); i++) {
                if (clipped.equalsIgnoreCase(saved.optString(i))) {
                    found = true;
                    break;
                }
            }
            String title = "history".equals(section) ? (found ? "Убрать из избранного" : "В избранное") : phrase;
            item.setText(getString(R.string.favorite_label, found ? "★" : "☆", title));
        };
        draw.accept(initial);
        item.setOnClickListener(v -> {
            favorite(phrase);
            if ("history".equals(section)) showHistory();
            else draw.accept(favorites());
        });
        return item;
    }

    private void showPhrases() {
        LinearLayout page = page("Проверка фраз и синонимы");
        LinearLayout block = card(page, "Проверка без выполнения",
                "Введите команду без фразы активации. Проверяется смысл, а не состояние автомобиля или приложений.");
        String sample = getIntent().getStringExtra("sample");
        EditText input = field(sample == null ? "" : sample, "Например, какая температура");
        block.addView(input);
        TextView result = hint("");
        TextView check = button("Проверить фразу", v -> {
            String text = input.getText().toString().trim();
            if (text.length() > 512) { result.setText(R.string.preview_too_long); return; }
            v.setEnabled(false);
            Context app = getApplicationContext();
            new Thread(() -> {
                String description;
                try {
                    String preview = phraseRouter(app).preview(text);
                    String similar = preview.contains("Не распознано") ? CommandGuide.load(app).suggestion(text) : "";
                    description = preview + (similar.isEmpty() ? "" : "\nВозможно, вы имели в виду «" + similar + "»?");
                } catch (RuntimeException e) { description = "Не удалось проверить фразу"; }
                String value = description;
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    result.setText(value);
                    v.setEnabled(true);
                });
            }, "gva-preview-command").start();
        });
        block.addView(check, top(6));
        block.addView(result);
        if (sample != null) check.performClick();
        LinearLayout aliases = card(page, "Синонимы", "Сначала проверяются обычные команды. Синоним запускает одну команду по точному совпадению.");
        EditText name = field("", "Своя фраза, например «мне душно»");
        EditText target = field("", "Команда, например «включи кондиционер»");
        aliases.addView(name);
        aliases.addView(target);
        aliases.addView(button("Подставить фразу из проверки",
                v -> target.setText(input.getText().toString())), top(6));
        aliases.addView(button("Открыть справочник", v -> openChild("guide")), top(6));
        aliases.addView(button("Добавить синоним", v -> {
            String key = com.geely.voiceassistant.voice.PhraseSplit.normalize(name.getText().toString());
            String command = com.geely.voiceassistant.voice.PhraseSplit.normalize(target.getText().toString());
            String error = phraseRouter(this).aliasError(key, command);
            if (error != null) { name.setError(error); return; }
            var map = CommandAliases.read(settings);
            if (map.containsKey(key)) { name.setError("Этот синоним уже добавлен"); return; }
            if (map.size() >= 50) { name.setError("Можно сохранить до 50 синонимов"); return; }
            confirm("Добавить синоним?", "«" + key + "» → «" + command + "»", "Добавить", () -> {
                map.put(key, command);
                CommandAliases.save(settings, map);
                showPhrases();
            });
        }), top(8));
        CommandAliases.read(settings).forEach((key, value) -> aliases.addView(button(
                key + " → " + value + "  ·  Удалить", v -> confirm("Удалить синоним?", key, "Удалить", () -> {
                    var map = CommandAliases.read(settings);
                    map.remove(key);
                    CommandAliases.save(settings, map);
                    showPhrases();
                })), top(6)));
    }

    static CommandRouter phraseRouter(Context context) {
        return new CommandRouter(context, new SettingsStore(context), new UserLibrary(context),
                new com.geely.voiceassistant.car.CarAdapter(context));
    }

    private void showGuide() {
        LinearLayout page = page("Что я умею");
        String help = !settings.assistantEnabled() ? "Помощник выключен. Включите его на главном экране."
                : settings.wakeEnabled() ? "Скажите «" + settings.wakePhrase() + "», затем команду."
                : "Нажмите «Говорить» на главном экране и произнесите команду.";
        page.addView(hint(help + " Здесь показаны примеры включённых функций для выбранной модели. "
                + "Нажмите на фразу, чтобы добавить её в избранное или убрать из него. Команда не выполняется."));
        EditText search = field("", "Поиск по командам и разделам");
        search.setSingleLine();
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        page.addView(search, top(10));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        page.addView(list, top(12));
        list.addView(hint("Готовим примеры команд…"));
        Context app = getApplicationContext();
        new Thread(() -> {
            CommandGuide guide;
            try {
                guide = CommandGuide.load(app);
            } catch (RuntimeException failure) {
                runOnUiThread(() -> {
                    list.removeAllViews();
                    list.addView(hint("Не удалось загрузить примеры. Проверьте настройки модулей."));
                });
                return;
            }
            runOnUiThread(() -> {
                if (isDestroyed() || !"guide".equals(section)) return;
                renderGuide(list, guide, search.getText().toString());
                search.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(android.text.Editable value) {
                        renderGuide(list, guide, value.toString());
                    }
                });
            });
        }, "gva-guide").start();
    }

    private void renderGuide(LinearLayout list, CommandGuide guide, String query) {
        list.removeAllViews();
        boolean search = !query.trim().isEmpty();
        guide.search(query).forEach((title, phrases) -> {
            LinearLayout block = cardShell();
            TextView heading = Graphite.text(this, "", 16, Appearance.accent(this), true);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.setMinHeight(dp(48));
            block.setPadding(dp(16), dp(4), dp(16), dp(4));
            block.addView(heading);
            LinearLayout examples = new LinearLayout(this);
            examples.setOrientation(LinearLayout.VERTICAL);
            block.addView(examples);
            java.util.function.Consumer<Boolean> expand = open -> {
                if (open && examples.getChildCount() == 0) {
                    org.json.JSONArray saved = favorites();
                    for (String phrase : phrases) examples.addView(favoriteButton(phrase, saved), top(4));
                }
                examples.setVisibility(open ? View.VISIBLE : View.GONE);
                heading.setText(getString(R.string.guide_category, open ? "−" : "+", title, phrases.size()));
            };
            expand.accept(search);
            heading.setOnClickListener(v -> expand.accept(examples.getVisibility() != View.VISIBLE));
            list.addView(block);
        });
        if (list.getChildCount() == 0) list.addView(hint(search
                ? "Ничего не найдено. Попробуйте другое слово или проверьте включённые модули."
                : "Нет доступных примеров. Включите нужные модули на главном экране."));
    }

    private void showHealth() {
        stopSpeechProbe();
        int generation = ++healthGeneration;
        LinearLayout page = page("Проверка системы");
        LinearLayout report = card(page, "Состояние помощника",
                "Проверка читает состояние служб и данные автомобиля. Настройки машины не меняются.");
        TextView voice = Graphite.text(this, "", 16, Graphite.TEXT, false);
        voice.setPadding(0, dp(12), 0, dp(8));
        TextView car = Graphite.text(this, "ECarX  ·  Проверка…", 16, Appearance.accent(this), true);
        TextView speech = hint("Синтез речи  ·  Проверка…");
        report.addView(voice);
        report.addView(car);
        report.addView(speech);
        report.addView(hint(SystemHealth.wakeReport));
        TextView audio = hint("Проверка аудиосистемы…");
        report.addView(audio);
        SystemHealth.checkAudio(this, value -> {
            if (!isDestroyed() && generation == healthGeneration && "health".equals(section)) audio.setText(value);
        });
        Runnable update = () -> {
            AssistantState.Snapshot state = AssistantState.snapshot();
            boolean enabled = settings.assistantEnabled();
            voice.setText(getString(R.string.system_voice,
                    !enabled ? "Выключен" : SystemHealth.ready(true, state) ? "Готов" : "Не готов",
                    state.foreground && state.workerAlive ? "Работает" : "Остановлена",
                    state.recording ? "Запись" : "Нет записи",
                    state.engineReady ? "Готово" : "Не готово",
                    enabled && settings.wakeEnabled() ? "Включена" : "Выключена"));
            voice.setLineSpacing(dp(9), 1);
        };
        update.run();
        SystemHealth.checkCar(this, value -> {
            if (!isDestroyed() && generation == healthGeneration && "health".equals(section)) {
                car.setText(getString(R.string.system_car, SystemHealth.carLabel(value)));
                update.run();
            }
        });
        if (settings.ttsEnabled()) probeSpeech(speech);
        else speech.setText("Голосовые ответы  ·  Выключены");
        String missing = SystemHealth.missing(this, settings);
        report.addView(hint(!settings.assistantEnabled() ? "Включите помощника для проверки разрешений."
                : missing.isEmpty() ? "Нужные разрешения выданы."
                : "Нужны разрешения — " + missing));
        report.addView(button("Проверить ещё раз", v -> showHealth()), top(10));
        Usage usage = new Usage(this);
        LinearLayout history = card(page, "Проверки после включения экрана",
                "Последние 10 проверок микрофона, распознавания и ECarX хранятся только на устройстве.");
        history.addView(toggle("Сохранять проверки", usage.enabled("wakeHistory"),
                on -> usage.enable("wakeHistory", on)));
        var reports = UsageData.list(getSharedPreferences("private_usage", MODE_PRIVATE).getString("checks", "[]"));
        if (reports.length() > 0) {
            history.addView(button("Очистить проверки", v -> {
                usage.clear("checks");
                showHealth();
            }), top(6));
            for (int i = 0; i < reports.length(); i++) history.addView(hint(reports.optString(i)));
        }
        LinearLayout tools = group(page, "Помощь");
        tools.addView(menuRow("Разрешения", "Проверить и изменить доступы", () -> openChild("permissions")));
        tools.addView(menuRow("Сообщить о проблеме", "Записать и приложить журнал", () -> openChild("diagnostics")));
        tools.addView(button("Скопировать сведения об устройстве", v -> copyInfo()), top(8));
    }

    private void showWake() {
        LinearLayout page = page("Активация");
        LinearLayout card = card(page, "Фраза", "Помощник ждёт эту фразу, пока слушание включено.");
        card.addView(toggle("Слушать фразу активации", settings.wakeEnabled(), checked -> {
            settings.setWakeEnabled(checked);
            sendBroadcast(new Intent(Actions.WAKE_CHANGED).setPackage(getPackageName()));
            VoiceWidgetProvider.refresh(this);
        }));
        EditText phrase = field(settings.wakePhrase(), "Фраза активации");
        card.addView(phrase, top(10));
        card.addView(button("Сохранить фразу", v -> {
            settings.setWakePhrase(phrase.getText().toString());
            VoiceWidgetProvider.refresh(this);
            reload();
            recreate();
        }), top(10));
        card.addView(toggle("Пауза, если занято пассажирское сиденье", settings.passengerPause(),
                settings::setPassengerPause));
    }

    private void showRecognition() {
        LinearLayout page = page("Распознавание");
        LinearLayout card = card(page, "Слушание команды", "Сроки считаются в миллисекундах.");
        card.addView(seek("Таймаут слушания, мс", settings.listenTimeoutMs(), 3000, 20000, settings::setListenTimeoutMs));
        card.addView(seek("Задержка итога, мс", settings.resultDelayMs(), 0, 2000, settings::setResultDelayMs));
        card.addView(seek("Пауза между командами, мс", settings.commandGapMs(), 0, 3000, settings::setCommandGapMs));
        LinearLayout audio = card(page, "Обработка микрофона",
                "Изменения применяются после команды. Системный режим сохраняет настройку головного устройства.");
        String[] options = {"Системный", "Включить", "Выключить"};
        audio.addView(label("Шумоподавление"));
        audio.addView(choice(options, settings.noiseMode(), settings::setNoiseMode));
        audio.addView(label("Эхоподавление"));
        audio.addView(choice(options, settings.echoMode(), settings::setEchoMode));
        audio.addView(label("Фактическое состояние"));
        if (microphoneInfo != null) microphoneInfo.removeCallbacks(refreshEffects);
        microphoneInfo = hint("");
        audio.addView(microphoneInfo);
        refreshEffects.run();
        card.addView(button("Пересобрать словарь", v -> {
            reload();
            Toast.makeText(this, "Словарь пересобран", Toast.LENGTH_SHORT).show();
        }), top(10));
    }

    private void showSpeech() {
        stopSpeechProbe();
        LinearLayout page = page("Речь");
        LinearLayout card = card(page, "Ответ",
                "Здесь можно настроить голос и сообщения с результатом команды.");
        card.addView(hint("Для речи нужен установленный системный движок синтеза. Если движка нет, его нужно установить."));
        TextView availability = hint("Проверка синтеза речи...");
        card.addView(availability);
        card.addView(toggle("Произносить ответ", settings.ttsEnabled(), settings::setTtsEnabled));
        card.addView(seek("Громкость речи, %", settings.speechVolume(), 1, 100,
                value -> settings.raw().edit().putInt("speech_volume", value).apply()));
        card.addView(toggle("Цвет результата — зелёный или оранжевый", settings.colorResults(),
                value -> settings.raw().edit().putBoolean("color_results", value).apply()));
        card.addView(seek("Время ответа, с", settings.responseSeconds(), 0, 8,
                value -> settings.raw().edit().putInt("response_seconds", value).apply()));
        card.addView(hint("0 сохраняет прежнее время. Для точной длительности всплывающего сообщения нужен доступ поверх приложений."));
        card.addView(label("Показывать результат"), top(12));
        int mode = ReplyDisplay.mode(settings.replyMode());
        card.addView(choice(new String[]{"Облако или виджет", "Уведомление", "Без сообщений"},
                mode == ReplyDisplay.OFF ? 2 : mode, value -> {
                    settings.raw().edit().putInt("reply_mode", value == 2 ? ReplyDisplay.OFF : value).apply();
                    CommandPopup.clear();
                    VoiceWidgetProvider.clearReply(this);
                }), top(8));
        card.addView(hint("Если виджет виден, ответ появится в нём. В остальных случаях — в облаке. "
                + "Показ на виджете можно отключить в разделе «Мои команды». Уведомление приходит, если ответ не озвучен."));
        card.addView(toggle("Короткие ответы", settings.shortReplies(), settings::setShortReplies));
        card.addView(label("Аудио канал"), top(12));
        int selected = settings.audioChannel() == 3 ? 1 : 0;
        card.addView(choice(new String[] {"Канал телефона", "Канал музыки"}, selected, index ->
                settings.setAudioChannel(index == 1 ? 3 : 1)), top(8));
        probeSpeech(availability);
    }

    private void probeSpeech(TextView availability) {
        final int generation = ++speechProbeGeneration;
        speechProbe = new TextToSpeech(this, status -> availability.post(() -> {
            if (generation != speechProbeGeneration || isFinishing()) {
                return;
            }
            boolean ready = false;
            TextToSpeech current = speechProbe;
            if (status == TextToSpeech.SUCCESS && current != null) {
                int language = current.setLanguage(new Locale("ru", "RU"));
                if (language < 0) {
                    language = current.setLanguage(Locale.US);
                }
                ready = language >= 0;
            }
            availability.setText(ready
                    ? "Синтез речи доступен и готов к использованию"
                    : "Синтез речи недоступен. Ответы будут только текстом");
            stopSpeechProbe();
        }));
    }

    private void stopSpeechProbe() {
        speechProbeGeneration++;
        if (speechProbe != null) {
            speechProbe.shutdown();
            speechProbe = null;
        }
    }

    private void cueCard(LinearLayout page, SettingsStore.Cue cue, String title, String description) {
        LinearLayout card = card(page, title, description);
        card.addView(toggle("Звуковой сигнал", settings.cueEnabled(cue),
                enabled -> settings.setCueEnabled(cue, enabled)));
        card.addView(choice(new String[]{"Колокольчик", "Маримба", "Две ноты", "Капля", "Аккорд", "Классика"},
                settings.cueTone(cue), value -> {
                    settings.setCueTone(cue, value);
                    Earcons.playCue(settings, cue, true);
                }, 3, false), top(8));
        card.addView(seek("Громкость, %", settings.cueVolume(cue), 1, 100,
                value -> settings.setCueVolume(cue, value)));
        TextView preview = button("Прослушать сигнал", v -> Earcons.playCue(settings, cue, true));
        preview.setSoundEffectsEnabled(false);
        card.addView(preview, top(6));
    }

    private void showSound() {
        LinearLayout page = page("Звук");
        android.content.SharedPreferences prefs = settings.raw();
        LinearLayout profile = card(page, "Профиль звука", "Меняет только громкость сигналов и речи помощника. Обычный — 100%, тихий — 50%.");
        profile.addView(choice(new String[]{"Обычный", "Тихий", "Без звука", "Свой"},
                prefs.getInt("sound_profile", 0), n -> prefs.edit().putInt("sound_profile", n).apply()), top(6));
        profile.addView(seek("Громкость профиля «Свой», %", prefs.getInt("custom_gain", 100), 1, 100,
                n -> prefs.edit().putInt("custom_gain", n).apply()));
        profile.addView(toggle("Ночное снижение громкости", prefs.getBoolean("night_enabled", false),
                on -> prefs.edit().putBoolean("night_enabled", on).apply()));
        profile.addView(seek("Начало, час", prefs.getInt("night_start", 22), 0, 23,
                n -> prefs.edit().putInt("night_start", n).apply()));
        profile.addView(seek("Окончание, час", prefs.getInt("night_end", 7), 0, 23,
                n -> prefs.edit().putInt("night_end", n).apply()));
        profile.addView(seek("Ночью, % от дневной громкости", prefs.getInt("night_gain", 50), 1, 100,
                n -> prefs.edit().putInt("night_gain", n).apply()));
        profile.addView(hint("Одинаковые часы отключают снижение. В режиме «Без звука» предпрослушивание выключено."));
        page.addView(hint("Нажмите на название, чтобы выбрать и услышать сигнал. Громкость каждого сигнала настраивается отдельно."));
        cueCard(page, SettingsStore.Cue.START, "Активация", "Когда помощник начинает слушать.");
        cueCard(page, SettingsStore.Cue.SUCCESS, "Команда выполнена", "Один сигнал после успешного выполнения всей команды.");
        cueCard(page, SettingsStore.Cue.FAILURE, "Команда не выполнена",
                "При ошибке или нераспознанной фразе. Отмена и тишина без сигнала.");
        LinearLayout card = card(page, "Во время слушания",
                "Пока помощник слушает команду и отвечает, чужая музыка приглушается или ставится на паузу и возвращается после сессии.");
        card.addView(label("Другой звук во время слушания"), top(12));
        String mode = settings.otherAudioMode();
        int selected = SettingsStore.OTHER_AUDIO_PAUSE.equals(mode) ? 1
                : SettingsStore.OTHER_AUDIO_OFF.equals(mode) ? 2 : 0;
        card.addView(choice(new String[] {"Приглушать", "Ставить на паузу", "Не трогать"}, selected, index ->
                settings.setOtherAudioMode(index == 1
                        ? SettingsStore.OTHER_AUDIO_PAUSE
                        : index == 2 ? SettingsStore.OTHER_AUDIO_OFF : SettingsStore.OTHER_AUDIO_DUCK)), top(8));
        card.addView(hint("Только для режима «Приглушать». Помощник запрашивает временный аудиофокус без изменения громкости. ГУ или плеер может приглушить звук или поставить его на паузу."));
        TextView sampleStatus = hint("");
        card.addView(button("Проверить приглушение на 3 секунды", v -> {
            var audio = SystemHealth.activeAudio;
            if (audio == null || AssistantService.sessionLive()
                    || !SettingsStore.OTHER_AUDIO_DUCK.equals(settings.otherAudioMode())) {
                sampleStatus.setText(getString(R.string.duck_unavailable));
                return;
            }
            v.setEnabled(false);
            new Thread(() -> {
                boolean started = audio == SystemHealth.activeAudio && audio.preview(settings);
                runOnUiThread(() -> {
                    if (!v.isAttachedToWindow()) return;
                    sampleStatus.setText(started ? R.string.duck_testing : R.string.duck_unavailable);
                    v.postDelayed(() -> {
                        v.setEnabled(true);
                        if (started) sampleStatus.setText(getString(R.string.duck_result,
                                com.geely.voiceassistant.voice.SessionAudio.lastFocus(),
                                com.geely.voiceassistant.voice.SessionAudio.lastDuck()));
                    }, started ? 3100 : 0);
                });
            }, "gva-preview-audio").start();
        }), top(8));
        card.addView(sampleStatus);
        card.addView(hint(NotificationAccess.enabled(this)
                ? "Доступ к уведомлениям включён. Пауза музыки и команды плеера видят медиасессии."
                : "Для управления сторонними плеерами включите доступ к уведомлениям. Для штатного радио OneOS этот доступ не требуется."));
        card.addView(button("Проверить аудиосистему", v -> openChild("health")), top(8));
        card.addView(button("Открыть доступ к уведомлениям",
                v -> openSystem(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))), top(10));
    }

    private void showService() {
        LinearLayout page = page("Сервис");
        LinearLayout card = card(page, "Служба", null);
        card.addView(toggle("Помощник включён", settings.assistantEnabled(), checked -> {
            AssistantService.setAssistantEnabled(this, checked);
        }));
        card.addView(toggle("Запускать после загрузки", settings.autostart(), settings::setAutostart));
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            card.addView(hint("Если система ограничит доступ к микрофону, откройте помощник из уведомления."));
        }
        card.addView(button("Приложения по умолчанию",
                v -> startActivity(new Intent(this, AppDefaultsActivity.class))), top(10));
    }

    private void showDialogBox(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        int width = getWindow().getDecorView().getWidth();
        if (width > 0 && dialog.getWindow() != null) {
            dialog.getWindow().setLayout(Math.min(width * 9 / 10, dp(620)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void applyAppearance(int index, boolean large) {
        if (index != Appearance.selected(this) || large != Appearance.large(this)) {
            Appearance.save(this, index, large);
            recreate();
        }
    }

    private void showAppearance() {
        LinearLayout page = page("Оформление");
        LinearLayout screen = card(page, "Главный экран и настройки",
                "Размер текста и цвет кнопок не меняют виджет Atlas и облако прослушивания.");
        screen.addView(label("Размер текста"));
        screen.addView(choice(new String[]{"Обычный", "Крупный"}, Appearance.large(this) ? 1 : 0,
                index -> applyAppearance(Appearance.selected(this), index == 1)), top(8));
        screen.addView(label("Цвет акцента"), top(12));
        screen.addView(choice(new String[]{"Голубой", "Мятный", "Песочный"}, Appearance.selected(this),
                index -> applyAppearance(index, Appearance.large(this))), top(8));
        screen.addView(button("Вернуть стандартное оформление", v -> showDialogBox(new AlertDialog.Builder(this)
                .setTitle("Сбросить оформление?")
                .setMessage("Будут восстановлены обычный размер текста и голубой цвет кнопок.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сбросить", (dialog, which) -> applyAppearance(0, false)))), top(12));
        LinearLayout cloud = card(page, "Облако «Слушаю»",
                "Размер плавающего облака, когда карточка виджета не на экране. 100 — текущий размер.");
        cloud.addView(seek("Размер облака, %", settings.islandScalePercent(), 100, 200,
                settings::setIslandScalePercent));
        android.content.SharedPreferences prefs = settings.raw();
        cloud.addView(hint("Чтобы облако не дублировало видимый виджет Atlas, включите службу помощника "
                + "в специальных возможностях. Без этого доступа облако появляется при голосовой активации."));
        cloud.addView(button("Проверить разрешения", v -> openChild("permissions")), top(6));
        cloud.addView(label("Положение"));
        cloud.addView(choice(new String[]{"Центр", "Сверху", "Снизу"}, prefs.getInt("cloud_position", 0),
                n -> prefs.edit().putInt("cloud_position", n).apply()), top(6));
        cloud.addView(label("Цвет фона"));
        cloud.addView(choice(new String[]{"Графит", "Синий", "Мята"}, prefs.getInt("cloud_color", 0),
                n -> prefs.edit().putInt("cloud_color", n).apply()), top(6));
        cloud.addView(seek("Прозрачность фона, %", 100 - settings.cloudOpacity(), 0, 100,
                settings::setCloudTransparency));
        cloud.addView(hint("При 100% видны только текст и микрофон."));
        cloud.addView(toggle("Прямоугольное облако", prefs.getBoolean("cloud_square", false),
                on -> prefs.edit().putBoolean("cloud_square", on).apply()));
        cloud.addView(toggle("Уровень микрофона вместо пульсации", prefs.getBoolean("cloud_level", false),
                on -> prefs.edit().putBoolean("cloud_level", on).apply()));
        cloud.addView(toggle("Пульсирующий микрофон", prefs.getBoolean("cloud_animate", false),
                on -> prefs.edit().putBoolean("cloud_animate", on).apply()));
        cloud.addView(hint("Если системные анимации отключены, при прослушивании останется статичный индикатор."));
        cloud.addView(button("Сбросить настройки облака", v -> confirm("Сбросить настройки облака?",
                "Вернутся графитовый фон с прозрачностью 80%, обычный размер и положение по центру.", "Сбросить", () -> {
                    prefs.edit().remove("cloud_position").remove("cloud_color").remove("cloud_opacity")
                            .remove("cloud_square").remove("cloud_level").remove("cloud_animate").remove("island_scale_percent").apply();
                    showAppearance();
                })), top(8));
    }

    private void showPermissions() {
        LinearLayout page = page("Разрешения");
        page.addView(hint("Для голосовых команд нужен микрофон. Остальные разрешения нужны только для отдельных функций."));
        accessButtons.clear();
        LinearLayout group = group(page, "Голос и уведомления");
        for (AppAccess access : AppAccess.values()) {
            if (access == AppAccess.CONTACTS) group = group(page, "Звонки");
            if (access == AppAccess.MEDIA) group = group(page, "Специальный доступ");
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.addView(Graphite.text(this, access.title, 16, Graphite.TEXT, true));
            info.addView(hint(access.purpose));
            row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView action = button("", v -> requestAccess(access));
            action.setMinHeight(dp(48));
            action.setMinWidth(dp(126));
            action.setMaxWidth(dp(156));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.leftMargin = dp(10);
            row.addView(action, params);
            group.addView(row);
            accessButtons.put(access, action);
        }
        page.addView(button("Открыть настройки приложения", v -> openSystem(AppAccess.details(this))), top(8));
        refreshPermissions();
    }

    private void refreshPermissions() {
        for (AppAccess access : accessButtons.keySet()) {
            TextView button = accessButtons.get(access);
            AppAccess.Status status = access.status(this);
            boolean granted = status == AppAccess.Status.GRANTED;
            String label = switch (status) {
                case GRANTED -> "Разрешено";
                case INACTIVE -> "Доступ есть. Служба остановлена";
                case MISSING -> "Разрешить";
                case UNKNOWN -> "Проверить";
            };
            button.setText(label);
            button.setContentDescription(access.title + ". " + label);
            button.setTextColor(granted ? 0xffa0dfb6 : Graphite.TEXT);
            button.setBackground(rounded(granted ? 0xff213a30 : 0xff435d71, 8));
        }
    }

    private void requestAccess(AppAccess access) {
        restartAfterGrant = access == AppAccess.MIC && access.status(this) == AppAccess.Status.MISSING;
        try {
            if (access.canPrompt(this)) {
                requestPermissions(new String[]{access.runtimePermission()}, REQUEST_ACCESS);
                return;
            }
        } catch (RuntimeException unsupported) {
            // Some head units expose only the package settings page.
        }
        openSystem(access.settings(this));
    }

    private void openSystem(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException unavailable) {
            try {
                startActivity(AppAccess.details(this));
            } catch (RuntimeException missing) {
                Toast.makeText(this, "Системные настройки недоступны на этом устройстве", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != REQUEST_ACCESS) return;
        refreshPermissions();
        if (results.length > 0 && permissions.length > 0
                && results[0] != android.content.pm.PackageManager.PERMISSION_GRANTED
                && !shouldShowRequestPermissionRationale(permissions[0])) {
            showDialogBox(new AlertDialog.Builder(this)
                    .setTitle("Доступ не предоставлен")
                    .setMessage("Android больше не показывает запрос. Измените разрешение в настройках приложения.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Настройки", (dialog, which) -> {
                        restartAfterGrant = android.Manifest.permission.RECORD_AUDIO.equals(permissions[0]);
                        openSystem(AppAccess.details(this));
                    }));
        }
    }

    private void showDiagnostics() {
        LinearLayout page = page("Журнал диагностики");
        LinearLayout log = card(page, "Запись событий",
                "Включите запись, повторите проблему и выключите запись. "
                + "Запись продолжается после перезапуска приложения до отключения или окончания таймера.");
        logging = toggle("Записывать события", Diagnostics.enabled(), value -> {
            Diagnostics.setEnabled(value);
            refreshJournal();
        });
        log.addView(logging);
        log.addView(toggle("Остановить автоматически через 30 минут", Diagnostics.timed(), value -> {
            Diagnostics.setTimed(value);
            refreshJournal();
        }));
        journalInfo = hint("");
        journalInfo.setTextColor(Appearance.accent(this));
        log.addView(journalInfo);
        refreshJournal();
        log.addView(hint("До 512 КБ на устройстве. Старые события удаляются автоматически. "
                + "Аудио, текст команд, ответы, контакты и адреса не записываются."));
        LinearLayout report = card(page, "Отчёт для поддержки",
                "В TXT входят события и ошибки, версии ПО и прошивки, модель автомобиля, модули, разрешения и состояние служб. При включённой статистике добавляются счётчики и замеры. "
                + "Прикрепите файл к сообщению и укажите примерное время сбоя. Отправка только вручную.");
        report.addView(button("Сохранить TXT", v -> Diagnostics.whenNotEmpty(this::saveJournal)), top(8));
        report.addView(button("Сообщить о проблеме", v -> shareJournal()), top(8));
        report.addView(button("Скопировать сведения об устройстве", v -> copyInfo()), top(8));
        report.addView(button("Очистить журнал", v -> showDialogBox(new AlertDialog.Builder(this)
                .setTitle("Очистить журнал?")
                .setMessage("События в приложении будут удалены. Сохранённые вами файлы останутся.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Очистить", (dialog, which) -> {
                    Diagnostics.clear();
                    refreshJournal();
                }))), top(8));
    }

    private void refreshJournal() {
        if (journalInfo == null || !"diagnostics".equals(section)) return;
        TextView target = journalInfo;
        target.removeCallbacks(refreshJournal);
        boolean active = Diagnostics.enabled();
        if (logging.isChecked() != active) {
            logging.setChecked(active);
            return;
        }
        long stop = Diagnostics.stopAt();
        Diagnostics.stats((bytes, last) -> {
            if (target != journalInfo || isDestroyed()) return;
            java.text.DateFormat time = android.text.format.DateFormat.getTimeFormat(this);
            String stamp = last == 0 ? "Нет событий" : "Последняя запись "
                    + android.text.format.DateFormat.getDateFormat(this).format(new java.util.Date(last))
                    + " " + time.format(new java.util.Date(last));
            String timer = stop > 0 ? "   ·   До " + time.format(new java.util.Date(stop)) : "";
            target.setText(getString(R.string.journal_details, android.text.format.Formatter.formatFileSize(this, bytes), stamp, timer));
        });
        if (active) target.postDelayed(refreshJournal, 2000);
    }

    private void copyInfo() {
        String info = "GeelyVoiceAssistant " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE
                + ") " + BuildConfig.BUILD_TYPE + "\nAndroid " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\n" + Build.MANUFACTURER + " " + Build.MODEL
                + "\nПрофиль автомобиля — " + settings.carModel() + "\n" + Diagnostics.details(this);
        getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(android.content.ClipData.newPlainText("GeelyVoiceAssistant", info));
        Toast.makeText(this, "Сведения скопированы", Toast.LENGTH_SHORT).show();
    }

    private void saveJournal() {
        if (isFinishing() || isDestroyed()) return;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, Diagnostics.filename()), REQUEST_LOG);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Нет выбора файлов. Попробуйте поделиться журналом.", Toast.LENGTH_LONG).show();
        }
    }

    private void shareJournal() {
        Diagnostics.share(uri -> {
            if (isFinishing() || isDestroyed()) return;
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "GeelyVoiceAssistant " + BuildConfig.VERSION_NAME)
                    .putExtra(Intent.EXTRA_TEXT, "Что произошло и когда?\n\nКакой результат ожидали?\n")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(android.content.ClipData.newRawUri("Журнал диагностики", uri));
            try {
                startActivity(Intent.createChooser(send, "Сообщить о проблеме"));
            } catch (RuntimeException error) {
                Toast.makeText(this, "Не удалось открыть меню отправки. Сохраните TXT.", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showBackup() {
        LinearLayout page = page("Резервная копия");
        LinearLayout card = card(page, "Файл",
                "Копия содержит личные данные, скрипты, привязки, избранное, оформление и настройки виджета. История, статистика и разрешения на их сбор не переносятся.");
        card.addView(button("Выгрузить копию", v -> exportBackup()), top(8));
        card.addView(button("Загрузить копию", v -> confirmImportSaved()), top(8));
        card.addView(button("Загрузить копию из файла", v -> pickBackup()), top(8));
    }

    private void openChild(String id) {
        startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_SECTION, id));
    }

    private void openSection(String id) {
        section = id;
        showSection(id);
    }

    private LinearLayout page(String title) {
        getWindow().getDecorView().setBackgroundColor(Graphite.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Graphite.BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(24), dp(16), dp(24), dp(12));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = Graphite.text(this, "‹", 28, Graphite.TEXT, false);
        back.setGravity(Gravity.CENTER);
        back.setMinWidth(dp(48));
        back.setMinHeight(dp(48));
        back.setContentDescription("Назад");
        back.setOnClickListener(v -> leaveOrBack());
        titleRow.addView(back);
        titleRow.addView(Graphite.text(this, title, 24, Graphite.TEXT, true));
        header.addView(titleRow);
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
            card.addView(hint(description));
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
        row.addView(Graphite.text(this, "›", 22, Appearance.accent(this), false));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (((LinearLayout) row.getParent()) != null) {
            params.topMargin = dp(8);
        }
        row.setLayoutParams(params);
        // First row in a group sits closer to the card edge; later rows get a gap when attached.
        row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                ViewGroup parent = (ViewGroup) view.getParent();
                if (parent != null && parent.indexOfChild(view) > 0) {
                    LinearLayout.LayoutParams attached = (LinearLayout.LayoutParams) view.getLayoutParams();
                    attached.topMargin = dp(8);
                    view.setLayoutParams(attached);
                }
            }
            @Override public void onViewDetachedFromWindow(View view) { }
        });
        return row;
    }

    private Switch toggle(String label, boolean checked, BoolSink sink) {
        Switch view = new Switch(this);
        view.setMinHeight(dp(48));
        view.setText(label);
        view.setTextColor(Graphite.TEXT);
        view.setTextSize(15);
        view.setChecked(checked);
        view.setPadding(0, dp(10), 0, dp(4));
        view.setOnCheckedChangeListener((button, value) -> sink.set(value));
        return view;
    }

    private LinearLayout choice(String[] options, int selected, IntSink sink) {
        return choice(options, selected, sink, options.length, true);
    }

    private LinearLayout choice(String[] options, int selected, IntSink sink, int columns, boolean clickSound) {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        TextView[] segments = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                group.addView(row, top(i == 0 ? 0 : 6));
            }
            int index = i;
            TextView segment = Graphite.text(this, options[i], 14, Graphite.TEXT, false);
            segment.setGravity(Gravity.CENTER);
            segment.setMinHeight(dp(48));
            segment.setMaxLines(2);
            segment.setPadding(dp(8), dp(11), dp(8), dp(11));
            segment.setClickable(true);
            segment.setSoundEffectsEnabled(clickSound);
            paintSegment(segment, i == selected);
            segment.setOnClickListener(v -> {
                for (int j = 0; j < segments.length; j++) {
                    paintSegment(segments[j], j == index);
                }
                sink.set(index);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % columns != 0) params.leftMargin = dp(6);
            row.addView(segment, params);
            segments[i] = segment;
        }
        return group;
    }

    private void paintSegment(TextView segment, boolean selected) {
        segment.setSelected(selected);
        segment.setBackground(rounded(selected ? Appearance.accent(this) : Graphite.RAISED, 8));
        segment.setTextColor(selected ? ON_ACCENT : Graphite.TEXT);
    }

    private TextView button(String label, View.OnClickListener click) {
        TextView button = Graphite.text(this, label, 14, Graphite.TEXT, false);
        button.setMinHeight(dp(48));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        button.setBackground(rounded(Graphite.RAISED, 8));
        button.setClickable(true);
        button.setOnClickListener(click);
        return button;
    }

    private EditText field(String value, String hint) {
        EditText input = new EditText(this);
        input.setText(value);
        input.setTextColor(Graphite.TEXT);
        input.setHint(hint);
        input.setHintTextColor(Graphite.MUTED);
        input.setTextSize(16);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(rounded(Graphite.RAISED, 12));
        return input;
    }

    private LinearLayout seek(String label, int value, int min, int max, IntSink sink) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView caption = Graphite.text(this, label + ": " + value, 14, Graphite.MUTED, false);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int next = min + progress;
                caption.setText(getString(R.string.setting_value, label, next));
                if (fromUser) {
                    sink.set(next);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        box.addView(caption);
        box.addView(bar);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        box.setLayoutParams(params);
        return box;
    }

    private TextView hint(String text) {
        TextView view = Graphite.text(this, text, 13, Graphite.MUTED, false);
        view.setPadding(0, dp(6), 0, dp(4));
        view.setLineSpacing(0, 1.15f);
        return view;
    }

    private TextView label(String text) {
        TextView view = Graphite.text(this, text, 14, Graphite.MUTED, true);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private String wakeSummary() {
        if (!settings.wakeEnabled()) {
            return "Слушание фразы выключено";
        }
        return "Фраза «" + settings.wakePhrase() + "»";
    }

    private String audioSummary() {
        String mode = settings.otherAudioMode();
        if (SettingsStore.OTHER_AUDIO_PAUSE.equals(mode)) {
            return "Музыка ставится на паузу";
        }
        if (SettingsStore.OTHER_AUDIO_OFF.equals(mode)) {
            return "Чужой звук не трогается";
        }
        return "Системное приглушение";
    }

    private void reload() {
        if (settings.assistantEnabled()) {
            AssistantService.startIfAllowed(this, AssistantService.ACTION_RELOAD);
        } else {
            AssistantService.setAssistantEnabled(this, false);
        }
    }

    private void exportBackup() {
        try {
            JSONObject backup = new UserLibrary(this).exportAll(settings);
            File file = new File(getExternalFilesDir(null), BACKUP_NAME);
            if (!AtomicFiles.write(file, backup.toString(2))) {
                throw new IllegalStateException("backup write failed");
            }
            Toast.makeText(this, "Копия записана: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Копия не записана", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmImportSaved() {
        File file = new File(getExternalFilesDir(null), BACKUP_NAME);
        if (!file.isFile()) {
            Toast.makeText(this, "Сохранённой копии нет", Toast.LENGTH_SHORT).show();
            return;
        }
        showDialogBox(new AlertDialog.Builder(this)
                .setTitle("Загрузить копию")
                .setMessage("Текущие настройки, скрипты, личные данные и привязки будут заменены.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Загрузить", (dialog, which) -> importFile(file)));
    }

    private void pickBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        try {
            startActivityForResult(intent, REQUEST_BACKUP);
        } catch (RuntimeException error) {
            Toast.makeText(this, "Выбор файла недоступен", Toast.LENGTH_SHORT).show();
        }
    }

    private void importFile(File file) {
        importBackup(() -> new FileInputStream(file));
    }

    private void importUri(Uri uri) {
        importBackup(() -> getContentResolver().openInputStream(uri));
    }

    private void importBackup(java.util.concurrent.Callable<InputStream> source) {
        AlertDialog progress = new AlertDialog.Builder(this).setMessage("Загрузка копии…")
                .setCancelable(false).show();
        new Thread(() -> {
            String failure = null;
            try {
                String text;
                try (InputStream input = source.call()) {
                    if (input == null) throw new java.io.IOException();
                    text = readAll(input);
                }
                JSONObject root = new JSONObject(text);
                if (!new UserLibrary(this).importAll(settings, root)) failure = "Это не копия GeelyVoiceAssistant";
            } catch (Exception error) {
                failure = "Копия не прочитана";
            }
            String message = failure;
            runOnUiThread(() -> {
                if (message == null) {
                    reload();
                    VoiceWidgetProvider.refresh(this);
                }
                if (isDestroyed() || isFinishing()) return;
                progress.dismiss();
                Toast.makeText(this, message == null ? "Копия загружена" : message, Toast.LENGTH_SHORT).show();
                if (message == null) recreate();
            });
        }, "gva-import").start();
    }

    private static String readAll(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (output.size() + read > 8 * 1024 * 1024) {
                throw new java.io.IOException("Backup exceeds 8 MiB");
            }
            output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8.name());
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

    private interface IntSink {
        void set(int value);
    }

    private interface BoolSink {
        void set(boolean value);
    }
}
