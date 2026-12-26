package com.cinema.dao;

import com.cinema.model.Promotion;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class PromotionDAO extends BaseDAO {
    public List<Promotion> findAll() {
        return query("SELECT * FROM promotions ORDER BY id DESC", this::mapRow);
    }

    public List<Promotion> search(String keyword) {
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return query("SELECT * FROM promotions WHERE code LIKE ? ORDER BY id DESC", this::mapRow, like);
    }

    public Promotion findById(int id) {
        return queryOne("SELECT * FROM promotions WHERE id = ?", this::mapRow, id);
    }

    public Promotion findByCode(String code) {
        if (code == null || code.isBlank()) return null;
        return queryOne("SELECT * FROM promotions WHERE UPPER(code) = UPPER(?)", this::mapRow, code.trim());
    }

    public Promotion findByCode(Connection conn, String code) throws SQLException {
        if (code == null || code.isBlank()) return null;
        return queryOne(conn, "SELECT * FROM promotions WHERE UPPER(code) = UPPER(?)", this::mapRow, code.trim());
    }

    public int insert(Promotion p) {
        int id = insertAndGetId("""
                INSERT INTO promotions (code, discount_percentage, expiry_date, is_active)
                VALUES (?, ?, ?, ?)
                """, p.getCode().trim().toUpperCase(), p.getDiscountPercentage(), p.getExpiryDate(), p.isActive());
        p.setId(id);
        return id;
    }

    public boolean update(Promotion p) {
        return executeUpdate("""
                UPDATE promotions SET code = ?, discount_percentage = ?, expiry_date = ?, is_active = ?
                WHERE id = ?
                """, p.getCode().trim().toUpperCase(), p.getDiscountPercentage(), p.getExpiryDate(), p.isActive(), p.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE promotions SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private Promotion mapRow(ResultSet rs) throws SQLException {
        Promotion p = new Promotion();
        p.setId(rs.getInt("id"));
        p.setCode(rs.getString("code"));
        p.setDiscountPercentage(rs.getBigDecimal("discount_percentage"));
        p.setExpiryDate(getLocalDate(rs, "expiry_date"));
        p.setActive(rs.getBoolean("is_active"));
        return p;
    }
}
