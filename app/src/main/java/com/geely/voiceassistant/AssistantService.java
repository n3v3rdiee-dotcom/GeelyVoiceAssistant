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
import com.geely.voiceassistant.voice.SessionAudio;
import com.geely.voiceassistant.voice.Speaker;
import com.geely.voiceassistant.widget.VoiceWidgetProvider;
import java.util.List;

/** Foreground voice path: one microphone, wake phrase, listen session, then command text. */
public final class AssistantService extends Service {
    private static final String TAG = "GvaVoice";
    public static final String ACTION_LISTEN = "listen";
    public static final String ACTION_PHRASE = "phrase";
    public static final String ACTION_RELOAD = "reload";

    private final Handler main = new Handler(Looper.getMainLooper());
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

    public static boolean sessionLive() {
        return sessionLive;
    }
    private volatile boolean cancelSession;
    private volatile boolean debugSession;
    private long sessionDeadline;
    private String sessionHeard = "";
    private String lastWakeHeard = "";

    /**
     * Asks Android to start the microphone service.
     * A true result means the request was accepted, not that the microphone is recording.
     */
    public static boolean startIfAllowed(Context context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            VoiceRuntime.notePermissionMissing();
            return false;
        }
        try {
            context.startForegroundService(new Intent(context, AssistantService.class));
            VoiceRuntime.noteStartAccepted();
            return true;
        } catch (RuntimeException error) {
            Log.w(TAG, "voice service start blocked", error);
            VoiceRuntime.noteStartBlocked("Запуск службы отклонён");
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
        VoiceRuntime.noteCreated();
        try {
            startForeground(7, notification(getString(R.string.notification_idle)));
            VoiceRuntime.noteForeground();
        } catch (RuntimeException error) {
            Log.w(TAG, "microphone foreground start blocked", error);
            VoiceRuntime.noteForegroundBlocked("Передний план службы отклонён");
            stopSelf();
            return;
        }
        startWorker();
        VoiceWidgetProvider.refresh(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_LISTEN.equals(action) || Actions.LISTEN.equals(action)) {
            beginSession("button");
        } else if (ACTION_PHRASE.equals(action) && intent != null) {
            String phrase = intent.getStringExtra(Actions.EXTRA_PHRASE);
            beginSession("debug");
            final String spoken = phrase == null ? "" : phrase;
            new Thread(() -> finishWithText(spoken, spoken.trim().isEmpty()), "gva-debug-phrase").start();
        } else if (ACTION_RELOAD.equals(action)) {
            reloadEngine();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        cancelSession = true;
        sessionAudio.end();
        sessionLive = false;
        if (mic != null) {
            mic.close();
        }
        if (engine != null) {
            engine.stop();
        }
        speaker.stop();
        VoiceRuntime.noteStopped();
        VoiceWidgetProvider.setAssistantActive(this, false);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startWorker() {
        running = true;
        worker = new Thread(this::loop, "gva-mic");
        worker.start();
    }

    private void reloadEngine() {
        if (engine != null) {
            engine.stop();
        }
        engine = EngineFactory.create(this, settings);
        if (!engine.start()) {
            Log.w(TAG, engine.status());
            VoiceRuntime.noteEngine(false, engine.status());
        } else {
            List<String> phrases = router.vocabulary(settings.wakePhrase());
            engine.setVocabulary(phrases);
            engine.resetUtterance();
            VoiceRuntime.noteEngine(true, engine.status());
            Log.i(TAG, engine.status() + ", vocabulary=" + phrases.size());
        }
    }

    private void loop() {
        reloadEngine();
        short[] buffer = new short[1600];
        long nextDiagnostic = 0;
        while (running) {
            if (mic == null) {
                break;
            }
            if (!ensureMic()) {
                VoiceRuntime.noteRecording(false);
                sleep(400);
                continue;
            }
            if (mic.silenced(this)) {
                mic.reopenOnce(settings.noiseSuppress(), settings.echoCancel());
            }
            int read = mic.read(buffer);
            VoiceRuntime.noteRecording(mic.recording());
            if (read == android.media.AudioRecord.ERROR_DEAD_OBJECT || read < 0) {
                sleep(400);
                continue;
            }
            if (read == 0) {
                sleep(20);
                continue;
            }
            String heard = "";
            boolean wakeMatch = false;
            if (engine != null && engine.ready()) {
                if (session) {
                    if (!debugSession) {
                        followSession(buffer, read);
                    }
                } else if (settings.wakeEnabled() && !pausedWake()) {
                    engine.accept(buffer, read);
                    heard = engine.partial();
                    if (engine.endpoint()) {
                        String finished = engine.finishUtterance();
                        if (finished != null && !finished.trim().isEmpty()) {
                            heard = finished;
                        }
                    }
                    if (heard != null && !heard.trim().isEmpty() && !heard.equals(lastWakeHeard)) {
                        lastWakeHeard = heard;
                        Log.i(TAG, "wake heard: " + heard);
                    }
                    wakeMatch = PhraseSplit.containsPhrase(heard, settings.wakePhrase());
                    if (wakeMatch) {
                        engine.resetUtterance();
                        beginSession("wake");
                    } else if (engine.endpoint()) {
                        engine.resetUtterance();
                    }
                }
            }
            long now = System.currentTimeMillis();
            if (now >= nextDiagnostic) {
                nextDiagnostic = now + 1000;
                Log.i(TAG, mic.diagnostic(heard, wakeMatch));
            }
        }
    }

    private void followSession(short[] buffer, int read) {
        engine.accept(buffer, read);
        sessionHeard = engine.partial();
        boolean timedOut = System.currentTimeMillis() >= sessionDeadline;
        boolean ended = engine.endpoint() && sessionHeard != null && !sessionHeard.isEmpty();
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
        boolean timeout = text == null || text.trim().isEmpty();
        finishWithText(text, timeout);
    }

    private boolean pausedWake() {
        if (CabinMicPolicy.callActive(this)) {
            return true;
        }
        // A second assistant may keep its own recorder open. Pause only when our capture is actually silenced.
        if (mic != null && mic.silenced(this) && CabinMicPolicy.namedForeignRecorder(this)) {
            return true;
        }
        return settings.passengerPause() && car.passengerOccupied();
    }

    private boolean ensureMic() {
        return mic.open(settings.noiseSuppress(), settings.echoCancel()) || mic.reopenOnce(settings.noiseSuppress(), settings.echoCancel());
    }

    private synchronized void beginSession(String source) {
        if (session) {
            return;
        }
        session = true;
        sessionLive = true;
        cancelSession = false;
        debugSession = "debug".equals(source);
        sessionHeard = "";
        sessionDeadline = System.currentTimeMillis() + settings.listenTimeoutMs();
        Log.i(TAG, "session start source=" + source);
        sessionAudio.begin(settings);
        VoiceWidgetProvider.setAssistantActive(this, true);
        startForeground(7, notification(getString(R.string.notification_listen)));
        main.post(this::showIslandIfNeeded);
        if (engine != null) {
            engine.resetUtterance();
        }
        if (!debugSession) {
            new Thread(() -> Earcons.playStart(settings.earconsEnabled()), "gva-earcon").start();
        }
    }

    private void finishWithText(String text, boolean timeout) {
        String reply;
        if (timeout) {
            reply = "Не расслышал";
            Earcons.play(settings.earconsEnabled(), ToneGenerator.TONE_PROP_NACK);
        } else {
            Log.i(TAG, "heard: " + text);
            reply = router.executeChain(text);
            Earcons.play(settings.earconsEnabled(), ToneGenerator.TONE_PROP_ACK);
        }
        settings.setLastResult(reply);
        if (settings.ttsEnabled() && speaker.available()) {
            speaker.speakAndWait(reply);
        } else {
            showReplyNotification(reply);
        }
        endSession();
    }

    private void endSession() {
        sessionAudio.end();
        session = false;
        sessionLive = false;
        debugSession = false;
        VoiceWidgetProvider.setAssistantActive(this, false);
        sendBroadcast(new Intent(Actions.SESSION_STOP).setPackage(getPackageName()));
        startForeground(7, notification(getString(R.string.notification_idle)));
        if (engine != null) {
            engine.resetUtterance();
        }
        Log.i(TAG, "session end");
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
        Log.i(TAG, "reply notification: " + reply);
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
