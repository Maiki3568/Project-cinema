package com.cinema.dao;

import com.cinema.model.Cinema;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class CinemaDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT c.*, ct.name AS city_name
            FROM cinemas c
            LEFT JOIN cities ct ON ct.id = c.city_id
            """;

    public List<Cinema> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? BASE_SELECT + " ORDER BY c.name"
                : BASE_SELECT + " WHERE c.is_active = TRUE ORDER BY c.name";
        return query(sql, this::mapRow);
    }

    public Cinema findById(int id) {
        return queryOne(BASE_SELECT + " WHERE c.id = ?", this::mapRow, id);
    }

    public int insert(Cinema c) {
        int id = insertAndGetId("INSERT INTO cinemas (name, address, city_id, is_active) VALUES (?, ?, ?, ?)",
                c.getName(), c.getAddress(), c.getCityId(), c.isActive());
        c.setId(id);
        return id;
    }

    public boolean update(Cinema c) {
        return executeUpdate("UPDATE cinemas SET name = ?, address = ?, city_id = ?, is_active = ? WHERE id = ?",
                c.getName(), c.getAddress(), c.getCityId(), c.isActive(), c.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE cinemas SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private Cinema mapRow(ResultSet rs) throws SQLException {
        Cinema c = new Cinema();
        c.setId(rs.getInt("id"));
        c.setName(rs.getString("name"));
        c.setAddress(rs.getString("address"));
        c.setCityId(getNullableInt(rs, "city_id"));
        c.setCityName(rs.getString("city_name"));
        c.setActive(rs.getBoolean("is_active"));
        return c;
    }
}
