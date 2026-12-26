package com.cinema.model;

import java.math.BigDecimal;

public class FoodOrder {
    private int id;
    private int bookingId;
    private int foodItemId;
    private String foodName;
    private String size;
    private int quantity;
    private BigDecimal priceAtBooking = BigDecimal.ZERO;

    public FoodOrder() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getBookingId() { return bookingId; }
    public void setBookingId(int bookingId) { this.bookingId = bookingId; }

    public int getFoodItemId() { return foodItemId; }
    public void setFoodItemId(int foodItemId) { this.foodItemId = foodItemId; }

    public String getFoodName() { return foodName; }
    public void setFoodName(String foodName) { this.foodName = foodName; }

    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public BigDecimal getPriceAtBooking() { return priceAtBooking; }
    public void setPriceAtBooking(BigDecimal priceAtBooking) { this.priceAtBooking = priceAtBooking != null ? priceAtBooking : BigDecimal.ZERO; }

    public BigDecimal getLineTotal() {
        return priceAtBooking.multiply(BigDecimal.valueOf(quantity));
    }

    public String getDisplayName() {
        String s = (size != null && !size.isBlank()) ? " (" + size + ")" : "";
        return (foodName != null ? foodName : "") + s;
    }
}
