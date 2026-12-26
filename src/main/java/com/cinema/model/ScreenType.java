package com.cinema.model;

public enum ScreenType {
    STANDARD("2D Standard"),
    IMAX("IMAX"),
    THREE_D("3D"),
    DOLBY("Dolby Atmos");

    private final String label;

    ScreenType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static ScreenType fromString(String s) {
        if (s == null || s.isBlank()) return STANDARD;
        try {
            return ScreenType.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return STANDARD;
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
