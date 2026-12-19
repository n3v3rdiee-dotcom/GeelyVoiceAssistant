package com.geely.voiceassistant.command;

import java.util.Collections;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public class CommandRouterTest {
    private int calls;
    private final CommandModule module = new CommandModule() {
        public String id() { return "car"; }
        public String title() { return "Автомобиль"; }
        public String description() { return ""; }
        public boolean hiddenOnHome() { return false; }
        public List<String> vocabulary() { return Collections.singletonList("включи кондиционер"); }
        public CommandResult handle(String phrase) {
            calls++;
            return CommandResult.ok("Готово", "Готово");
        }
    };

    @Test public void disabledModuleNeverPerformsSideEffects() {
        CommandResult result = CommandRouter.dispatchIfEnabled(module, "Включи кондиционер!", false);
        Assert.assertTrue(result.handled);
        Assert.assertFalse(result.ok);
        Assert.assertEquals("Модуль выключен", result.speech);
        Assert.assertFalse(CommandRouter.dispatchIfEnabled(module, "погода", false).handled);
        Assert.assertEquals(0, calls);
    }

    @Test public void enabledModuleRunsOnce() {
        Assert.assertTrue(CommandRouter.dispatchIfEnabled(module, "включи кондиционер", true).ok);
        Assert.assertEquals(1, calls);
    }
}
