package com.geely.voiceassistant.command;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import com.geely.voiceassistant.MediaListenerService;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.Arrays;
import java.util.List;
import com.geely.voiceassistant.voice.SessionAudio;

public final class PlayerModule implements CommandModule {
    private final Context context;
    private final SettingsStore settings;

    private final SessionAudio sound;

    public PlayerModule(Context context, SettingsStore settings, SessionAudio sound) {
        this.sound = sound;
        this.context = context.getApplicationContext();
        this.settings = settings;
    }

    @Override public String id() { return "player"; }
    @Override public String title() { return "Плеер"; }
    @Override public String description() { return "Пауза, треки и громкость"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (text.equals("открой плеер") || text.equals("открой музыку")) {
            String preferred = settings.defaultApp("player");
            Intent fallback = new Intent(Intent.ACTION_MAIN);
            fallback.addCategory(Intent.CATEGORY_APP_MUSIC);
            if (AppLaunch.openCategory(context, preferred, fallback)) {
                return CommandResult.ok("Открываю плеер", "Плеер");
            }
            return CommandResult.fail("Плеер не найден");
        }
        boolean pause = text.equals("пауза") || text.equals("останови музыку") || text.equals("поставь на паузу");
        if (pause || text.equals("продолжи") || text.equals("играй") || text.equals("плей") || text.equals("плэй")) {
            if (!sound.setPlayback(!pause)) return CommandResult.fail("Не удалось управлять плеером");
            return pause ? CommandResult.ok("Пауза", "Пауза") : CommandResult.ok("Продолжаю", "Играет");
        }
        if (text.equals("следующий трек") || text.equals("дальше")) {
            MediaController controller = active();
            if (controller == null) {
                return CommandResult.fail("Плеер не найден");
            }
            controller.getTransportControls().skipToNext();
            return CommandResult.ok("Следующий трек", "Дальше");
        }
        if (text.equals("предыдущий трек") || text.equals("назад трек")) {
            MediaController controller = active();
            if (controller == null) {
                return CommandResult.fail("Плеер не найден");
            }
            controller.getTransportControls().skipToPrevious();
            return CommandResult.ok("Предыдущий трек", "Назад");
        }
        Integer percent = MediaLevel.parse(text);
        if (percent != null) return MediaLevel.apply(context, sound, percent);
        if (text.equals("громче") || text.equals("тише")
                || text.equals("увеличь громкость") || text.equals("уменьши громкость")) {
            AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) {
                return CommandResult.fail("Громкость недоступна");
            }
            sound.restoreVolume();
            audio.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    text.equals("тише") || text.equals("уменьши громкость")
                            ? AudioManager.ADJUST_LOWER
                            : AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI);
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) > audio.getStreamMinVolume(AudioManager.STREAM_MUSIC)) {
                MediaLevel.clearSaved(context);
            }
            boolean quieter = text.equals("тише") || text.equals("уменьши громкость");
            return CommandResult.ok(quieter ? "Тише" : "Громче", text);
        }
        return CommandResult.miss();
    }

    @Override
    public List<String> vocabulary() {
        return Arrays.asList(
                "открой плеер", "открой музыку", "пауза", "останови музыку", "поставь на паузу", "продолжи", "играй", "плей", "плэй",
                "следующий трек", "дальше", "предыдущий трек", "громче", "тише",
                "увеличь громкость", "уменьши громкость", "громкость сорок процентов",
                "громкость наполовину", "выключи звук", "верни звук", "включи звук");
    }

    private MediaController active() {
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (manager == null) {
                return null;
            }
            List<MediaController> sessions = manager.getActiveSessions(
                    new ComponentName(context, MediaListenerService.class));
            return sessions.isEmpty() ? null : sessions.get(0);
        } catch (RuntimeException error) {
            return null;
        }
    }
}
