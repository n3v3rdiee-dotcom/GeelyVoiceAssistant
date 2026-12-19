package com.geely.voiceassistant;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.ToneGenerator;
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
import com.geely.voiceassistant.voice.PhraseSplit;
import com.geely.voiceassistant.voice.PollGate;
import com.geely.voiceassistant.voice.SessionAudio;
import com.geely.voiceassistant.voice.Speaker;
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
    public static final String ACTION_LISTEN = "listen";
    public static final String ACTION_PHRASE = "phrase";
    public static final String ACTION_RELOAD = "reload";
    public static final String ACTION_DUMP = "dump";
    public static final String ACTION_LIVE_WAV = "live-wav";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object queueLock = new Object();
    private SettingsStore settings;
    private UserLibrary library;
    private CarAdapter car;
    private CommandRouter router;
    private SessionAudio sessionAudio;
    private Speaker speaker;
    private SpeechEngine engine;
    private MicCapture mic;
    private Thread worker;
    private static volatile boolean sessionLive;
    private volatile boolean running;
    private volatile boolean session;

    private boolean pendingListen;
    private boolean pendingReload;
    private boolean pendingDump;
    private String pendingPhrase;
    private String[] pendingLiveWav;
    private short[] liveWav;
    private int liveWavAt;

    public static boolean sessionLive() {
        return sessionLive;
    }

    private volatile boolean cancelSession;
    private volatile boolean debugSession;
    private long sessionDeadline;
    private String sessionHeard = "";
    private String lastWakeHeard = "";
    private String lastPublished = "";
    private String cachedWakeRaw = "";
    private String cachedWakeNormalized = "";
    private final PollGate cabinPoll = new PollGate(500);
    private boolean cachedCall;
    private boolean cachedSilenced;
    private boolean cachedNamedRecorder;
    private boolean cachedPassenger;

    /**
     * Asks Android to start the microphone service.
     * A true result means the request was accepted, not that the microphone is recording.
     */
    public static boolean startIfAllowed(Context context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            AssistantState.notePermissionMissing();
            VoiceWidgetProvider.refresh(context);
            return false;
        }
        try {
            context.startForegroundService(new Intent(context, AssistantService.class));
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
        library = new UserLibrary(this);
        car = new CarAdapter(this);
        router = new CommandRouter(this, settings, library, car);
        sessionAudio = new SessionAudio(this);
        speaker = new Speaker();
        speaker.start(this);
        mic = new MicCapture();
        AssistantState.noteCreated();
        try {
            startForeground(7, notification(getString(R.string.notification_idle)));
            AssistantState.noteForeground();
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone foreground start blocked", error);
            AssistantState.noteForegroundBlocked("Передний план службы отклонён");
            publishStatus();
            stopSelf();
            return;
        }
        publishStatus();
        startWorker();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_LISTEN.equals(action) || Actions.LISTEN.equals(action)) {
            queueListen();
        } else if (ACTION_PHRASE.equals(action) && intent != null) {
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
        cancelSession = true;
        Thread current = worker;
        if (current != null) {
            current.interrupt();
            try {
                current.join(2500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        if (current != null && current.isAlive()) {
            Log.w(TAG, "voice worker still running at destroy");
        } else {
            if (sessionAudio != null) {
                sessionAudio.end();
            }
            if (mic != null) {
                mic.close();
            }
            AssistantState.noteStopped();
            VoiceWidgetProvider.refresh(this);
        }
        speaker.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startWorker() {
        running = true;
        AssistantState.noteWorker(true);
        VoiceChain.noteWorker(true);
        worker = new Thread(this::loop, "gva-mic");
        worker.start();
    }

    private void queueListen() {
        synchronized (queueLock) {
            pendingListen = true;
        }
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
        boolean listen;
        boolean dump;
        String phrase;
        String[] liveWavs;
        synchronized (queueLock) {
            reload = pendingReload;
            pendingReload = false;
            listen = pendingListen;
            pendingListen = false;
            dump = pendingDump;
            pendingDump = false;
            phrase = pendingPhrase;
            pendingPhrase = null;
            liveWavs = pendingLiveWav;
            pendingLiveWav = null;
        }
        if (reload) {
            reloadEngine();
        }
        if (dump) {
            dumpLiveMic();
        }
        if (liveWavs != null) {
            loadLiveWav(liveWavs);
        }
        if (listen) {
            beginSession("button");
        }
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
        if (engine != null) {
            engine.stop();
        }
        engine = EngineFactory.create(this);
        if (!engine.start()) {
            Log.w(TAG, engine.status());
            AssistantState.noteEngine(false, engine.status());
            VoiceChain.noteModel(false, engine.status());
        } else {
            engine.resetUtterance();
            AssistantState.noteEngine(true, engine.status());
            VoiceChain.noteModel(true, engine.status());
            Log.i(TAG, engine.status());
        }
        publishStatus();
    }

    private void loop() {
        try {
            reloadEngine();
            short[] buffer = new short[1600];
            long nextDiagnostic = 0;
            while (running) {
                try {
                    nextDiagnostic = step(buffer, nextDiagnostic);
                } catch (RuntimeException error) {
                    Log.w(TAG, "voice step failed", error);
                    AssistantState.noteError("Сбой голосового шага, служба продолжает работу");
                    VoiceChain.noteModel(engine != null && engine.ready(),
                            engine == null ? "движок не создан" : engine.status());
                    recoverEngine();
                    publishStatus();
                    sleep(400);
                }
            }
        } finally {
            if (session) {
                endSession();
            }
            if (mic != null) {
                mic.close();
            }
            if (engine != null) {
                engine.stop();
                engine = null;
            }
            VoiceChain.noteWorker(false);
            VoiceChain.noteMic(false, 0, 0, 0, 0, "");
            if (running) {
                AssistantState.noteWorker(false);
                publishStatus();
            }
        }
    }

    private long step(short[] buffer, long nextDiagnostic) {
        drainQueue();
        int read;
        if (liveWav != null) {
            read = nextLiveWav(buffer);
            VoiceChain.noteMic(true, read, 3, mic == null ? 0 : mic.rms(), mic == null ? 0 : mic.peak(), "",
                    com.geely.voiceassistant.voice.PcmStats.of(buffer, read));
        } else {
            if (mic == null) {
                AssistantState.noteMicFailure("Микрофон не создан");
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
            if (!ensureMic()) {
                String reason = mic.failureReason();
                AssistantState.noteMicFailure(reason.isEmpty() ? "Микрофон не пишет" : reason);
                publishMic();
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
            refreshCabinPoll();
            if (cachedSilenced) {
                mic.reopenOnce(settings.noiseSuppress(), settings.echoCancel());
            }
            read = mic.read(buffer);
            publishMic();
            if (read < 0) {
                AssistantState.noteMicFailure(mic.failureReason());
                publishStatus();
                sleep(400);
                return nextDiagnostic;
            }
        }
        AssistantState.noteRecording(mic.recording());
        publishStatus();
        if (read == 0) {
            sleep(20);
            return nextDiagnostic;
        }
        String heard = "";
        boolean wakeMatch = false;
        boolean endpoint = false;
        if (engine != null && engine.ready()) {
            if (session) {
                if (!debugSession) {
                    followSession(buffer, read);
                }
            } else if (settings.wakeEnabled() && !pausedWake()) {
                engine.accept(buffer, read);
                heard = engine.partial();
                endpoint = engine.endpoint();
                VoiceChain.noteDecode(heard, endpoint);
                if (endpoint) {
                    String finished = engine.finishUtterance();
                    if (finished != null && !finished.trim().isEmpty()) {
                        heard = finished;
                    }
                    VoiceChain.noteFinal(heard);
                }
                if (heard != null && !heard.trim().isEmpty() && !heard.equals(lastWakeHeard)) {
                    lastWakeHeard = heard;
                    if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                        Log.i(TAG, "wake heard: " + heard);
                    }
                }
                WakeTurn turn = WakeTurn.of(heard, settings.wakePhrase());
                wakeMatch = turn.matched;
                VoiceChain.noteWake(wakeMatch);
                if (wakeMatch && endpoint) {
                    takeWake(turn);
                } else if (endpoint) {
                    engine.resetUtterance();
                }
            }
        } else if (engine == null || !engine.ready()) {
            recoverEngine();
        }
        long now = SystemClock.elapsedRealtime();
        if (now >= nextDiagnostic) {
            nextDiagnostic = now + 1000;
            if (mic != null) {
                Log.i(TAG, mic.diagnostic(SpeechLog.partial(BuildConfig.DEBUG, heard), wakeMatch));
            }
        }
        return nextDiagnostic;
    }

    private void recoverEngine() {
        try {
            if (engine == null || !engine.ready()) {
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

    private void takeWake(WakeTurn turn) {
        String suffix = turn.suffix;
        if (engine != null) {
            engine.resetUtterance();
        }
        beginSession("wake");
        if (!suffix.isEmpty()) {
            finishWithText(suffix, false);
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
        sessionHeard = engine.partial();
        boolean endpoint = engine.endpoint();
        VoiceChain.noteDecode(sessionHeard, endpoint);
        boolean timedOut = SystemClock.elapsedRealtime() >= sessionDeadline;
        boolean ended = endpoint && sessionHeard != null && !sessionHeard.isEmpty();
        if (!timedOut && !ended && !cancelSession) {
            return;
        }
        if (settings.resultDelayMs() > 0) {
            sleep(settings.resultDelayMs());
        }
        String text = engine.finishUtterance();
        if (text == null || text.trim().isEmpty()) {
            text = sessionHeard;
        }
        VoiceChain.noteFinal(text);
        boolean timeout = text == null || text.trim().isEmpty();
        finishWithText(text, timeout);
    }

    private boolean pausedWake() {
        refreshCabinPoll();
        if (cachedCall) {
            return true;
        }
        // A second assistant may keep its own recorder open. Pause only when our capture is actually silenced.
        if (cachedSilenced && cachedNamedRecorder) {
            return true;
        }
        return cachedPassenger;
    }

    private void refreshCabinPoll() {
        if (!cabinPoll.due(SystemClock.elapsedRealtime())) {
            return;
        }
        cachedCall = CabinMicPolicy.callActive(this);
        cachedSilenced = mic != null && mic.silenced(this);
        cachedNamedRecorder = cachedSilenced && CabinMicPolicy.namedForeignRecorder(this);
        cachedPassenger = settings.passengerPause() && car.passengerOccupied();
    }

    private String normalizedWakePhrase() {
        String raw = settings.wakePhrase();
        if (!raw.equals(cachedWakeRaw)) {
            cachedWakeRaw = raw;
            cachedWakeNormalized = PhraseSplit.normalize(raw);
        }
        return cachedWakeNormalized;
    }

    private boolean ensureMic() {
        return mic.open(settings.noiseSuppress(), settings.echoCancel());
    }

    private void beginSession(String source) {
        if (session) {
            return;
        }
        session = true;
        sessionLive = true;
        cancelSession = false;
        debugSession = "debug".equals(source);
        sessionHeard = "";
        sessionDeadline = SystemClock.elapsedRealtime() + settings.listenTimeoutMs();
        Log.i(TAG, "session start source=" + source);
        try {
            sessionAudio.begin(settings);
            AssistantState.noteListening(true);
            publishStatus();
            startForeground(7, notification(getString(R.string.notification_listen)));
            main.post(this::showIslandIfNeeded);
            if (engine != null) {
                engine.resetUtterance();
            }
            if (!debugSession) {
                new Thread(() -> Earcons.playStart(settings.earconsEnabled()), "gva-earcon").start();
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "session start failed", error);
            endSession();
        }
    }

    private void finishWithText(String text, boolean timeout) {
        final boolean[] keep = {false};
        try {
            SessionFinish.run(
                    () -> keep[0] = handleCommand(text, timeout),
                    () -> {
                        if (!keep[0]) {
                            endSession();
                        }
                    });
        } catch (RuntimeException error) {
            Log.w(TAG, "command handling failed", error);
        }
    }

    private boolean handleCommand(String text, boolean timeout) {
        String reply;
        boolean keepSession = false;
        if (timeout) {
            reply = "Не расслышал";
            Earcons.play(settings.earconsEnabled(), ToneGenerator.TONE_PROP_NACK);
        } else {
            if (SpeechLog.includeText(BuildConfig.DEBUG)) {
                Log.i(TAG, "heard: " + text);
            }
            CommandRouter.ChainOutcome outcome = router.execute(text);
            reply = outcome.reply;
            if (!outcome.recognized) {
                keepSession = true;
                debugSession = false;
                sessionDeadline = SystemClock.elapsedRealtime() + settings.listenTimeoutMs();
                if (engine != null) {
                    engine.resetUtterance();
                }
                Earcons.play(settings.earconsEnabled(), ToneGenerator.TONE_PROP_NACK);
            } else {
                Earcons.play(settings.earconsEnabled(), ToneGenerator.TONE_PROP_ACK);
            }
        }
        settings.setLastResult(reply);
        if (settings.ttsEnabled() && speaker.available()) {
            speaker.speakAndWait(reply);
        } else {
            showReplyNotification(reply);
        }
        return keepSession;
    }

    private void endSession() {
        try {
            session = false;
            sessionLive = false;
            debugSession = false;
            AssistantState.noteListening(false);
            sendBroadcast(new Intent(Actions.SESSION_STOP).setPackage(getPackageName()));
            startForeground(7, notification(getString(R.string.notification_idle)));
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
            publishStatus();
        }
    }

    private void publishStatus() {
        AssistantState.Snapshot snapshot = AssistantState.snapshot();
        String key = snapshot.listening + "|" + snapshot.recording + "|" + snapshot.engineReady
                + "|" + snapshot.error + "|" + snapshot.detail;
        if (key.equals(lastPublished)) {
            return;
        }
        lastPublished = key;
        VoiceWidgetProvider.refresh(this);
    }

    private void showIslandIfNeeded() {
        if (VoiceWidgetProvider.isOnHome(this)) {
            return;
        }
        Intent island = new Intent(this, ListeningActivity.class);
        island.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(island);
        } catch (RuntimeException error) {
            Log.w(TAG, "island start blocked", error);
        }
    }

    private void showReplyNotification(String reply) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        if (manager.getNotificationChannel("voice-reply") == null) {
            manager.createNotificationChannel(new NotificationChannel(
                    "voice-reply", getString(R.string.notification_reply_channel), NotificationManager.IMPORTANCE_DEFAULT));
        }
        PendingIntent open = PendingIntent.getActivity(
                this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification posted = new Notification.Builder(this, "voice-reply")
                .setContentTitle(getString(R.string.app_name))
                .setContentText(reply)
                .setStyle(new Notification.BigTextStyle().bigText(reply))
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        manager.notify(8, posted);
        if (SpeechLog.includeText(BuildConfig.DEBUG)) {
            Log.i(TAG, "reply notification: " + reply);
        } else {
            Log.i(TAG, "reply notification posted");
        }
    }

    private Notification notification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager.getNotificationChannel("voice") == null) {
            manager.createNotificationChannel(new NotificationChannel(
                    "voice", getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "voice")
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
