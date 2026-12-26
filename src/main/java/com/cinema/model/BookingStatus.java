package com.cinema.model;

public enum BookingStatus {
    PENDING("Chờ thanh toán"),
    PAID("Đã thanh toán"),
    CANCELLED("Đã hủy"),
    EXPIRED("Hết hạn"),
    REFUNDED("Đã hoàn tiền");

    private final String label;

    BookingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static BookingStatus fromString(String s) {
        if (s == null || s.isBlank()) return PENDING;
        try {
            return BookingStatus.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return PENDING;
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
