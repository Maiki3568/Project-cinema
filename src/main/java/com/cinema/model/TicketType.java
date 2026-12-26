package com.cinema.model;

public enum TicketType {
    ADULT("Người lớn", 1.0),
    CHILD("Trẻ em", 0.7),
    SENIOR("Người cao tuổi", 0.8);

    private final String label;
    private final double multiplier;

    TicketType(String label, double multiplier) {
        this.label = label;
        this.multiplier = multiplier;
    }

    public String getLabel() {
        return label;
    }

    public double getMultiplier() {
        return multiplier;
    }

    public static TicketType fromString(String s) {
        if (s == null || s.isBlank()) return ADULT;
        try {
            return TicketType.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ADULT;
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
