package com.geely.voiceassistant;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.geely.voiceassistant.speech.WavProof;
import com.geely.voiceassistant.ui.Graphite;
import com.geely.voiceassistant.voice.VoiceChain;

/** Separate mic and recognition check. It does not open a second microphone. */
public final class MicAsrDiagnosticActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refresh;
    private TextView chain;
    private TextView proof;
    private boolean proving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout page = Graphite.page(this, "Диагностика микрофона");
        page.addView(Graphite.button(this, "Назад", v -> finish()));
        chain = Graphite.text(this, "", 16, Graphite.TEXT, false);
        page.addView(chain);
        proof = Graphite.text(this, "", 16, Graphite.MUTED, false);
        page.addView(proof);
        if (BuildConfig.DEBUG) {
            page.addView(Graphite.button(this, "Проверить WAV без микрофона", v -> runProof()));
        }
        if (getIntent() != null && getIntent().getBooleanExtra("wav", false) && BuildConfig.DEBUG) {
            runProof();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onPause() {
        main.removeCallbacks(refresh);
        super.onPause();
    }

    private void refresh() {
        VoiceChain.Snapshot snapshot = VoiceChain.snapshot();
        AssistantState.Snapshot state = AssistantState.snapshot();
        StringBuilder text = new StringBuilder();
        text.append(state.screenLine(true, "привет джилли")).append('\n');
        text.append("поток: ").append(snapshot.workerAlive ? "работает" : "остановлен").append('\n');
        text.append("модель: ").append(snapshot.modelLoaded ? "загружена" : "не загружена").append('\n');
        text.append("движок: ").append(snapshot.engineStatus).append('\n');
        text.append("микрофон: ").append(snapshot.micOpen ? "пишет" : "не пишет").append('\n');
        text.append("чтение: ").append(snapshot.lastRead).append('\n');
        text.append("состояние записи: ").append(snapshot.recordingState).append('\n');
        text.append("rms: ").append(snapshot.rms).append(" пик: ").append(snapshot.peak).append('\n');
        if (!snapshot.micFailure.isEmpty()) {
            text.append("ошибка микрофона: ").append(snapshot.micFailure).append('\n');
        }
        text.append("буферов распознавания: ").append(snapshot.decodeBuffers).append('\n');
        text.append("конец фразы: ").append(snapshot.endpointSeen ? "был" : "ещё не было").append('\n');
        text.append("итог: ").append(snapshot.finalSeen ? "был" : "ещё не было").append('\n');
        if (SpeechLog.includeText(BuildConfig.DEBUG)) {
            text.append("частичный текст: ").append(snapshot.partial).append('\n');
            text.append("итоговый текст: ").append(snapshot.lastFinal);
        } else {
            text.append("текст распознавания в этой сборке скрыт");
        }
        chain.setText(text.toString());
        main.removeCallbacks(refresh);
        main.postDelayed(refresh, 500);
    }

    private void runProof() {
        if (proving) {
            return;
        }
        proving = true;
        proof.setText("Проверяю WAV…");
        new Thread(() -> {
            String report;
            try {
                WavProof.PhraseResult[] results = WavProof.recognizeSequence(
                        getAssets(),
                        "diag/privet-dzhilli.wav",
                        "diag/kakaya-temperatura.wav");
                report = line("привет джилли", results[0]) + "\n" + line("какая температура", results[1]);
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
