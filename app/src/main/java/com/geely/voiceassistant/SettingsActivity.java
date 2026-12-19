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
    private static final int REQUEST_BACKUP = 21;
    private static final String BACKUP_NAME = "geely-voice-assistant-backup.json";
    private static final String EXTRA_SECTION = "section";
    private static final int ON_ACCENT = 0xFF071014;
    /** Atlas settings on this head unit use the same default interface scale. */
    private static final int SETTINGS_SCALE_TENTHS = 15;

    private SettingsStore settings;
    private boolean notificationAccess;
    private String section;
    private OnBackInvokedCallback backCallback;
    private TextToSpeech speechProbe;
    private int speechProbeGeneration;

    @Override
    protected void attachBaseContext(Context base) {
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        int densityDpi = configuration.densityDpi;
        if (densityDpi == Configuration.DENSITY_DPI_UNDEFINED) {
            densityDpi = base.getResources().getDisplayMetrics().densityDpi;
        }
        configuration.densityDpi = Math.round(densityDpi * SETTINGS_SCALE_TENTHS / 10f);
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        notificationAccess = NotificationAccess.enabled(this);
        section = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_SECTION);
        if (section == null || section.isEmpty()) {
            showMenu();
        } else {
            showSection(section);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = this::navigateBack;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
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
        if (notificationAccess != NotificationAccess.enabled(this)) {
            recreate();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_BACKUP || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        importUri(data.getData());
    }

    private void showMenu() {
        stopSpeechProbe();
        LinearLayout page = page("Настройки");
        page.addView(hint("Выберите группу. Каждый пункт открывает свои переключатели и кнопки."));

        LinearLayout listening = group(page, "Слушание");
        listening.addView(menuRow("Активация", wakeSummary(), () -> openSection("wake")));
        listening.addView(menuRow("Распознавание", "Таймаут, пауза и обработка звука", () -> openSection("recognition")));

        LinearLayout reply = group(page, "Ответ");
        reply.addView(menuRow("Речь", settings.ttsEnabled() ? "Ответ произносится" : "Ответ показывается уведомлением",
                () -> openSection("speech")));
        reply.addView(menuRow("Звук", audioSummary(), () -> openSection("sound")));

        LinearLayout system = group(page, "Система");
        system.addView(menuRow("Сервис", settings.autostart() ? "Запуск после загрузки включён" : "Запуск после загрузки выключен",
                () -> openSection("service")));
        system.addView(menuRow("Приложения по умолчанию", "Браузер, плеер, навигация и звонки",
                () -> startActivity(new Intent(this, AppDefaultsActivity.class))));
        system.addView(menuRow("Оформление", "Графитовые экраны и карточка виджета", () -> openSection("appearance")));

        LinearLayout data = group(page, "Данные");
        data.addView(menuRow("Резервная копия", "Настройки, скрипты, личные данные и привязки",
                () -> openSection("backup")));
    }

    private void showSection(String id) {
        if (!"speech".equals(id)) {
            stopSpeechProbe();
        }
        if ("wake".equals(id)) {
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
        } else if ("backup".equals(id)) {
            showBackup();
        } else {
            section = null;
            showMenu();
        }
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
        card.addView(toggle("Шумоподавление", settings.noiseSuppress(), settings::setNoiseSuppress));
        card.addView(toggle("Эхоподавление", settings.echoCancel(), settings::setEchoCancel));
        card.addView(button("Пересобрать словарь", v -> {
            reload();
            Toast.makeText(this, "Словарь пересобран", Toast.LENGTH_SHORT).show();
        }), top(10));
    }

    private void showSpeech() {
        stopSpeechProbe();
        LinearLayout page = page("Речь");
        LinearLayout card = card(page, "Ответ",
                "По умолчанию ответ команды показывается уведомлением. Речь включается этим переключателем.");
        card.addView(hint("Для речи нужен установленный системный движок синтеза. Если движка нет, его нужно установить."));
        TextView availability = hint("Проверка синтеза речи...");
        card.addView(availability);
        card.addView(toggle("Произносить ответ", settings.ttsEnabled(), settings::setTtsEnabled));
        card.addView(toggle("Короткие ответы", settings.shortReplies(), settings::setShortReplies));
        card.addView(label("Аудио канал"), top(12));
        int selected = settings.audioChannel() == 3 ? 1 : 0;
        card.addView(choice(new String[] {"Канал телефона", "Канал музыки"}, selected, index ->
                settings.setAudioChannel(index == 1 ? 3 : 1)), top(8));
        probeSpeech(availability);
    }

    private void probeSpeech(TextView availability) {
        final int generation = ++speechProbeGeneration;
        speechProbe = new TextToSpeech(this, status -> runOnUiThread(() -> {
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
        }));
    }

    private void stopSpeechProbe() {
        speechProbeGeneration++;
        if (speechProbe != null) {
            speechProbe.shutdown();
            speechProbe = null;
        }
    }

    private void showSound() {
        LinearLayout page = page("Звук");
        LinearLayout card = card(page, "Во время слушания",
                "Пока помощник слушает команду и отвечает, чужая музыка приглушается или ставится на паузу и возвращается после сессии.");
        card.addView(toggle("Сигнал начала", settings.earconsEnabled(), settings::setEarconsEnabled));
        card.addView(label("Другой звук во время слушания"), top(12));
        String mode = settings.otherAudioMode();
        int selected = SettingsStore.OTHER_AUDIO_PAUSE.equals(mode) ? 1
                : SettingsStore.OTHER_AUDIO_OFF.equals(mode) ? 2 : 0;
        card.addView(choice(new String[] {"Приглушать", "Ставить на паузу", "Не трогать"}, selected, index ->
                settings.setOtherAudioMode(index == 1
                        ? SettingsStore.OTHER_AUDIO_PAUSE
                        : index == 2 ? SettingsStore.OTHER_AUDIO_OFF : SettingsStore.OTHER_AUDIO_DUCK)), top(8));
        card.addView(hint(NotificationAccess.enabled(this)
                ? "Доступ к уведомлениям включён. Пауза музыки и команды плеера видят медиасессии."
                : "Доступ к уведомлениям выключен. Без него пауза чужой музыки и команды плеера не видят медиасессии."));
        card.addView(button("Открыть доступ к уведомлениям",
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))), top(10));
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

    private void showAppearance() {
        LinearLayout page = page("Оформление");
        card(page, "Экраны",
                "Экраны графитовые, под портрет 1440×1920, с нижним отступом под климатическую панель. Светлой темы нет. Карточка виджета берёт тему у Atlas Launcher. Размер текста карточки задаётся при добавлении виджета.");
        LinearLayout cloud = card(page, "Облако «Слушаю»",
                "Размер плавающего облака, когда карточка виджета не на экране. 100 — текущий размер.");
        cloud.addView(seek("Размер облака, %", settings.islandScalePercent(), 100, 200,
                settings::setIslandScalePercent));
    }

    private void showBackup() {
        LinearLayout page = page("Резервная копия");
        LinearLayout card = card(page, "Файл",
                "В копию входят настройки, скрипты, личные данные и привязки. Файл пишется в каталог приложения.");
        card.addView(button("Выгрузить копию", v -> exportBackup()), top(8));
        card.addView(button("Загрузить копию", v -> confirmImportSaved()), top(8));
        card.addView(button("Загрузить копию из файла", v -> pickBackup()), top(8));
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
        view.setText(label);
        view.setTextColor(Graphite.TEXT);
        view.setTextSize(15);
        view.setChecked(checked);
        view.setPadding(0, dp(10), 0, dp(4));
        view.setOnCheckedChangeListener((button, value) -> sink.set(value));
        return view;
    }

    private LinearLayout choice(String[] options, int selected, IntSink sink) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] segments = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView segment = Graphite.text(this, options[i], 14, Graphite.TEXT, false);
            segment.setGravity(Gravity.CENTER);
            segment.setMaxLines(1);
            segment.setPadding(dp(8), dp(11), dp(8), dp(11));
            segment.setClickable(true);
            paintSegment(segment, i == selected);
            segment.setOnClickListener(v -> {
                for (int j = 0; j < segments.length; j++) {
                    paintSegment(segments[j], j == index);
                }
                sink.set(index);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                params.leftMargin = dp(6);
            }
            row.addView(segment, params);
            segments[i] = segment;
        }
        return row;
    }

    private void paintSegment(TextView segment, boolean selected) {
        segment.setBackground(rounded(selected ? Graphite.ACCENT : Graphite.RAISED, 8));
        segment.setTextColor(selected ? ON_ACCENT : Graphite.TEXT);
    }

    private TextView button(String label, View.OnClickListener click) {
        TextView button = Graphite.text(this, label, 14, Graphite.TEXT, false);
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
        return "Музыка приглушается";
    }

    private void reload() {
        Intent intent = new Intent(this, AssistantService.class);
        intent.setAction(AssistantService.ACTION_RELOAD);
        try {
            startForegroundService(intent);
        } catch (RuntimeException ignored) {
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
        new AlertDialog.Builder(this)
                .setTitle("Загрузить копию")
                .setMessage("Текущие настройки, скрипты, личные данные и привязки будут заменены.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Загрузить", (dialog, which) -> importFile(file))
                .show();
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
        try (FileInputStream input = new FileInputStream(file)) {
            importText(readAll(input));
        } catch (Exception error) {
            Toast.makeText(this, "Копия не прочитана", Toast.LENGTH_SHORT).show();
        }
    }

    private void importUri(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                Toast.makeText(this, "Копия не прочитана", Toast.LENGTH_SHORT).show();
                return;
            }
            importText(readAll(input));
        } catch (Exception error) {
            Toast.makeText(this, "Копия не прочитана", Toast.LENGTH_SHORT).show();
        }
    }

    private void importText(String text) {
        try {
            JSONObject root = new JSONObject(text);
            if (!new UserLibrary(this).importAll(settings, root)) {
                Toast.makeText(this, "Это не копия GeelyVoiceAssistant", Toast.LENGTH_SHORT).show();
                return;
            }
            reload();
            VoiceWidgetProvider.refresh(this);
            Toast.makeText(this, "Копия загружена", Toast.LENGTH_SHORT).show();
            recreate();
        } catch (Exception error) {
            Toast.makeText(this, "Копия не прочитана", Toast.LENGTH_SHORT).show();
        }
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
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radiusDp));
        return background;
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
