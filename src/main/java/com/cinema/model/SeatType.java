package com.cinema.model;

public enum SeatType {
    REGULAR("Thường"),
    VIP("VIP");

    private final String label;

    SeatType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static SeatType fromString(String s) {
        if (s == null || s.isBlank()) return REGULAR;
        try {
            return SeatType.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return REGULAR;
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
