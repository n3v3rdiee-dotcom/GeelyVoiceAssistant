package com.geely.voiceassistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public final class SettingsActivity extends Activity {
    private static final int REQUEST_BACKUP = 21;
    private static final String BACKUP_NAME = "geely-voice-assistant-backup.json";
    private SettingsStore settings;
    private boolean notificationAccess;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        notificationAccess = NotificationAccess.enabled(this);
        LinearLayout page = Graphite.page(this, "Настройки");
        page.addView(Graphite.button(this, "Назад", v -> finish()));

        LinearLayout wake = Graphite.card(this);
        wake.addView(Graphite.text(this, "Активация", 20, Graphite.TEXT, true));
        wake.addView(Graphite.toggle(this, "Слушать фразу активации", settings.wakeEnabled(), (b, checked) -> {
            settings.setWakeEnabled(checked);
            sendBroadcast(new Intent(Actions.WAKE_CHANGED).setPackage(getPackageName()));
            VoiceWidgetProvider.refresh(this);
        }));
        EditText phrase = new EditText(this);
        phrase.setText(settings.wakePhrase());
        phrase.setTextColor(Graphite.TEXT);
        phrase.setHint("Фраза активации");
        phrase.setHintTextColor(Graphite.MUTED);
        wake.addView(phrase);
        wake.addView(Graphite.button(this, "Сохранить фразу", v -> {
            settings.setWakePhrase(phrase.getText().toString());
            VoiceWidgetProvider.refresh(this);
            reload();
        }));
        wake.addView(Graphite.toggle(this, "Пауза, если занято пассажирское сиденье", settings.passengerPause(),
                (b, checked) -> settings.setPassengerPause(checked)));
        page.addView(wake);

        LinearLayout speech = Graphite.card(this);
        speech.addView(Graphite.text(this, "Речь", 20, Graphite.TEXT, true));
        speech.addView(Graphite.toggle(this, "Произносить ответ", settings.ttsEnabled(),
                (b, checked) -> settings.setTtsEnabled(checked)));
        speech.addView(Graphite.text(this,
                "По умолчанию ответ команды показывается уведомлением. Речь включается этим переключателем.",
                13, Graphite.MUTED, false));
        speech.addView(Graphite.toggle(this, "Короткие ответы", settings.shortReplies(),
                (b, checked) -> settings.setShortReplies(checked)));
        page.addView(speech);

        LinearLayout sound = Graphite.card(this);
        sound.addView(Graphite.text(this, "Звук", 20, Graphite.TEXT, true));
        sound.addView(Graphite.toggle(this, "Сигналы начала и конца", settings.earconsEnabled(),
                (b, checked) -> settings.setEarconsEnabled(checked)));
        sound.addView(Graphite.text(this, "Другой звук во время слушания", 16, Graphite.TEXT, false));
        Spinner audio = new Spinner(this);
        ArrayAdapter<String> audioAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[] {"Приглушать", "Ставить на паузу", "Не трогать"});
        audio.setAdapter(audioAdapter);
        String mode = settings.otherAudioMode();
        audio.setSelection(SettingsStore.OTHER_AUDIO_PAUSE.equals(mode) ? 1 : SettingsStore.OTHER_AUDIO_OFF.equals(mode) ? 2 : 0);
        audio.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                settings.setOtherAudioMode(position == 1
                        ? SettingsStore.OTHER_AUDIO_PAUSE
                        : position == 2 ? SettingsStore.OTHER_AUDIO_OFF : SettingsStore.OTHER_AUDIO_DUCK);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        sound.addView(audio);
        sound.addView(Graphite.text(this,
                "Пока помощник слушает команду и отвечает, чужая музыка приглушается или ставится на паузу и возвращается после сессии.",
                13, Graphite.MUTED, false));
        sound.addView(Graphite.text(this,
                NotificationAccess.enabled(this)
                        ? "Доступ к уведомлениям включён. Пауза музыки и команды плеера видят медиасессии."
                        : "Доступ к уведомлениям выключен. Без него пауза чужой музыки и команды плеера не видят медиасессии.",
                13, Graphite.MUTED, false));
        sound.addView(Graphite.button(this, "Открыть доступ к уведомлениям",
                v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        page.addView(sound);

        LinearLayout appearance = Graphite.card(this);
        appearance.addView(Graphite.text(this, "Оформление", 20, Graphite.TEXT, true));
        appearance.addView(Graphite.text(this,
                "Экраны графитовые, под портрет 1440×1920, с нижним отступом под климатическую панель. Светлой темы нет. Карточка виджета берёт тему у Atlas Launcher. Размер текста карточки задаётся при добавлении виджета.",
                14, Graphite.MUTED, false));
        page.addView(appearance);

        LinearLayout recognition = Graphite.card(this);
        recognition.addView(Graphite.text(this, "Распознавание", 20, Graphite.TEXT, true));
        Spinner engine = new Spinner(this);
        engine.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[] {"sherpa-onnx", "Vosk"}));
        engine.setSelection(SettingsStore.ENGINE_VOSK.equals(settings.speechEngine()) ? 1 : 0);
        engine.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view, int position, long id) {
                settings.setSpeechEngine(position == 1 ? SettingsStore.ENGINE_VOSK : SettingsStore.ENGINE_SHERPA);
                reload();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        recognition.addView(engine);
        recognition.addView(seek("Таймаут слушания, мс", settings.listenTimeoutMs(), 3000, 20000, settings::setListenTimeoutMs));
        recognition.addView(seek("Задержка итога, мс", settings.resultDelayMs(), 0, 2000, settings::setResultDelayMs));
        recognition.addView(seek("Пауза между командами, мс", settings.commandGapMs(), 0, 3000, settings::setCommandGapMs));
        recognition.addView(Graphite.toggle(this, "Шумоподавление", settings.noiseSuppress(),
                (b, checked) -> settings.setNoiseSuppress(checked)));
        recognition.addView(Graphite.toggle(this, "Эхоподавление", settings.echoCancel(),
                (b, checked) -> settings.setEchoCancel(checked)));
        recognition.addView(Graphite.button(this, "Пересобрать словарь", v -> {
            reload();
            Toast.makeText(this, "Словарь пересобран", Toast.LENGTH_SHORT).show();
        }));
        page.addView(recognition);

        LinearLayout service = Graphite.card(this);
        service.addView(Graphite.text(this, "Сервис", 20, Graphite.TEXT, true));
        service.addView(Graphite.toggle(this, "Запускать после загрузки", settings.autostart(),
                (b, checked) -> settings.setAutostart(checked)));
        service.addView(Graphite.button(this, "Приложения по умолчанию",
                v -> startActivity(new Intent(this, AppDefaultsActivity.class))));
        page.addView(service);

        LinearLayout backup = Graphite.card(this);
        backup.addView(Graphite.text(this, "Резервная копия", 20, Graphite.TEXT, true));
        backup.addView(Graphite.text(this,
                "В копию входят настройки, скрипты, личные данные и привязки. Файл пишется в каталог приложения.",
                13, Graphite.MUTED, false));
        backup.addView(Graphite.button(this, "Выгрузить копию", v -> exportBackup()));
        backup.addView(Graphite.button(this, "Загрузить копию", v -> confirmImportSaved()));
        backup.addView(Graphite.button(this, "Загрузить копию из файла", v -> pickBackup()));
        page.addView(backup);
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
                caption.setText(label + ": " + next);
                if (fromUser) {
                    sink.set(next);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        box.addView(caption);
        box.addView(bar);
        return box;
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
            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write(backup.toString(2).getBytes(StandardCharsets.UTF_8));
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
            output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }

    private interface IntSink {
        void set(int value);
    }
}
