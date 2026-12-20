package com.geely.voiceassistant.command;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.geely.voiceassistant.command.ScreenModule.Screen.*;

public class ScreenModuleTest {
    @Test public void homeDoesNotTakeOverRoutes() {
        assertEquals(HOME, ScreenModule.match("Домой!"));
        assertEquals(NONE, ScreenModule.match("поехали домой"));
        assertEquals(NONE, ScreenModule.match("маршрут домой"));
        assertEquals(NONE, ScreenModule.match("не надо домой"));
    }
    @Test public void projectionNames() {
        assertEquals(CARPLAY, ScreenModule.match("открой кар плей"));
        assertEquals(CARPLAY, ScreenModule.match("Открой CarPlay"));
        assertEquals(ANDROID_AUTO, ScreenModule.match("открой андроид авто"));
        assertEquals(ANDROID_AUTO, ScreenModule.match("открой Android Auto"));
        assertEquals(NONE, ScreenModule.match("не открывай карплей"));
    }
}
