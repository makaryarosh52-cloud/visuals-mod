package ru.visualsplus.module;

public enum Category {
    VISUALS("Visuals"),
    HUD("HUD");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
