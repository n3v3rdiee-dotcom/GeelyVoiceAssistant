package com.geely.voiceassistant.command;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import com.geely.voiceassistant.store.SettingsStore;
import com.geely.voiceassistant.store.UserLibrary;
import com.geely.voiceassistant.voice.PhraseSplit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class CallsModule implements CommandModule {
    private final Context context;
    private final SettingsStore settings;
    private final UserLibrary library;

    public CallsModule(Context context, SettingsStore settings, UserLibrary library) {
        this.context = context.getApplicationContext();
        this.settings = settings;
        this.library = library;
    }

    @Override public String id() { return "calls"; }
    @Override public String title() { return "Звонки"; }
    @Override public String description() { return "Звонок контакту и телефонная книга"; }
    @Override public boolean hiddenOnHome() { return false; }

    @Override
    public CommandResult handle(String phrase) {
        String text = PhraseSplit.normalize(phrase);
        if (text.equals("открой контакты") || text.equals("покажи контакты")) {
            Intent intent = new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                context.startActivity(intent);
                return CommandResult.ok("Открываю контакты", "Контакты");
            } catch (RuntimeException error) {
                return CommandResult.fail("Контакты сейчас не открываются");
            }
        }
        if (!text.startsWith("позвони ") && !text.startsWith("набери ")) {
            return CommandResult.miss();
        }
        String name = text.replaceFirst("^(позвони|набери)\\s+", "").trim();
        if (name.isEmpty()) {
            return CommandResult.fail("Назовите контакт");
        }
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return CommandResult.fail("Нет доступа к контактам");
        }
        String resolved = resolve(name);
        String number = findNumber(resolved);
        if (number == null) {
            return CommandResult.fail("Контакт «" + resolved + "» не найден");
        }
        if (context.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return CommandResult.fail("Нет разрешения на звонок");
        }
        try {
            Intent call = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number));
            call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(call);
            return CommandResult.ok("Звоню " + resolved, "Звонок");
        } catch (RuntimeException error) {
            return CommandResult.fail("Звонок не начался");
        }
    }

    @Override
    public List<String> vocabulary() {
        List<String> phrases = new ArrayList<String>(Arrays.asList("открой контакты", "покажи контакты", "позвони", "набери"));
        for (UserLibrary.Synonym synonym : library.synonyms()) {
            phrases.add("позвони " + synonym.spoken);
        }
        return phrases;
    }

    private String resolve(String spoken) {
        for (UserLibrary.Synonym synonym : library.synonyms()) {
            if (PhraseSplit.normalize(synonym.spoken).equals(spoken)) {
                return synonym.contact;
            }
        }
        return spoken;
    }

    private String findNumber(String name) {
        String needle = PhraseSplit.normalize(name);
        try (Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] {
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                },
                null, null, null)) {
            if (cursor == null) {
                return null;
            }
            while (cursor.moveToNext()) {
                String display = PhraseSplit.normalize(cursor.getString(0));
                if (display.contains(needle) || needle.contains(display)) {
                    return cursor.getString(1);
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }
}
