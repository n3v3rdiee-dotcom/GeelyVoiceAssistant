package com.geely.voiceassistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.geely.voiceassistant.speech.WavProof;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.voice.VoiceChain;
import com.geely.voiceassistant.voice.WavPcm;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Separate mic and recognition check. It does not open a second microphone. */
public final class MicAsrDiagnosticActivity extends Activity {
    private static final String[] WAV_FILES = {
            "diag/privet-dzhilli.wav",
            "diag/kakaya-temperatura.wav",
            "diag/vklyuchi-konditsioner.wav",
            "diag/vyklyuchi-konditsioner.wav",
            "diag/uvelich-gromkost.wav",
            "diag/otkroy-navigatsiyu.wav"
    };
    private static final String[] WAV_EXPECTED = {
            "привет джилли",
            "какая температура",
            "включи кондиционер",
            "выключи кондиционер",
            "увеличь громкость",
            "открой навигацию"
    };

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refresh;
    private TextView chain;
    private TextView clipStatus;
    private TextView proof;
    private boolean proving;
    private SettingsStore settings;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        settings = new SettingsStore(this);
        LinearLayout page = Graphite.page(this, "Диагностика микрофона");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        if (BuildConfig.DEBUG) {
            clipStatus = Graphite.text(this, "", 14, Graphite.MUTED, false);
            page.addView(Graphite.button(this, "Записать 12 с в WAV / отменить", v -> {
                if (DiagnosticClip.active()) {
                    DiagnosticClip.cancel();
                } else {
                    new android.app.AlertDialog.Builder(this)
                            .setTitle("Запись микрофона")
                            .setMessage("Оставайтесь на этом экране. Команды из записи не выполняются. "
                                    + "WAV останется в приватной папке приложения до удаления.")
                            .setPositiveButton("Записать", (dialog, which) -> DiagnosticClip.start())
                            .setNegativeButton("Отмена", null).show();
                }
            }));
            page.addView(clipStatus);
        }
        chain = Graphite.text(this, "", 16, Graphite.TEXT, false);
        page.addView(chain);
        proof = Graphite.text(this, "", 16, Graphite.MUTED, false);
        page.addView(proof);
        if (BuildConfig.DEBUG) {
            page.addView(Graphite.button(this, "Проверить WAV без микрофона", v -> runProof()));
            page.addView(Graphite.button(this, "Распознать последние секунды микрофона", v -> runLiveDump()));
        }
        if (getIntent() != null && BuildConfig.DEBUG) {
            if (getIntent().getBooleanExtra("wav", false)) {
                runProof();
            }
            if (getIntent().getBooleanExtra("live", false)) {
                main.postDelayed(this::runLiveDump, 1200);
            }
            if (getIntent().getBooleanExtra("chain", false)) {
                runLiveChain(false);
            }
            if (getIntent().getBooleanExtra("combined", false)) {
                runLiveChain(true);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onPause() {
        if (BuildConfig.DEBUG) DiagnosticClip.cancel();
        main.removeCallbacks(refresh);
        super.onPause();
    }

    private void refresh() {
        if (BuildConfig.DEBUG) clipStatus.setText(DiagnosticClip.status());
        VoiceChain.Snapshot snapshot = VoiceChain.snapshot();
        AssistantState.Snapshot state = AssistantState.snapshot();
        StringBuilder text = new StringBuilder();
        text.append(state.screenLine(settings.wakeEnabled(), settings.wakePhrase())).append('\n');
        text.append("поток: ").append(snapshot.workerAlive ? "работает" : "остановлен").append('\n');
        text.append("модель: ").append(snapshot.modelLoaded ? "загружена" : "не загружена").append('\n');
        text.append("движок: ").append(snapshot.engineStatus).append('\n');
        text.append("микрофон: ").append(snapshot.micOpen ? "пишет" : "не пишет").append('\n');
        text.append("чтение: ").append(snapshot.lastRead).append('\n');
        text.append("состояние записи: ").append(snapshot.recordingState).append('\n');
        text.append("в движок: ").append(snapshot.fedToEngine ? "да" : "нет").append('\n');
        text.append("совпадение фразы: ").append(snapshot.wakeMatch ? "да" : "нет").append('\n');
        text.append("rms: ").append(snapshot.rms).append(" пик: ").append(snapshot.peak).append('\n');
        text.append("сэмплы: min ").append(snapshot.sampleMin)
                .append(" max ").append(snapshot.sampleMax)
                .append(" mean ").append(snapshot.sampleMean)
                .append(" клип ").append(snapshot.clipped)
                .append(" нули ").append(snapshot.zeroCross).append('\n');
        if (!snapshot.micFailure.isEmpty()) {
            text.append("ошибка микрофона: ").append(snapshot.micFailure).append('\n');
        }
        text.append("буферов распознавания: ").append(snapshot.decodeBuffers).append('\n');
        text.append("конец фразы: ").append(snapshot.endpointSeen ? "был" : "ещё не было").append('\n');
        text.append("итог: ").append(snapshot.finalSeen ? "был" : "ещё не было").append('\n');
        if (SpeechLog.includeText(BuildConfig.DEBUG)) {
            text.append("частичный текст: ").append(snapshot.partial).append('\n');
            text.append("итоговый текст: ").append(snapshot.lastFinal).append('\n');
            text.append("дамп микрофона: ").append(snapshot.liveDumpText);
        } else {
            text.append("текст распознавания в этой сборке скрыт");
        }
        chain.setText(text.toString());
        writeReport(text.toString() + "\n" + proof.getText());
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, 500);
    }

    private void runProof() {
        if (proving) {
            return;
        }
        proving = true;
        proof.setText(R.string.checking_wav);
        new Thread(() -> {
            String report;
            try {
                WavProof.PhraseResult[] results = WavProof.recognizeSequence(getAssets(), WAV_FILES);
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < results.length; i++) {
                    if (i > 0) {
                        lines.append('\n');
                    }
                    lines.append(line(WAV_EXPECTED[i], results[i]));
                }
                report = lines.toString();
            } catch (Exception error) {
                report = "WAV не проверен: " + error.getMessage();
            }
            String shown = report;
            main.post(() -> {
                proof.setText(shown);
                proving = false;
            });
        }, "gva-wav-proof").start();
    }

    private void runLiveDump() {
        if (proving) {
            main.postDelayed(this::runLiveDump, 800);
            return;
        }
        proving = true;
        proof.setText("Снимаю живой микрофон…");
        try {
            startForegroundService(new Intent(this, AssistantService.class).setAction(AssistantService.ACTION_DUMP));
        } catch (RuntimeException error) {
            proof.setText(getString(R.string.dump_failed, error.getMessage()));
            proving = false;
            return;
        }
        new Thread(() -> {
            String report;
            try {
                Thread.sleep(700);
                File wav = new File(dumpDir(), "live-mic.wav");
                short[] samples;
                try (FileInputStream input = new FileInputStream(wav)) {
                    samples = WavPcm.read(input).samples;
                }
                WavProof.PhraseResult result = WavProof.recognizeSamples(getAssets(), samples);
                String text = SpeechLog.includeText(BuildConfig.DEBUG) ? result.text : "";
                report = "дамп микрофона: сэмплов=" + samples.length
                        + " модель=" + (result.modelLoaded ? "да" : "нет")
                        + " decode=" + (result.decoded ? "да" : "нет")
                        + " endpoint=" + (result.endpoint ? "да" : "нет")
                        + (text.isEmpty() ? " текст=" : " текст=" + text);
                VoiceChain.noteLiveDump(text.isEmpty() ? "(пусто)" : text);
            } catch (Exception error) {
                report = "дамп микрофона не разобран: " + error.getMessage();
                VoiceChain.noteLiveDump("");
            }
            String shown = report;
            main.post(() -> {
                String previous = proof.getText() == null ? "" : proof.getText().toString();
                if (previous.startsWith("Проверяю WAV") || previous.contains("модель=")) {
                    proof.append("\n");
                    proof.append(shown);
                } else {
                    proof.setText(shown);
                }
                proving = false;
            });
        }, "gva-live-dump").start();
    }

    private void runLiveChain(boolean combined) {
        try {
            Intent intent = new Intent(this, AssistantService.class).setAction(AssistantService.ACTION_LIVE_WAV);
            if (combined) {
                intent.putExtra("wavs", new String[] {"diag/privet-i-konditsioner.wav"});
            } else {
                intent.putExtra("wavs", new String[] {
                        "diag/privet-dzhilli.wav",
                        "diag/vklyuchi-konditsioner.wav"
                });
            }
            startForegroundService(intent);
        } catch (RuntimeException error) {
            proof.setText(getString(R.string.chain_failed, error.getMessage()));
        }
    }

    private File dumpDir() {
        File dir = getExternalFilesDir(null);
        return dir == null ? getFilesDir() : dir;
    }

    private void writeReport(String text) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        try {
            File file = new File(dumpDir(), "diag-report.txt");
            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write(text.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    private static String line(String expected, WavProof.PhraseResult result) {
        String text = SpeechLog.includeText(BuildConfig.DEBUG) ? result.text : "";
        boolean heard = WavProof.heard(result.text, expected);
        return expected
                + ": модель=" + (result.modelLoaded ? "да" : "нет")
                + " decode=" + (result.decoded ? "да" : "нет")
                + " endpoint=" + (result.endpoint ? "да" : "нет")
                + " совпало=" + (heard ? "да" : "нет")
                + (text.isEmpty() ? "" : " текст=" + text);
    }
}
