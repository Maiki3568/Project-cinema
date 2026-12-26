package com.cinema.dao;

import com.cinema.model.ScreenType;
import com.cinema.model.Theater;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class TheaterDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT t.*, c.name AS cinema_name, ct.name AS city_name
            FROM theaters t
            LEFT JOIN cinemas c ON c.id = t.cinema_id
            LEFT JOIN cities ct ON ct.id = c.city_id
            """;

    public List<Theater> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? BASE_SELECT + " ORDER BY c.name, t.name"
                : BASE_SELECT + " WHERE t.is_active = TRUE ORDER BY c.name, t.name";
        return query(sql, this::mapRow);
    }

    public List<Theater> findByCinemaId(int cinemaId, boolean includeInactive) {
        String sql = includeInactive
                ? BASE_SELECT + " WHERE t.cinema_id = ? ORDER BY t.name"
                : BASE_SELECT + " WHERE t.cinema_id = ? AND t.is_active = TRUE ORDER BY t.name";
        return query(sql, this::mapRow, cinemaId);
    }

    public Theater findById(int id) {
        return queryOne(BASE_SELECT + " WHERE t.id = ?", this::mapRow, id);
    }

    public int insert(Theater t) {
        int id = insertAndGetId("""
                INSERT INTO theaters (name, total_seats, screen_type, cinema_id, is_active)
                VALUES (?, ?, ?, ?, ?)
                """,
                t.getName(), t.getTotalSeats(),
                t.getScreenType() != null ? t.getScreenType().name() : ScreenType.STANDARD.name(),
                t.getCinemaId(), t.isActive());
        t.setId(id);
        return id;
    }

    public boolean update(Theater t) {
        return executeUpdate("""
                UPDATE theaters SET name = ?, total_seats = ?, screen_type = ?, cinema_id = ?, is_active = ?
                WHERE id = ?
                """,
                t.getName(), t.getTotalSeats(),
                t.getScreenType() != null ? t.getScreenType().name() : ScreenType.STANDARD.name(),
                t.getCinemaId(), t.isActive(), t.getId()) > 0;
    }

    public boolean updateTotalSeats(int theaterId, int totalSeats) {
        return executeUpdate("UPDATE theaters SET total_seats = ? WHERE id = ?", totalSeats, theaterId) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE theaters SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private Theater mapRow(ResultSet rs) throws SQLException {
        Theater t = new Theater();
        t.setId(rs.getInt("id"));
        t.setName(rs.getString("name"));
        t.setTotalSeats(rs.getInt("total_seats"));
        t.setScreenType(ScreenType.fromString(rs.getString("screen_type")));
        t.setCinemaId(getNullableInt(rs, "cinema_id"));
        t.setCinemaName(rs.getString("cinema_name"));
        t.setCityName(rs.getString("city_name"));
        t.setActive(rs.getBoolean("is_active"));
        return t;
    }
}
