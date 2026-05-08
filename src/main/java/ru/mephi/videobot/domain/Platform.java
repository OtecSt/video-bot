package ru.mephi.videobot.domain;

public enum Platform {
    YOUTUBE("YouTube"),
    VK_VIDEO("VK Video");

    private final String displayName;

    Platform(String displayName) { this.displayName = displayName; }

    public String displayName() { return displayName; }
}
