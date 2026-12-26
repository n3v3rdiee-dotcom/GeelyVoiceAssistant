package com.geely.voiceassistant;

import com.geely.voiceassistant.Diagnostics.Event;
import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import com.geely.voiceassistant.car.CarAdapter;
import com.geely.voiceassistant.command.CommandRouter;
import com.geely.voiceassistant.speech.EngineFactory;
import com.geely.voiceassistant.speech.SpeechEngine;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.CabinMicPolicy;
import com.geely.voiceassistant.voice.Earcons;
import com.geely.voiceassistant.voice.MicCapture;
import com.geely.voiceassistant.voice.MicWatchdog;
import com.geely.voiceassistant.voice.PollGate;
import com.geely.voiceassistant.voice.WakeInput;
import com.geely.voiceassistant.voice.SessionAudio;
import com.geely.voiceassistant.voice.Speaker;
import com.geely.voiceassistant.voice.StopListen;
import com.geely.voiceassistant.voice.VoiceChain;
import com.geely.voiceassistant.voice.WakeTurn;
import com.geely.voiceassistant.voice.WavPcm;
import com.geely.voiceassistant.voice.WavWriter;
import java.io.File;
import java.io.InputStream;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
/** Foreground voice path: one microphone, wake phrase, listen session, then command text. */
public final class AssistantService extends Service {
    private static final String TAG = "GvaVoice";
    public static final String ACTION_WIDGET_LISTEN = "widget-listen";
    public static final String ACTION_LISTEN = "listen";
    public static final String ACTION_PHRASE = "phrase";
    public static final String ACTION_RELOAD = "reload";
    public static final String ACTION_DUMP = "dump";
    public static final String ACTION_LIVE_WAV = "live-wav";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable checkWake = () -> SystemHealth.afterWake(this);
    private final android.content.BroadcastReceiver screenReceiver = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            main.removeCallbacks(checkWake);
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) main.postDelayed(checkWake, 3000);
        }
    };
    private boolean observingScreen;
    private final Object queueLock = new Object();
    private SettingsStore settings;
    private UserLibrary library;
    private CarAdapter car;
    private CommandRouter router;
    private SessionAudio sessionAudio;
    private Speaker speaker;
    private SpeechEngine engine;
    private final EngineRetry engineRetry = new EngineRetry();
    private MicCapture mic;
    private long nextEffectsCheck;
    private final MicWatchdog watchdog = new MicWatchdog();
    private boolean awaitingSignal;
    static final String ACTION_BOOT = "boot";
    private volatile int automaticStartId;
    private int micStartFailures;
    private boolean promptOnStop;
    private static final CaptureWorker CAPTURE = new CaptureWorker();
    private java.util.concurrent.Future<?> worker;
    private static volatile boolean sessionLive;
    private volatile boolean running;
    private final SessionFinish.Turn turn = new SessionFinish.Turn();
    private volatile boolean session;

    private final ListenToggle toggle = new ListenToggle();
    private boolean pendingReload;
    private boolean pendingDump;
    private String pendingPhrase;
    private String[] pendingLiveWav;
    private short[] liveWav;
    private int liveWavAt;

    public static boolean sessionLive() {
        return sessionLive;
    }

    private volatile boolean debugSession;
    private Usage usage;
    private long sessionDeadline;
    private boolean retryAfterUnknown;
    private boolean wakePreview;
    private boolean micFailureLogged;
    private boolean clipping;
    private String lastWakeHeard = "";
    private AssistantState.Snapshot lastPublished;
    private final Runnable refreshWidget = () -> VoiceWidgetProvider.refresh(this);
    private final PollGate cabinPoll = new PollGate(500);
    private final WakeInput wakeInput = new WakeInput();
    private Event lastWakeStatus;
    private boolean cachedCall;
    private boolean cachedSilenced;
    private boolean cachedNamedRecorder;
    private boolean cachedPassenger;

    /**
     * Asks Android to start the microphone service.
     * A true result means the request was accepted, not that the microphone is recording.
     */
    public static boolean startIfAllowed(Context context) {
        return startIfAllowed(context, null);
    }

    public static void setAssistantEnabled(Context context, boolean enabled) {
        new SettingsStore(context).setAssistantEnabled(enabled);
        if (enabled) {
            startIfAllowed(context);
        } else {
            BootReceiver.clearPrompt(context);
            context.stopService(new Intent(context, AssistantService.class));
        }
        VoiceWidgetProvider.refresh(context);
    }

    static boolean startIfAllowed(Context context, String action) {
        if (!new SettingsStore(context).assistantEnabled()) {
            VoiceWidgetProvider.refresh(context);
            return false;
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            AssistantState.notePermissionMissing();
            VoiceWidgetProvider.refresh(context);
            return false;
        }
        try {
            context.startForegroundService(new Intent(context, AssistantService.class).setAction(action));
            AssistantState.noteStartAccepted();
            VoiceWidgetProvider.refresh(context);
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "voice service start blocked", error);
            AssistantState.noteStartBlocked("Запуск службы отклонён");
            VoiceWidgetProvider.refresh(context);
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        settings = new SettingsStore(this);
        usage = new Usage(this);
        if (!settings.assistantEnabled()) {
            stopSelf();
            return;
        }
        library = new UserLibrary(this);
        car = new CarAdapter(this);
        car.connectRadio();
        SystemHealth.activeCar = car;
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenReceiver, filter);
        observingScreen = true;
        sessionAudio = new SessionAudio(this, car);
        SystemHealth.activeAudio = sessionAudio;
        router = new CommandRouter(this, settings, library, car,
                () -> !running || toggle.cancelled(), sessionAudio);
        speaker = new Speaker();
        speaker.start(this);
        mic = new MicCapture();
        AssistantState.noteCreated();
        try {
            enterForeground(getString(R.string.notification_idle));
            AssistantState.noteForeground();
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone foreground start blocked", error);
            AssistantState.noteForegroundBlocked("Передний план службы отклонён");
            publishStatus();
            stopSelf();
            return;
        }
        // START_STICKY can recreate the service after a runtime permission revocation.
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            AssistantState.notePermissionMissing();
            promptOnStop = true;
            stopSelf();
            return;
        }
        publishStatus();
        startWorker();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!settings.assistantEnabled()) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        String action = intent == null ? null : intent.getAction();
        if (!running) {
            promptOnStop |= ACTION_BOOT.equals(action) || intent == null || ACTION_WIDGET_LISTEN.equals(action);
            return START_NOT_STICKY;
        }
        automaticStartId = ACTION_BOOT.equals(action) || intent == null ? startId : 0;
        if (ACTION_WIDGET_LISTEN.equals(action)) {
            BootReceiver.clearPrompt(this);
            toggle.press(true);
        } else if (ACTION_LISTEN.equals(action) || Actions.LISTEN.equals(action)) {
            toggle.press(false);
        } else if (ACTION_PHRASE.equals(action) && BuildConfig.DEBUG && intent != null) {
            String phrase = intent.getStringExtra(Actions.EXTRA_PHRASE);
            queuePhrase(phrase == null ? "" : phrase);
        } else if (ACTION_RELOAD.equals(action)) {
            queueReload();
        } else if (ACTION_DUMP.equals(action) && BuildConfig.DEBUG) {
            queueDump();
        } else if (ACTION_LIVE_WAV.equals(action) && BuildConfig.DEBUG && intent != null) {
            queueLiveWav(intent.getStringArrayExtra("wavs"));
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (observingScreen) unregisterReceiver(screenReceiver);
        main.removeCallbacks(checkWake);
        main.removeCallbacks(refreshWidget);
        if (SystemHealth.activeAudio == sessionAudio) SystemHealth.activeAudio = null;
        if (sessionAudio != null) sessionAudio.closePreview();
        if (SystemHealth.activeCar == car) SystemHealth.activeCar = null;
        // The worker owns AudioRecord for its entire lifetime, including teardown.
        if (worker != null) worker.cancel(true);
        AssistantState.noteStopped();
        VoiceWidgetProvider.refresh(this);
        if (car != null) car.disconnectRadio();
        if (speaker != null) {
            speaker.stop();
        }
        if (promptOnStop) {
            BootReceiver.prompt(this);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startWorker() {
        running = true;
        worker = CAPTURE.start(this::loop);
    }

    private void queuePhrase(String phrase) {
        synchronized (queueLock) {
            pendingPhrase = phrase;
        }
    }

    private void queueReload() {
        synchronized (queueLock) {
            pendingReload = true;
        }
    }

    private void queueDump() {
        synchronized (queueLock) {
            pendingDump = true;
        }
    }

    private void queueLiveWav(String[] wavs) {
        synchronized (queueLock) {
            pendingLiveWav = wavs;
        }
    }

    private void drainQueue() {
        boolean reload;
        boolean dump;
        String phrase;
        String[] liveWavs;
        synchronized (queueLock) {
            reload = pendingReload;
            pendingReload = false;
            dump = pendingDump;
            pendingDump = false;
            phrase = pendingPhrase;
            pendingPhrase = null;
            liveWavs = pendingLiveWav;
            pendingLiveWav = null;
        }
        if (reload) {
            endSessionIfActive();
            reloadEngine();
        }
        if (dump) {
            dumpLiveMic();
        }
        if (liveWavs != null) {
            loadLiveWav(liveWavs);
        }
        if (session && toggle.cancelled()) {
            Diagnostics.record(Event.CANCELLED);
            endSession();
        }
        beginSession("button");
        if (phrase != null) {
            applyDebugPhrase(phrase);
        }
    }

    private void applyDebugPhrase(String phrase) {
        String text = phrase == null ? "" : phrase.trim();
        if (session) {
            finishWithText(text, text.isEmpty());
            return;
        }
        WakeTurn turn = WakeTurn.of(text, settings.wakePhrase());
        if (turn.matched) {
            if (turn.suffix.isEmpty()) {
                beginSession("wake");
            } else {
                beginSession("wake");
                finishWithText(turn.suffix, false);
            }
            return;
        }
        beginSession("debug");
        finishWithText(text, text.isEmpty());
    }

    private void reloadEngine() {
        // Explicit reloads bypass the delay. Only automatic retries are throttled.
        boolean started = false;
        try {
            clearWakeTail();
            if (engine != null) engine.stop();
            engine = EngineFactory.create(this);
            started = engine.start();
        } finally {
            if (started) engineRetry.ready();
            else engineRetry.failed(SystemClock.elapsedRealtime());
        }
        if (!started) {
            Log.w(TAG, engine.status());
            AssistantState.noteEngine(false, engine.status());
            VoiceChain.noteModel(false, engine.status());
        } else {
            // SherpaEngine.start() already created a fresh recognition stream.
            AssistantState.noteEngine(true, engine.status());
            VoiceChain.noteModel(true, engine.status());
            Log.i(TAG, engine.status());
        }
        publishStatus();
    }

    private void loop() {
        if (!running) return;
        AssistantState.noteWorker(true);
        VoiceChain.noteWorker(true);
        try {
            recoverEngine();
            short[] buffer = new short[1600];
            long nextDiagnostic = 0;
            while (running) {
                try {
                    nextDiagnostic = step(buffer, nextDiagnostic);
                } catch (RuntimeException error) {
                    Diagnostics.record(Event.WORKER_ERROR);
                    Log.w(TAG, "voice step failed", error);
                    endSessionIfActive();
                    AssistantState.noteError("Сбой голосового шага, служба продолжает работу");
                    VoiceChain.noteModel(engine != null && engine.ready(),
                            engine == null ? "движок не создан" : engine.status());
                    recoverEngine();
                    publishStatus();
                    sleep(400);
                }
            }
        } finally {
            try {
                endSessionIfActive();
            } catch (RuntimeException failure) {
                Diagnostics.record(Event.SESSION_ERROR);
                Log.w(TAG, "Session teardown failed", failure);
            }
            clearWakeTail();
            if (mic != null) {
                mic.close();
            }
            if (engine != null) {
                engine.stop();
                engine = null;
            }
            if (BuildConfig.DEBUG) DiagnosticClip.cancel();
            VoiceChain.noteWorker(false);
            if (running) {
                AssistantState.noteWorker(false);
                publishStatus();
            }
        }
    }

    private void endSessionIfActive() {
        if (session) {
            endSession();
        }
    }

    private long step(short[] buffer, long nextDiagnostic) {
        drainQueue();
        if (BuildConfig.DEBUG && (session || liveWav != null)) DiagnosticClip.cancel();
        int read;
        boolean injected = liveWav != null;
        boolean wakeEnabled = settings.wakeEnabled();
        if (injected) {
            read = nextLiveWav(buffer);
            VoiceChain.noteMic(true, read, 3, mic == null ? 0 : mic.rms(), mic == null ? 0 : mic.peak(), "",
                    com.geely.voiceassistant.voice.PcmStats.of(buffer, read));
            // Play the debug WAV at microphone speed so wake and command timing can be measured.
            if (read > 0) {
                sleep(Math.max(1, read * 1000 / 16000));
            }
        } else {
            if (mic == null) {
                endSessionIfActive();
                reportMicFailure("Микрофон не создан");
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
            if (!ensureMic()) {
                watchdog.reset();
                endSessionIfActive();
                discardInterruptedWake();
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    main.post(() -> {
                        if (running && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                                != PackageManager.PERMISSION_GRANTED) {
                            promptOnStop = true;
                            stopSelf();
                        }
                    });
                }
                int bootId = automaticStartId;
                if (bootId != 0 && android.os.Build.VERSION.SDK_INT >= 30 && ++micStartFailures >= 3) {
                    // A visible activity may have restarted us while the recorder was opening.
                    main.post(() -> {
                        if (running && automaticStartId == bootId && stopSelfResult(bootId)) {
                            promptOnStop = true;
                            running = false;
                        }
                    });
                }
                String reason = mic.failureReason();
                reportMicFailure(reason.isEmpty() ? "Микрофон не пишет" : reason);
                publishMic();
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
            refreshCabinPoll();
            if (cachedSilenced && !session && !cachedCall && !cachedNamedRecorder) {
                mic.reopenOnce(settings.noiseMode(), settings.echoMode());
            }
            long now = SystemClock.elapsedRealtime();
            if (cachedCall || cachedNamedRecorder || cachedSilenced) {
                mic.checkAfterInterruption();
            } else if (!session && now >= nextEffectsCheck) {
                nextEffectsCheck = now + 1500;
                mic.updateEffects(settings.noiseMode(), settings.echoMode());
            }
            boolean sample = BuildConfig.DEBUG && DiagnosticClip.active();
            read = mic.read(buffer);
            if (sample) {
                discardInterruptedWake();
                if (!running || cachedCall || cachedNamedRecorder || cachedSilenced || cachedPassenger || read < 0) {
                    DiagnosticClip.cancel();
                } else if (read > 0) {
                    DiagnosticClip.accept(getNoBackupFilesDir(), buffer, read);
                }
                if (read >= 0) return nextDiagnostic;
            }
            if (!running) return nextDiagnostic;
            publishMic();
            if (recoverStalledMic(read, wakeEnabled)) return nextDiagnostic;
            if (read < 0) {
                endSessionIfActive();
                discardInterruptedWake();
                reportMicFailure(mic.failureReason());
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
        }
        boolean recording = mic.recording();
        if (recording && read > 0) {
            if (!injected) {
                boolean saturated = mic.stats().clipped >= Math.max(1, read / 100);
                if (saturated && !clipping) Diagnostics.record(Event.MIC_CLIPPED);
                clipping = saturated;
            }
            micFailureLogged = false;
            micStartFailures = 0;
            automaticStartId = 0;
        }
        AssistantState.noteRecording(recording);
        publishStatus();
        if (wakePreview && (SystemClock.elapsedRealtime() >= sessionDeadline
                || !wakeEnabled || pausedWake())) {
            endSession();
            return nextDiagnostic;
        }
        if (read == 0) {
            if (session && SystemClock.elapsedRealtime() >= sessionDeadline) {
                finishWithText("", true);
            }
            sleep(20);
            return nextDiagnostic;
        }
        String heard = "";
        boolean wakeMatch = false;
        boolean endpoint = false;
        if (engine != null && engine.ready()) {
            if (session && !wakePreview) {
                if (!debugSession) {
                    followSession(buffer, read);
                }
            } else if (wakePreview || (wakeEnabled && !pausedWake())) {
                if (injected ? wakeInput.accept(engine, buffer, read)
                        : wakeInput.accept(engine, buffer, read, mic.peak())) {
                    heard = engine.partial();
                    endpoint = engine.endpoint();
                    VoiceChain.noteDecode(heard, endpoint);
                    if (endpoint) {
                        heard = engine.finishReviewed(settings.wakePhrase());
                        VoiceChain.noteFinal(heard);
                    }
                    if (heard != null && !heard.trim().isEmpty() && !heard.equals(lastWakeHeard)) {
                        lastWakeHeard = heard;
                        if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                            Log.i(TAG, "wake heard: " + heard);
                        }
                    }
                    WakeTurn turn = wakeInput.match(heard, settings.wakePhrase());
                    wakeMatch = turn.matched;
                    VoiceChain.noteWake(wakeMatch);
                    if (endpoint) {
                        wakeInput.finish(wakeMatch);
                        lastWakeHeard = "";
                    }
                    if (endpoint && engine.lastRejection() != SpeechEngine.Rejection.NONE) {
                        // A wake rejection is only produced after a confirmed greeting with a suffix.
                        SpeechEngine.Rejection reason = engine.lastRejection();
                        handleWake(new WakeTurn(true, ""), true);
                        finishWithText("", false, reason);
                    } else {
                        handleWake(turn, endpoint);
                    }
                }
            } else if (wakeInput.hasAudio()) {
                discardInterruptedWake();
            }
        } else {
            endSessionIfActive();
            recoverEngine();
        }
        long now = SystemClock.elapsedRealtime();
        if (BuildConfig.DEBUG && now >= nextDiagnostic) {
            nextDiagnostic = now + 1000;
            if (mic != null) {
                Log.i(TAG, mic.diagnostic(SpeechLog.partial(BuildConfig.DEBUG, heard), wakeMatch));
            }
        }
        return nextDiagnostic;
    }

    private void recoverEngine() {
        try {
            if ((engine == null || !engine.ready()) && engineRetry.due(SystemClock.elapsedRealtime())) {
                reloadEngine();
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "speech engine reload failed", error);
            AssistantState.noteEngine(false, "Распознавание не перезапустилось");
            VoiceChain.noteModel(false, "Распознавание не перезапустилось");
        }
    }

    private void publishMic() {
        if (mic == null) {
            VoiceChain.noteMic(false, 0, 0, 0, 0, "Микрофон не создан");
            return;
        }
        VoiceChain.noteMic(
                mic.recording(),
                mic.lastRead(),
                mic.recordingState(),
                mic.rms(),
                mic.peak(),
                mic.failureReason(),
                mic.stats());
    }

    private void discardInterruptedWake() {
        if (wakeInput.hasAudio()) {
            clearWakeTail();
            VoiceChain.noteWake(false);
            if (engine != null) {
                engine.resetUtterance();
            }
        }
    }

    private void clearWakeTail() {
        wakeInput.clear();
        lastWakeHeard = "";
    }

    private void handleWake(WakeTurn turn, boolean endpoint) {
        switch (turn.decide(endpoint, wakePreview)) {
            case PREVIEW:
                // Keep the original stream: it may already contain the first command verb.
                beginSession("wake", true);
                break;
            case CANCEL:
                Diagnostics.record(Event.WAKE_REJECTED);
                endSession();
                break;
            case LISTEN:
            case COMMAND:
                Diagnostics.record(Event.WAKE_CONFIRMED);
                if (wakePreview) {
                    wakePreview = false;
                    usage.confirmed(true);
                    sessionAudio.extend();
                    sessionDeadline = SystemClock.elapsedRealtime() + settings.listenTimeoutMs();
                } else {
                    beginSession("wake");
                }
                if (!turn.suffix.isEmpty()) {
                    finishWithText(turn.suffix, false);
                }
                break;
            case WAIT:
                break;
        }
    }

    private int nextLiveWav(short[] buffer) {
        if (liveWav == null || liveWavAt >= liveWav.length) {
            liveWav = null;
            liveWavAt = 0;
            return 0;
        }
        int count = Math.min(buffer.length, liveWav.length - liveWavAt);
        System.arraycopy(liveWav, liveWavAt, buffer, 0, count);
        liveWavAt += count;
        if (liveWavAt >= liveWav.length) {
            liveWav = null;
            liveWavAt = 0;
        }
        return count;
    }

    private void loadLiveWav(String[] names) {
        if (names == null || names.length == 0) {
            return;
        }
        try {
            int gap = 24000;
            int total = gap;
            short[][] parts = new short[names.length][];
            for (int i = 0; i < names.length; i++) {
                try (InputStream input = getAssets().open(names[i])) {
                    parts[i] = WavPcm.read(input).samples;
                    total += parts[i].length + gap;
                }
            }
            short[] joined = new short[total];
            int at = gap;
            for (short[] part : parts) {
                System.arraycopy(part, 0, joined, at, part.length);
                at += part.length + gap;
            }
            // Keep microphone samples from the previous utterance out of the WAV test.
            endSessionIfActive();
            if (engine != null) {
                engine.resetUtterance();
            }
            clearWakeTail();
            liveWav = joined;
            liveWavAt = 0;
            Log.i(TAG, "live wav queued samples=" + joined.length);
        } catch (Exception error) {
            Log.w(TAG, "live wav failed", error);
        }
    }

    private void dumpLiveMic() {
        if (mic == null) {
            return;
        }
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) {
                dir = getFilesDir();
            }
            File wav = new File(dir, "live-mic.wav");
            WavWriter.write(wav, mic.recentPcm());
            Log.i(TAG, "live mic dump samples=" + mic.recentPcm().length);
        } catch (Exception error) {
            Log.w(TAG, "live mic dump failed", error);
        }
    }

    private void followSession(short[] buffer, int read) {
        engine.accept(buffer, read);
        String sessionHeard = engine.partial();
        boolean endpoint = engine.endpoint();
        VoiceChain.noteDecode(sessionHeard, endpoint);
        boolean timedOut = SystemClock.elapsedRealtime() >= sessionDeadline;
        boolean ended = endpoint && sessionHeard != null && !sessionHeard.isEmpty();
        if (!timedOut && !ended) {
            return;
        }
        int delay = settings.resultDelayMs();
        if (delay > 0) {
            long until = SystemClock.elapsedRealtime() + delay;
            while (running && !toggle.cancelled()) {
                long remaining = until - SystemClock.elapsedRealtime();
                if (remaining <= 0) {
                    break;
                }
                sleep(Math.min(remaining, 40));
            }
            if (!running || toggle.cancelled()) {
                endSession();
                return;
            }
        }
        String text = engine.finishReviewed(null);
        VoiceChain.noteFinal(text);
        boolean timeout = text == null || text.trim().isEmpty();
        finishWithText(text, timeout, engine.lastRejection());
    }

    private boolean pausedWake() {
        refreshCabinPoll();
        if (cachedCall) {
            return true;
        }
        if (cachedNamedRecorder) {
            return true;
        }
        return cachedPassenger;
    }

    private void refreshCabinPoll() {
        if (!cabinPoll.due(SystemClock.elapsedRealtime())) {
            return;
        }
        cachedCall = CabinMicPolicy.callActive(this);
        var recordings = CabinMicPolicy.recordings(this);
        cachedSilenced = mic != null && mic.silenced(recordings);
        cachedNamedRecorder = CabinMicPolicy.namedForeignRecorder(this, recordings);
        cachedPassenger = settings.passengerPause() && car.passengerOccupied();
        if (Diagnostics.enabled()) {
            Event status = cachedCall ? Event.WAKE_PAUSED_CALL
                    : cachedNamedRecorder ? Event.WAKE_PAUSED_RECORDER
                    : cachedPassenger ? Event.WAKE_PAUSED_PASSENGER
                    : cachedSilenced ? Event.MIC_SILENCED : Event.WAKE_AVAILABLE;
            if (status != lastWakeStatus) Diagnostics.record(status);
            lastWakeStatus = status;
        } else {
            lastWakeStatus = null;
        }
    }

    private boolean recoverStalledMic(int read, boolean wakeEnabled) {
        if (awaitingSignal && read > 0 && mic.peak() > 0) {
            awaitingSignal = false;
            usage.recovery(true);
            Diagnostics.record(Event.MIC_SIGNAL_RETURNED);
            Log.i(TAG, "microphone signal returned");
        }
        boolean idle = running && !session && !cachedSilenced && !cachedCall && !cachedNamedRecorder
                && !cachedPassenger && wakeEnabled;
        MicWatchdog.Reason reason = watchdog.observe(SystemClock.elapsedRealtime(), read, mic.peak(), idle);
        if (reason == MicWatchdog.Reason.NONE) return false;

        // Respect hardware mute and Android's microphone privacy controls.
        android.media.AudioManager audio = getSystemService(android.media.AudioManager.class);
        if (audio == null || audio.isMicrophoneMute() || CabinMicPolicy.callActive(this)) return false;
        var recordings = CabinMicPolicy.recordings(this);
        if (mic.silenced(recordings) || CabinMicPolicy.namedForeignRecorder(this, recordings)) return false;
        Diagnostics.record(reason == MicWatchdog.Reason.ZERO_PCM ? Event.MIC_ZERO_PCM : Event.MIC_EMPTY_READS);
        Log.w(TAG, "reopening idle microphone: " + reason);
        awaitingSignal = true;
        usage.recovery(false);
        // Only the capture worker touches the recorder. The next iteration opens it
        // through ensureMic(), preserving the normal permission and retry handling.
        mic.close();
        discardInterruptedWake();
        return true;
    }

    private void reportMicFailure(String reason) {
        if (!micFailureLogged) Diagnostics.record(Event.MIC_ERROR);
        micFailureLogged = true;
        AssistantState.noteMicFailure(reason);
    }

    private boolean ensureMic() {
        return mic.recording() || mic.open(settings.noiseMode(), settings.echoMode());
    }

    private void enterForeground(String text) {
        Notification posted = notification(text);
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(7, posted, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(7, posted);
        }
    }

    private void beginSession(String source) {
        beginSession(source, false);
    }

    private void beginSession(String source, boolean preview) {
        if (!running || !toggle.begin("button".equals(source))) {
            return;
        }
        Diagnostics.beginSession();
        usage.begin();
        retryAfterUnknown = false;
        wakePreview = preview;
        if (!preview) clearWakeTail();
        turn.open();
        session = true;
        sessionLive = true;
        debugSession = "debug".equals(source);
        sessionDeadline = SystemClock.elapsedRealtime() + settings.listenTimeoutMs();
        if (preview) Diagnostics.record(Event.WAKE_PREVIEW);
        else if (debugSession) Diagnostics.record(Event.DEBUG_START);
        else if ("button".equals(source)) Diagnostics.record(Event.BUTTON_START);
        Log.i(TAG, "session start source=" + source);
        try {
            sessionAudio.begin(settings);
            AssistantState.noteListening(true);
            publishStatus();
            enterForeground(getString(R.string.notification_listen));
            main.post(() -> {
                CommandPopup.clear();
                VoiceWidgetProvider.clearReply(this);
                showIslandIfNeeded();
            });
            usage.ready("wake".equals(source), preview);
            if (!preview && engine != null) {
                engine.resetUtterance();
            }
            if (BuildConfig.DEBUG && "wake".equals(source)) {
                Log.i(TAG, "wake feedback ready preview=" + preview);
            }
            if (!debugSession) {
                Earcons.playCue(settings, SettingsStore.Cue.START, false);
            }
        } catch (RuntimeException error) {
            Diagnostics.record(Event.SESSION_ERROR);
            Log.w(TAG, "session start failed", error);
            endSession();
        }
    }

    private void finishWithText(String text, boolean timeout) {
        finishWithText(text, timeout, SpeechEngine.Rejection.NONE);
    }

    private void finishWithText(String text, boolean timeout, SpeechEngine.Rejection reason) {
        if (!session || !turn.claim()) return;
        final boolean[] keep = {false};
        try {
            SessionFinish.run(
                    () -> {
                        if (running && !toggle.cancelled()) {
                            try {
                                keep[0] = handleCommand(text, timeout, reason);
                            } catch (RuntimeException error) {
                                // Capture the failure before SessionFinish closes the trace.
                                Diagnostics.record(Event.COMMAND_ERROR);
                                throw error;
                            }
                        }
                    },
                    () -> {
                        if (!keep[0] || !running || toggle.cancelled()) {
                            endSession();
                        } else {
                            turn.open();
                        }
                    });
        } catch (RuntimeException error) {
            Log.w(TAG, "command handling failed", error);
        }
    }

    private boolean handleCommand(String text, boolean timeout, SpeechEngine.Rejection reason) {
        if (com.geely.voiceassistant.store.BackupImport.applying()) return false;
        sessionAudio.extend();
        long received = SystemClock.elapsedRealtime();
        UsageData.Result result = UsageData.Result.TIMEOUT;
        long routeMs = 0;
        String reply;
        boolean keepSession = false;
        if (reason == SpeechEngine.Rejection.CANCELLED) {
            Diagnostics.record(Event.CANCELLED);
            settings.setLastResult("");
            return false;
        } else if (reason != SpeechEngine.Rejection.NONE) {
            boolean conflict = reason == SpeechEngine.Rejection.CONFLICT;
            Diagnostics.record(conflict ? Event.ASR_CONFLICT : Event.ASR_UNVERIFIED);
            reply = conflict ? "Неоднозначная команда. Повторите" : "Не удалось проверить команду. Повторите";
            result = UsageData.Result.UNKNOWN;
            keepSession = true;
            debugSession = false;
        } else if (timeout) {
            Diagnostics.record(Event.TIMEOUT);
            reply = "Не расслышал";
        } else if (StopListen.matches(text)) {
            if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                Log.i(TAG, "heard: " + text);
            }
            Diagnostics.record(Event.CANCELLED);
            Log.i(TAG, "listen stop");
            settings.setLastResult("");
            return false;
        } else {
            if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                Log.i(TAG, "heard: " + text);
            }
            long routeStart = SystemClock.elapsedRealtime();
            CommandRouter.ChainOutcome outcome = router.execute(text);
            routeMs = SystemClock.elapsedRealtime() - routeStart;
            if (!running || toggle.cancelled()) {
                return false;
            }
            reply = outcome.reply;
            result = !outcome.recognized ? UsageData.Result.UNKNOWN
                    : outcome.successful ? UsageData.Result.OK : UsageData.Result.FAILED;
            if (!outcome.recognized) {
                keepSession = true;
                debugSession = false;
                if (engine != null) {
                    engine.resetUtterance();
                }
            }
        }
        usage.finish(text, reply, result, received, routeMs);
        // Keep accepting commands, but do not let noise repeat the error cue or
        // extend the retry window indefinitely while music stays attenuated.
        if (ReplyDisplay.silentRetry(result, retryAfterUnknown)) {
            if (keepSession) usage.nextTurn();
            return keepSession && SystemClock.elapsedRealtime() < sessionDeadline;
        }
        int replyMode = ReplyDisplay.mode(settings.replyMode());
        if (replyMode == ReplyDisplay.AUTO && running && !toggle.cancelled()) {
            showVisualReply(reply, result);
        }
        settings.setLastResult(reply);
        boolean speak = settings.ttsEnabled() && settings.soundGain() > 0;
        boolean spoken = speak && speaker.speakAndWait(reply, () -> !running || toggle.cancelled());
        if (speak && speaker.acceptedSpeech() && mic != null && running) mic.discardSpokenReply();
        if (speak && !toggle.cancelled()) {
            Diagnostics.record(spoken ? Event.TTS_SPOKEN : Event.TTS_FAILED);
        }
        if (ReplyDisplay.notification(replyMode, spoken) && running && !toggle.cancelled()) {
            Diagnostics.record(Event.NOTIFICATION_REPLY);
            showReplyNotification(reply, result);
        }
        // One cue for the final outcome of the whole chain, after any spoken response.
        SettingsStore.Cue cue = resultCue(result);
        if (cue != null && running && !toggle.cancelled()) {
            Earcons.playCue(settings, cue, false);
        }
        if (keepSession) {
            sessionAudio.extend();
            retryAfterUnknown = true;
            usage.nextTurn();
            sessionDeadline = SystemClock.elapsedRealtime() + settings.listenTimeoutMs();
        }
        return keepSession;
    }

    static SettingsStore.Cue resultCue(UsageData.Result result) {
        return switch (result) {
            case OK -> SettingsStore.Cue.SUCCESS;
            case FAILED, UNKNOWN -> SettingsStore.Cue.FAILURE;
            case TIMEOUT -> null;
        };
    }

    private void endSession() {
        try {
            toggle.end();
            if (wakePreview) clearWakeTail();
            wakePreview = false;
            session = false;
            sessionLive = false;
            debugSession = false;
            AssistantState.noteListening(false);
            // publishStatus below already updates the widget. Only the listening
            // activity needs this stop signal, including when it is above a projection.
            main.post(() -> sendBroadcast(new Intent(Actions.SESSION_STOP)
                    .setPackage(getPackageName()).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)));
            if (running) {
                enterForeground(getString(R.string.notification_idle));
            }
            if (engine != null) {
                engine.resetUtterance();
            }
            Log.i(TAG, "session end");
        } catch (RuntimeException error) {
            Log.w(TAG, "session end failed", error);
        } finally {
            if (sessionAudio != null) {
                sessionAudio.end();
            }
            Diagnostics.record(Event.SESSION_END);
            publishStatus();
        }
    }

    private void publishStatus() {
        AssistantState.Snapshot snapshot = AssistantState.snapshot();
        if (snapshot == lastPublished || snapshot.sameWidgetStatus(lastPublished)) return;
        lastPublished = snapshot;
        // Keep RemoteViews rendering away from the microphone loop and serialize
        // it with the main-thread reply and expiry callbacks.
        main.removeCallbacks(refreshWidget);
        main.post(refreshWidget);
    }

    private void showIslandIfNeeded() {
        if (!running || !toggle.showIsland() || VoiceWidgetProvider.suppressListeningCloud(this)) {
            return;
        }
        Intent island = new Intent(this, ListeningActivity.class);
        island.setAction(Actions.SHOW_ISLAND);
        island.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(island);
        } catch (RuntimeException error) {
            Log.w(TAG, "island start blocked", error);
        }
    }

    private void showVisualReply(String reply, UsageData.Result result) {
        String text = reply == null ? "" : reply.trim();
        if (text.isEmpty()) return;
        main.post(() -> {
            if (!running || ReplyDisplay.mode(settings.replyMode()) != ReplyDisplay.AUTO) return;
            boolean success = result == UsageData.Result.OK;
            int icon = ReplyDisplay.icon(result);
            boolean widget = ReplyDisplay.widget(usage.enabled("widgetReply"),
                    com.geely.voiceassistant.widget.VoiceWidgetVisibility.widgetOnScreen());
            CommandPopup.clear();
            if (widget) {
                VoiceWidgetProvider.showReply(this, UsageData.clip(text), success, icon);
            } else {
                VoiceWidgetProvider.clearReply(this);
                CommandPopup.showStarting(this, text, settings, success, icon);
            }
            String target = widget ? "reply widget" : "reply cloud";
            Log.i(TAG, target + (SpeechLog.includeText(BuildConfig.DEBUG) ? ": " + text : " posted"));
        });
    }

    private void showReplyNotification(String reply, UsageData.Result result) {
        boolean success = result == UsageData.Result.OK;
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        // The previous reply channel plays the system notification sound when listening ends.
        if (manager.getNotificationChannel("voice-reply") != null) {
            manager.deleteNotificationChannel("voice-reply");
        }
        if (manager.getNotificationChannel("voice-reply-quiet") == null) {
            NotificationChannel channel = new NotificationChannel(
                    "voice-reply-quiet", getString(R.string.notification_reply_channel),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setSound(null, null);
            channel.enableVibration(false);
            manager.createNotificationChannel(channel);
        }
        PendingIntent open = PendingIntent.getActivity(
                this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, "voice-reply-quiet")
                .setContentTitle(getString(R.string.app_name))
                .setContentText(reply)
                .setStyle(new Notification.BigTextStyle().bigText(reply))
                .setSmallIcon(ReplyDisplay.icon(result))
                .setContentIntent(open)
                .setAutoCancel(true);
        int seconds = settings.responseSeconds();
        if (seconds > 0) builder.setTimeoutAfter(seconds * 1000L);
        if (settings.colorResults()) builder.setColor(CommandPopup.color(success));
        manager.notify(8, builder.build());
        if (SpeechLog.includeText(BuildConfig.DEBUG)) {
            Log.i(TAG, "reply notification: " + reply);
        } else {
            Log.i(TAG, "reply notification posted");
        }
    }

    private Notification notification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager.getNotificationChannel("voice") != null) {
            manager.deleteNotificationChannel("voice");
        }
        if (manager.getNotificationChannel("voice-quiet") == null) {
            NotificationChannel channel = new NotificationChannel(
                    "voice-quiet", getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setSound(null, null);
            channel.enableVibration(false);
            manager.createNotificationChannel(channel);
        }
        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "voice-quiet")
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
