package com.necroclient.module;

public enum ModuleCategory {
    WORLD("WORLD", "3D Sky & World"),
    VISUALS("VISUALS", "Effects & Overlays"),
    SOUNDS("SOUNDS", "Audio & Loudness"),
    HUD("HUD", "Hacker HUD & Bars"),
    THEME("THEME", "Black & Green Palette"),
    CLIENT("CLIENT", "Menu & Video");

    private final String title;
    private final String subtitle;

    ModuleCategory(String title, String subtitle) {
        this.title = title;
        this.subtitle = subtitle;
    }

    public String getTitle() {
        return title;
    }

    public String getSubtitle() {
        return subtitle;
    }
}
