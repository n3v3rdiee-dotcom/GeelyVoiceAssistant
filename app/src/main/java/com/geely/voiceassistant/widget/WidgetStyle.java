package com.geely.voiceassistant.widget;

/** Display settings shared by the preview and all hosted cards. */
final class WidgetStyle {
    static final int AUTO = -1;
    static final int TITLE_DEFAULT = 29, STATUS_DEFAULT = 22;
    static final int TITLE_MIN = 16, TITLE_MAX = 36, STATUS_MIN = 16, STATUS_MAX = 28;
    static final int TITLE_LIMIT = 32;
    enum Theme { ATLAS, DARK, LIGHT, OCEAN }
    enum Shortcut { NONE, GUIDE, HEALTH, SETTINGS }

    final String title;
    final int titleSp, statusSp, opacity, radius;
    final Theme theme;
    final Shortcut shortcut;
    final boolean compact;

    WidgetStyle(String title, int titleSp, int statusSp, int opacity, int radius,
                int theme, int shortcut, boolean compact) {
        String clean = title == null ? "" : title.replace('\n', ' ').replace('\r', ' ').trim();
        this.title = clean.substring(0, clean.offsetByCodePoints(0,
                Math.min(TITLE_LIMIT, clean.codePointCount(0, clean.length()))));
        this.titleSp = clamp(titleSp, TITLE_MIN, TITLE_MAX);
        this.statusSp = clamp(statusSp, STATUS_MIN, STATUS_MAX);
        this.opacity = opacity == AUTO ? AUTO : clamp(opacity, 0, 100);
        this.radius = radius == AUTO ? AUTO : clamp(radius, 0, 40);
        this.theme = theme >= 0 && theme < Theme.values().length ? Theme.values()[theme] : Theme.ATLAS;
        this.shortcut = shortcut >= 0 && shortcut < Shortcut.values().length
                ? Shortcut.values()[shortcut] : Shortcut.NONE;
        this.compact = compact;
    }

    private static int clamp(int n, int min, int max) {
        return Math.max(min, Math.min(max, n));
    }

    boolean showTitle(int width, int height, float fontScale) {
        return !compact && width >= 260 && height >= (titleSp + statusSp) * 1.25f * fontScale + 10;
    }

    boolean showShortcut(int width) {
        return shortcut != Shortcut.NONE && width >= 240;
    }
}
