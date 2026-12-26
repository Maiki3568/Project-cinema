package com.cinema.model;

public enum UserRole {
    CUSTOMER("Khách hàng"),
    VIP_CUSTOMER("Khách hàng VIP"),
    STAFF("Nhân viên quầy"),
    ADMIN("Quản trị viên");

    private final String displayName;

    UserRole(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static UserRole fromString(String value) {
        if (value == null || value.isBlank()) return CUSTOMER;
        try {
            return UserRole.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return CUSTOMER;
        }
    }

    @Override
    public String toString() {
        return displayName;
    }
}
