package com.geely.voiceassistant.command;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommandAliasesTest {
    @Test public void oneHopOnly() throws Exception {
        JSONObject map = new JSONObject().put("мне душно", "включи кондиционер");
        assertTrue(CommandAliases.valid(map.toString()));
        map.put("жарко", "мне душно");
        assertFalse(CommandAliases.valid(map.toString()));
        map.put("мне душно", "жарко");
        assertFalse(CommandAliases.valid(map.toString()));
    }

    @Test public void rejectUnsafePhrasesAndModules() {
        for (String phrase : new String[]{"не включай", "отмена", "домой и пауза",
                "домой затем пауза", "", "  домой", "а".repeat(101)})
            assertFalse(phrase, CommandAliases.single(phrase));
        for (String module : new String[]{"calls", "shortcuts", "scripts", null})
            assertFalse(CommandAliases.allowedTarget(module));
        assertTrue(CommandAliases.allowedTarget("car"));
    }

    @Test public void importedCountLimited() throws Exception {
        JSONObject map = new JSONObject();
        for (int i = 0; i < 50; i++) map.put("фраза " + i, "домой");
        assertTrue(CommandAliases.valid(map.toString()));
        assertFalse(CommandAliases.valid(map.put("лишняя", "домой").toString()));
    }
}
