package com.geely.voiceassistant.widget;

import org.junit.Test;
import static org.junit.Assert.*;

public class WidgetStyleTest {
    private WidgetStyle style(boolean compact, int shortcut) {
        return new WidgetStyle("", 29, 22, -1, -1, 0, shortcut, compact);
    }

    @Test public void defaultCardKeepsAtlasAndBothLines() {
        WidgetStyle card = style(false, 0);
        assertTrue(card.showTitle(480, 88, 1));
        assertFalse(card.showShortcut(480));
        assertEquals(WidgetStyle.Theme.ATLAS, card.theme);
        assertEquals(WidgetStyle.AUTO, card.opacity);
        assertEquals(WidgetStyle.AUTO, card.radius);
    }

    @Test public void compactPreservesShortcut() {
        WidgetStyle card = style(true, 1);
        assertFalse(card.showTitle(600, 120, 1));
        assertTrue(card.showShortcut(600));
        assertEquals(WidgetStyle.Shortcut.GUIDE, card.shortcut);
    }

    @Test public void smallHostPrioritizesStatus() {
        WidgetStyle card = style(false, 2);
        assertFalse(card.showShortcut(180));
        assertFalse(card.showTitle(180, 120, 1));
        assertFalse(card.showTitle(480, 72, 1));
        assertFalse(card.showTitle(480, 88, 1.6f));
        assertTrue(card.showShortcut(480));
        assertTrue(card.showTitle(480, 140, 1.6f));
    }

    @Test public void invalidStoredValuesAreBounded() {
        WidgetStyle card = new WidgetStyle(null, 50, 0, 200, 99, -1, 9, false);
        assertEquals("", card.title);
        assertEquals(36, card.titleSp);
        assertEquals(16, card.statusSp);
        assertEquals(100, card.opacity);
        assertEquals(40, card.radius);
        assertEquals(WidgetStyle.Theme.ATLAS, card.theme);
        assertEquals(WidgetStyle.Shortcut.NONE, card.shortcut);
    }

    @Test public void transparentSquareCardDiffersFromAutomatic() {
        WidgetStyle card = new WidgetStyle("  Джилли\nАвто  ", 25, 21, 0, 0, 3, 3, false);
        assertEquals("Джилли Авто", card.title);
        assertEquals(0, card.opacity);
        assertEquals(0, card.radius);
        assertEquals(WidgetStyle.Theme.OCEAN, card.theme);
        assertEquals(WidgetStyle.Shortcut.SETTINGS, card.shortcut);
    }

    @Test public void longTitleDoesNotSplitEmoji() {
        String prefix = "a".repeat(31);
        assertEquals(prefix + "🚗", new WidgetStyle(prefix + "🚗x", 29, 22, 0, 0, 0, 0, false).title);
    }
}
