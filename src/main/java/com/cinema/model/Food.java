package com.cinema.model;

import java.util.ArrayList;
import java.util.List;

public class Food {
    private int id;
    private String name;
    private String description;
    private String category;
    private boolean available = true;
    private List<FoodItem> items = new ArrayList<>();

    public Food() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public List<FoodItem> getItems() { return items; }
    public void setItems(List<FoodItem> items) { this.items = items != null ? items : new ArrayList<>(); }

    @Override
    public String toString() { return name; }
}
