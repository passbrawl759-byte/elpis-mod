package com.elpisclient;

public enum ModCategory {
    HUD("HUD"),
    GAMEPLAY("Gameplay"),
    VISUAL("Visual");

    public final String label;

    ModCategory(String label) {
        this.label = label;
    }
}
