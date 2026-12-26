package com.cinema.model;

import java.math.BigDecimal;

public class FoodItem {
    private int id;
    private int foodId;
    private String foodName;
    private String foodCategory;
    private String size;
    private BigDecimal price = BigDecimal.ZERO;
    private int stockQuantity;
    private boolean active = true;
    private boolean foodAvailable = true;

    public FoodItem() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getFoodId() { return foodId; }
    public void setFoodId(int foodId) { this.foodId = foodId; }

    public String getFoodName() { return foodName; }
    public void setFoodName(String foodName) { this.foodName = foodName; }

    public String getFoodCategory() { return foodCategory; }
    public void setFoodCategory(String foodCategory) { this.foodCategory = foodCategory; }

    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price != null ? price : BigDecimal.ZERO; }

    public int getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(int stockQuantity) { this.stockQuantity = stockQuantity; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean isFoodAvailable() { return foodAvailable; }
    public void setFoodAvailable(boolean foodAvailable) { this.foodAvailable = foodAvailable; }

    public String getDisplayName() {
        String s = (size != null && !size.isBlank()) ? " (" + size + ")" : "";
        return (foodName != null ? foodName : "") + s;
    }

    @Override
    public String toString() { return getDisplayName(); }
}
