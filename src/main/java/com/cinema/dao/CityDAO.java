package com.cinema.dao;

import com.cinema.model.City;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class CityDAO extends BaseDAO {
    public List<City> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? "SELECT * FROM cities ORDER BY name"
                : "SELECT * FROM cities WHERE is_active = TRUE ORDER BY name";
        return query(sql, this::mapRow);
    }

    public City findById(int id) {
        return queryOne("SELECT * FROM cities WHERE id = ?", this::mapRow, id);
    }

    public int insert(City city) {
        int id = insertAndGetId("INSERT INTO cities (name, is_active) VALUES (?, ?)", city.getName(), city.isActive());
        city.setId(id);
        return id;
    }

    public boolean update(City city) {
        return executeUpdate("UPDATE cities SET name = ?, is_active = ? WHERE id = ?",
                city.getName(), city.isActive(), city.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE cities SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private City mapRow(ResultSet rs) throws SQLException {
        return new City(rs.getInt("id"), rs.getString("name"), rs.getBoolean("is_active"));
    }
}
