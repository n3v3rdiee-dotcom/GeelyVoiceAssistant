package com.geely.voiceassistant.command;

import java.util.List;

public interface CommandModule {
    String id();

    String title();

    String description();

    boolean hiddenOnHome();

    CommandResult handle(String phrase);

    List<String> vocabulary();
}
