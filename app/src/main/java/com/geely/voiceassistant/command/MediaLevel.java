package com.geely.voiceassistant.command;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import com.geely.voiceassistant.car.RussianNumber;
import com.geely.voiceassistant.voice.SessionAudio;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MediaLevel {
    private static final int RESTORE = -1;
    private static final Pattern LEVEL = Pattern.compile(
            "(?:(?:установи|поставь|сделай) )?громкость (?:на )?(.+?)(?: процент(?:а|ов)?)?");

    static Integer parse(String text) {
        if (text.equals("выключи звук") || text.equals("отключи звук")) return 0;
        if (text.equals("включи звук") || text.equals("верни звук") || text.equals("восстанови звук")) return RESTORE;
        Matcher matcher = LEVEL.matcher(text);
        if (!matcher.matches()) return null;
        String amount = matcher.group(1);
        if (amount.equals("наполовину") || amount.equals("половину")) return 50;
        Integer value = RussianNumber.parse(amount);
        return value != null && value <= 100 ? value : null;
    }

    static int target(int percent, int min, int max, int current, int saved) {
        if (percent == RESTORE) return current == min && saved > min && saved <= max ? saved : -1;
        if (percent == 0) return min;
        return Math.min(max, min + Math.max(1, Math.round((max - min) * percent / 100f)));
    }

    static void clearSaved(Context context) {
        context.getSharedPreferences("media_restore", Context.MODE_PRIVATE).edit().remove("previous").apply();
    }

    static CommandResult apply(Context context, SessionAudio sound, int percent) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        int stream = AudioManager.STREAM_MUSIC;
        if (audio == null || audio.isVolumeFixed()) return CommandResult.fail("Громкость недоступна");
        sound.restoreVolume();
        int min = audio.getStreamMinVolume(stream);
        int max = audio.getStreamMaxVolume(stream);
        if (min >= max || (percent == 0 && min > 0)) return CommandResult.fail("Недоступно для этого канала");
        int current = audio.getStreamVolume(stream);
        SharedPreferences prefs = context.getSharedPreferences("media_restore", Context.MODE_PRIVATE);
        int level = target(percent, min, max, current, prefs.getInt("previous", -1));
        if (level < 0) return CommandResult.fail(current > min ? "Звук уже включён" : "Задайте громкость в процентах");
        audio.setStreamVolume(stream, level, AudioManager.FLAG_SHOW_UI);
        if (audio.getStreamVolume(stream) != level) return CommandResult.fail("Не удалось установить громкость");
        if (percent == 0 && current > min) prefs.edit().putInt("previous", current).apply();
        if (percent != 0) clearSaved(context);
        String reply = percent == RESTORE ? "Звук восстановлен" : percent == 0 ? "Звук выключен" : "Громкость " + percent + "%";
        return CommandResult.ok(reply, reply);
    }
}
