package com.geely.voiceassistant.store;

import com.geely.voiceassistant.store.AtomicFiles;
import com.geely.voiceassistant.store.BackupCodec;
import com.geely.voiceassistant.store.BackupImport;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Test;

public class BackupImportTest {
    @Test public void processDeathRollsBackFilesGroupsAndTypedPreferences() throws Exception {
        File dir = Files.createTempDirectory("gva-killed").toFile();
        MemoryPreferences prefs = new MemoryPreferences(), widget = new MemoryPreferences();
        prefs.values.put("old", 7L);
        prefs.values.put("scale", 1.5f);
        prefs.values.put("functions", java.util.Set.of("windows"));
        widget.values.put("theme", 2);
        var old = prefs.snapshot();
        File scripts = new File(dir, "scripts.json");
        Assert.assertTrue(AtomicFiles.write(scripts, "[]"));
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("settings", new JSONObject().put("assistant_enabled", true))
                .put("gva_widget", new JSONObject().put("theme", 0))
                .put("scripts", new JSONArray().put(new JSONObject().put("phrase", "новый")))
                .put("shortcuts", new JSONArray());
        Map<String, BackupImport.Preferences> groups = Map.of("gva_widget", widget);
        class Killed extends Error { }
        BackupImport.writer = (file, text) -> {
            Assert.assertTrue(AtomicFiles.write(file, text));
            if (file.getName().equals("shortcuts.json")) throw new Killed();
            return true;
        };
        try {
            BackupImport.apply(dir, prefs, root, groups);
            Assert.fail();
        } catch (Killed expected) {
            Assert.assertTrue(new ImportJournal(dir).pending());
        } finally { BackupImport.writer = AtomicFiles::write; }
        new ImportJournal(dir).recover(prefs, groups);
        Assert.assertEquals(old, prefs.snapshot());
        Assert.assertEquals(2, widget.values.get("theme"));
        Assert.assertEquals("[]", new String(Files.readAllBytes(scripts.toPath()), StandardCharsets.UTF_8));
        Assert.assertFalse(new File(dir, "shortcuts.json").exists());
        Assert.assertFalse(new ImportJournal(dir).pending());
        prefs.values.put("later", true);
        new ImportJournal(dir).recover(prefs, groups);
        Assert.assertEquals(true, prefs.values.get("later"));
    }

    @Test public void versionMustBeAnInteger() throws Exception {
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("settings", new JSONObject());
        Assert.assertFalse(BackupCodec.valid(root.put("version", "1")));
        Assert.assertFalse(BackupCodec.valid(root.put("version", 1.9)));
    }

    @Test
    public void failedImportLeavesThePreviousFilesAndSettings() throws Exception {
        File dir = Files.createTempDirectory("gva-backup").toFile();
        Assert.assertTrue(AtomicFiles.write(new File(dir, "scripts.json"), "[{\"phrase\":\"старый\"}]"));
        Assert.assertTrue(AtomicFiles.write(new File(dir, "shortcuts.json"), "[]"));
        MemoryPreferences prefs = new MemoryPreferences();
        prefs.values.put("wake_phrase", "привет джилли");
        prefs.values.put("tts_enabled", Boolean.FALSE);

        JSONObject root = new JSONObject()
                .put("format", BackupCodec.FORMAT)
                .put("version", 1)
                .put("settings", new JSONObject().put("wake_phrase", "новая фраза").put("tts_enabled", true))
                .put("scripts", new JSONArray().put(new JSONObject().put("phrase", "новый")))
                .put("shortcuts", new JSONArray().put(new JSONObject().put("phrase", "ярлык")));

        BackupImport.writer = (file, text) -> {
            if (file.getName().equals("shortcuts.json") && !file.getParentFile().getName().equals("import-staging")) {
                return false;
            }
            return AtomicFiles.write(file, text);
        };
        try {
            BackupImport.apply(dir, prefs, root);
            Assert.fail("import should fail");
        } catch (RuntimeException expected) {
            Assert.assertTrue(expected.getMessage().contains("shortcuts"));
        } finally {
            BackupImport.writer = AtomicFiles::write;
        }

        Assert.assertEquals("[{\"phrase\":\"старый\"}]",
                new String(Files.readAllBytes(new File(dir, "scripts.json").toPath()), StandardCharsets.UTF_8));
        Assert.assertEquals("привет джилли", prefs.values.get("wake_phrase"));
        Assert.assertEquals(Boolean.FALSE, prefs.values.get("tts_enabled"));
        Assert.assertFalse(new File(dir, "import-staging").exists());
    }

    @Test
    public void invalidBackupDoesNotChangeStoredData() throws Exception {
        File dir = Files.createTempDirectory("gva-backup-invalid").toFile();
        Assert.assertTrue(AtomicFiles.write(new File(dir, "scripts.json"), "[]"));
        MemoryPreferences prefs = new MemoryPreferences();
        prefs.values.put("wake_phrase", "привет джилли");
        JSONObject root = new JSONObject().put("format", "other").put("version", 1);
        Assert.assertFalse(BackupImport.apply(dir, prefs, root));
        Assert.assertEquals("[]",
                new String(Files.readAllBytes(new File(dir, "scripts.json").toPath()), StandardCharsets.UTF_8));
        Assert.assertEquals("привет джилли", prefs.values.get("wake_phrase"));
    }

    @Test public void rollbackOfPreferencesSurvivesAFileRollbackFailure() throws Exception {
        File dir = Files.createTempDirectory("gva-rollback").toFile();
        MemoryPreferences prefs = new MemoryPreferences();
        prefs.values.put("assistant_enabled", true);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("settings", new JSONObject().put("assistant_enabled", false))
                .put("scripts", new JSONArray());
        BackupImport.writer = (file, text) -> {
            // A non-empty directory cannot be removed as a regular file.
            Assert.assertTrue(file.mkdir());
            Assert.assertTrue(new File(file, "block").mkdir());
            return false;
        };
        try {
            BackupImport.apply(dir, prefs, root);
            Assert.fail("file rollback must report the failure");
        } catch (IllegalStateException failure) {
            Assert.assertEquals(1, failure.getSuppressed().length);
            Assert.assertEquals(Boolean.TRUE, prefs.values.get("assistant_enabled"));
            Assert.assertFalse(new File(dir, "import-staging").exists());
        } finally {
            BackupImport.writer = AtomicFiles::write;
        }
    }

    @Test public void oldBackupsLeaveAppearanceAlone() throws Exception {
        File dir = Files.createTempDirectory("gva-legacy").toFile();
        MemoryPreferences screen = new MemoryPreferences();
        screen.values.put("large", true);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("settings", new JSONObject().put("wake_enabled", true));
        Assert.assertTrue(BackupImport.apply(dir, new MemoryPreferences(), root, Map.of("screen_appearance", screen)));
        Assert.assertEquals(true, screen.values.get("large"));
        root.put("screen_appearance", new JSONObject().put("large", false));
        Assert.assertTrue(BackupImport.apply(dir, new MemoryPreferences(), root, Map.of("screen_appearance", screen)));
        Assert.assertEquals(false, screen.values.get("large"));
    }

    @Test public void brokenFileWriteRollsBackWidgetAndScreen() throws Exception {
        File dir = Files.createTempDirectory("gva-groups").toFile();
        MemoryPreferences screen = new MemoryPreferences(), widget = new MemoryPreferences();
        widget.values.put("theme", 3);
        screen.values.put("large", true);
        JSONObject root = new JSONObject().put("format", BackupCodec.FORMAT).put("version", 1)
                .put("screen_appearance", new JSONObject().put("large", false))
                .put("gva_widget", new JSONObject().put("theme", 0)).put("scripts", new JSONArray());
        BackupImport.writer = (file, text) -> false;
        try {
            BackupImport.apply(dir, new MemoryPreferences(), root, Map.of("screen_appearance", screen, "gva_widget", widget));
            Assert.fail();
        } catch (IllegalStateException expected) {
            Assert.assertTrue(expected.getMessage().contains("scripts"));
        } finally {
            BackupImport.writer = AtomicFiles::write;
        }
        Assert.assertEquals(3, widget.values.get("theme"));
        Assert.assertEquals(true, screen.values.get("large"));
    }

    private static final class MemoryPreferences implements BackupImport.Preferences {
        final Map<String, Object> values = new LinkedHashMap<String, Object>();

        @Override
        public Map<String, ?> snapshot() {
            return new LinkedHashMap<String, Object>(values);
        }

        @Override
        public boolean replace(JSONObject settings) {
            values.clear();
            java.util.Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                values.put(key, settings.opt(key));
            }
            return true;
        }

        @Override
        public boolean restore(Map<String, ?> snapshot) {
            values.clear();
            if (snapshot != null) {
                for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
                    values.put(entry.getKey(), entry.getValue());
                }
            }
            return true;
        }
    }
}
