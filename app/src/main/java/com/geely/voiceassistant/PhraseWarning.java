package com.geely.voiceassistant;

import android.app.Activity;
import android.app.AlertDialog;

/** Only classify phrases here. Saving an override never executes its command. */
final class PhraseWarning {
    static void save(Activity screen, String name, boolean alias, String editingId, Runnable save) {
        var router = SettingsActivity.phraseRouter(screen);
        String[] phrases = alias ? new String[]{"открой " + name, "запусти " + name} : new String[]{name};
        StringBuilder warnings = new StringBuilder();
        for (String phrase : phrases) {
            String owner = router.conflict(phrase, editingId);
            if (owner != null) warnings.append("«").append(phrase).append("» — ").append(owner).append("\n");
        }
        if (warnings.length() == 0) {
            save.run();
            return;
        }
        new AlertDialog.Builder(screen).setTitle("Фраза уже используется")
                .setMessage(warnings + "\nОдна из команд может стать недоступна.")
                .setNegativeButton("Изменить фразу", null)
                .setPositiveButton("Всё равно сохранить", (dialog, which) -> save.run()).show();
    }
}
