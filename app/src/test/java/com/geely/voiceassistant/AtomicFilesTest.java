package com.geely.voiceassistant;

import com.geely.voiceassistant.store.AtomicFiles;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Assert;
import org.junit.Test;

public class AtomicFilesTest {
    @Test
    public void writeReplacesThePreviousFile() throws Exception {
        File dir = Files.createTempDirectory("gva-atomic").toFile();
        File file = new File(dir, "scripts.json");
        Assert.assertTrue(AtomicFiles.write(file, "one"));
        Assert.assertEquals("one", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        Assert.assertTrue(AtomicFiles.write(file, "two"));
        Assert.assertEquals("two", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        Assert.assertFalse(new File(dir, "scripts.json.tmp").exists());
        Assert.assertFalse(new File(dir, "scripts.json.bak").exists());
    }
}
