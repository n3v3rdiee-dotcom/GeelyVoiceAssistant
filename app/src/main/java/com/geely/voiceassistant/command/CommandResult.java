package com.geely.voiceassistant.command;

public final class CommandResult {
    public final boolean handled;
    public final boolean ok;
    public final String speech;
    public final String shortSpeech;

    public CommandResult(boolean handled, boolean ok, String speech, String shortSpeech) {
        this.handled = handled;
        this.ok = ok;
        this.speech = speech;
        this.shortSpeech = shortSpeech;
    }

    public static CommandResult miss() {
        return new CommandResult(false, false, "", "");
    }

    public static CommandResult ok(String speech, String shortSpeech) {
        return new CommandResult(true, true, speech, shortSpeech);
    }

    public static CommandResult fail(String speech) {
        return new CommandResult(true, false, speech, speech);
    }
}
