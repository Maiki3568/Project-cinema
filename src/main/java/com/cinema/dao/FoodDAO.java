package com.cinema.dao;

import com.cinema.model.Food;
import com.cinema.model.FoodItem;
import com.cinema.model.FoodOrder;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class FoodDAO extends BaseDAO {
    public List<Food> findAllFoods(boolean includeUnavailable) {
        String sql = includeUnavailable
                ? "SELECT * FROM food ORDER BY category, name"
                : "SELECT * FROM food WHERE is_available = TRUE ORDER BY category, name";
        List<Food> foods = query(sql, this::mapFood);
        for (Food f : foods) {
            f.setItems(findItemsByFoodId(f.getId(), includeUnavailable));
        }
        return foods;
    }

    public List<FoodItem> findItemsByFoodId(int foodId, boolean includeInactive) {
        String sql = """
                SELECT fi.*, f.name AS food_name, f.category AS food_category, f.is_available AS food_available
                FROM food_items fi
                JOIN food f ON f.id = fi.food_id
                WHERE fi.food_id = ?
                """ + (includeInactive ? "" : " AND fi.is_active = TRUE ") + " ORDER BY fi.price ASC";
        return query(sql, this::mapItem, foodId);
    }

    public List<FoodItem> findAllItems(boolean onlySellable) {
        String sql = """
                SELECT fi.*, f.name AS food_name, f.category AS food_category, f.is_available AS food_available
                FROM food_items fi
                JOIN food f ON f.id = fi.food_id
                """ + (onlySellable ? " WHERE fi.is_active = TRUE AND f.is_available = TRUE " : "")
                + " ORDER BY f.category, f.name, fi.price ASC";
        return query(sql, this::mapItem);
    }

    public FoodItem findItemByIdForUpdate(Connection conn, int id) throws SQLException {
        return queryOne(conn, """
                SELECT fi.*, f.name AS food_name, f.category AS food_category, f.is_available AS food_available
                FROM food_items fi
                JOIN food f ON f.id = fi.food_id
                WHERE fi.id = ? FOR UPDATE
                """, this::mapItem, id);
    }

    public boolean decrementStock(Connection conn, int foodItemId, int quantity) throws SQLException {
        return executeUpdate(conn, """
                UPDATE food_items SET stock_quantity = stock_quantity - ?
                WHERE id = ? AND stock_quantity >= ?
                """, quantity, foodItemId, quantity) == 1;
    }

    public void restoreStock(Connection conn, int foodItemId, int quantity) throws SQLException {
        executeUpdate(conn, "UPDATE food_items SET stock_quantity = stock_quantity + ? WHERE id = ?",
                quantity, foodItemId);
    }

    public int insertFoodOrder(Connection conn, FoodOrder fo) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO food_orders (booking_id, food_item_id, quantity, price_at_booking)
                VALUES (?, ?, ?, ?)
                """, fo.getBookingId(), fo.getFoodItemId(), fo.getQuantity(), fo.getPriceAtBooking());
        fo.setId(id);
        return id;
    }

    public List<FoodOrder> findOrdersByBookingId(Connection conn, int bookingId) throws SQLException {
        return query(conn, """
                SELECT fo.*, f.name AS food_name, fi.size
                FROM food_orders fo
                JOIN food_items fi ON fi.id = fo.food_item_id
                JOIN food f ON f.id = fi.food_id
                WHERE fo.booking_id = ?
                """, this::mapOrder, bookingId);
    }

    public List<FoodOrder> findOrdersByBookingId(int bookingId) {
        return query("""
                SELECT fo.*, f.name AS food_name, fi.size
                FROM food_orders fo
                JOIN food_items fi ON fi.id = fo.food_item_id
                JOIN food f ON f.id = fi.food_id
                WHERE fo.booking_id = ?
                """, this::mapOrder, bookingId);
    }

    public int insertFood(Food f) {
        int id = insertAndGetId("INSERT INTO food (name, description, category, is_available) VALUES (?, ?, ?, ?)",
                f.getName(), f.getDescription(), f.getCategory(), f.isAvailable());
        f.setId(id);
        return id;
    }

    public boolean updateFood(Food f) {
        return executeUpdate("UPDATE food SET name = ?, description = ?, category = ?, is_available = ? WHERE id = ?",
                f.getName(), f.getDescription(), f.getCategory(), f.isAvailable(), f.getId()) > 0;
    }

    public int insertFoodItem(FoodItem fi) {
        int id = insertAndGetId("""
                INSERT INTO food_items (food_id, size, price, stock_quantity, is_active)
                VALUES (?, ?, ?, ?, ?)
                """, fi.getFoodId(), fi.getSize(), fi.getPrice(), fi.getStockQuantity(), fi.isActive());
        fi.setId(id);
        return id;
    }

    public int insertFoodItem(Connection conn, FoodItem fi) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO food_items (food_id, size, price, stock_quantity, is_active)
                VALUES (?, ?, ?, ?, ?)
                """, fi.getFoodId(), fi.getSize(), fi.getPrice(), fi.getStockQuantity(), fi.isActive());
        fi.setId(id);
        return id;
    }

    public boolean updateFoodItem(FoodItem fi) {
        return executeUpdate("""
                UPDATE food_items SET food_id = ?, size = ?, price = ?, is_active = ?
                WHERE id = ?
                """, fi.getFoodId(), fi.getSize(), fi.getPrice(), fi.isActive(), fi.getId()) > 0;
    }

    public boolean updateFoodItem(Connection conn, FoodItem fi) throws SQLException {
        return executeUpdate(conn, """
                UPDATE food_items SET food_id = ?, size = ?, price = ?, is_active = ?
                WHERE id = ?
                """, fi.getFoodId(), fi.getSize(), fi.getPrice(), fi.isActive(), fi.getId()) > 0;
    }

    public boolean adjustStock(int foodItemId, int delta) {
        return executeUpdate("""
                UPDATE food_items SET stock_quantity = stock_quantity + ?
                WHERE id = ? AND stock_quantity + ? >= 0
                """, delta, foodItemId, delta) == 1;
    }

    public boolean adjustStock(Connection conn, int foodItemId, int delta) throws SQLException {
        return executeUpdate(conn, """
                UPDATE food_items SET stock_quantity = stock_quantity + ?
                WHERE id = ? AND stock_quantity + ? >= 0
                """, delta, foodItemId, delta) == 1;
    }

    public boolean setFoodItemActive(int id, boolean active) {
        return executeUpdate("UPDATE food_items SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private Food mapFood(ResultSet rs) throws SQLException {
        Food f = new Food();
        f.setId(rs.getInt("id"));
        f.setName(rs.getString("name"));
        f.setDescription(rs.getString("description"));
        f.setCategory(rs.getString("category"));
        f.setAvailable(rs.getBoolean("is_available"));
        return f;
    }

    private FoodItem mapItem(ResultSet rs) throws SQLException {
        FoodItem fi = new FoodItem();
        fi.setId(rs.getInt("id"));
        fi.setFoodId(rs.getInt("food_id"));
        fi.setFoodName(rs.getString("food_name"));
        fi.setFoodCategory(rs.getString("food_category"));
        fi.setSize(rs.getString("size"));
        fi.setPrice(rs.getBigDecimal("price"));
        fi.setStockQuantity(rs.getInt("stock_quantity"));
        fi.setActive(rs.getBoolean("is_active"));
        fi.setFoodAvailable(rs.getBoolean("food_available"));
        return fi;
    }

    private FoodOrder mapOrder(ResultSet rs) throws SQLException {
        FoodOrder fo = new FoodOrder();
        fo.setId(rs.getInt("id"));
        fo.setBookingId(rs.getInt("booking_id"));
        fo.setFoodItemId(rs.getInt("food_item_id"));
        fo.setFoodName(rs.getString("food_name"));
        fo.setSize(rs.getString("size"));
        fo.setQuantity(rs.getInt("quantity"));
        fo.setPriceAtBooking(rs.getBigDecimal("price_at_booking"));
        return fo;
    }
}
