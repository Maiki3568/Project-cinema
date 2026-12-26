package com.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public class Promotion {
    private int id;
    private String code;
    private BigDecimal discountPercentage = BigDecimal.ZERO;
    private LocalDate expiryDate;
    private boolean active = true;

    public Promotion() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public BigDecimal getDiscountPercentage() { return discountPercentage; }
    public void setDiscountPercentage(BigDecimal discountPercentage) {
        this.discountPercentage = discountPercentage != null ? discountPercentage : BigDecimal.ZERO;
    }

    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isValidOn(LocalDate date) {
        return active && expiryDate != null && !expiryDate.isBefore(date);
    }

    public boolean isValidToday() {
        return isValidOn(LocalDate.now());
    }

    @Override
    public String toString() { return code; }
}
