package com.cinema.model;

public enum PaymentMethod {
    CASH("Tiền mặt", false),
    VNPAY("VNPAY (Mô phỏng)", true),
    MOMO("MoMo (Mô phỏng)", true),
    BANKING("Chuyển khoản ngân hàng (Mô phỏng)", true);

    private final String label;
    private final boolean simulated;

    PaymentMethod(String label, boolean simulated) {
        this.label = label;
        this.simulated = simulated;
    }

    public String getLabel() {
        return label;
    }

    public boolean isSimulated() {
        return simulated;
    }

    public static PaymentMethod fromString(String s) {
        if (s == null || s.isBlank()) return VNPAY;
        try {
            return PaymentMethod.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return VNPAY;
        }
    }

    @Override
    public String toString() {
        return label;
    }
}
