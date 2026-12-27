package com.cinema.dao;

import com.cinema.model.Staff;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class StaffDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT s.*, u.username, c.name AS cinema_name
            FROM staff s
            LEFT JOIN users u ON u.id = s.user_id
            LEFT JOIN cinemas c ON c.id = s.cinema_id
            """;

    public List<Staff> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? BASE_SELECT + " ORDER BY s.id DESC"
                : BASE_SELECT + " WHERE s.is_active = TRUE ORDER BY s.full_name";
        return query(sql, this::mapRow);
    }

    public List<Staff> search(String keyword) {
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return query(BASE_SELECT + """
                WHERE s.full_name LIKE ? OR COALESCE(s.email,'') LIKE ? OR COALESCE(s.phone,'') LIKE ? OR COALESCE(u.username,'') LIKE ?
                ORDER BY s.id DESC
                """, this::mapRow, like, like, like, like);
    }

    public Staff findById(int id) {
        return queryOne(BASE_SELECT + " WHERE s.id = ?", this::mapRow, id);
    }

    public Staff findByUserId(int userId) {
        return queryOne(BASE_SELECT + " WHERE s.user_id = ?", this::mapRow, userId);
    }

    public int insert(Staff s) {
        int id = insertAndGetId("""
                INSERT INTO staff (user_id, cinema_id, full_name, email, phone, role, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                s.getUserId(), s.getCinemaId(), s.getFullName(), s.getEmail(),
                s.getPhone(), s.getRole(), s.isActive());
        s.setId(id);
        return id;
    }

    public int insert(java.sql.Connection conn, Staff s) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO staff (user_id, cinema_id, full_name, email, phone, role, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                s.getUserId(), s.getCinemaId(), s.getFullName(), s.getEmail(),
                s.getPhone(), s.getRole(), s.isActive());
        s.setId(id);
        return id;
    }

    public boolean update(Staff s) {
        return executeUpdate("""
                UPDATE staff SET user_id = ?, cinema_id = ?, full_name = ?, email = ?, phone = ?, role = ?, is_active = ?
                WHERE id = ?
                """,
                s.getUserId(), s.getCinemaId(), s.getFullName(), s.getEmail(),
                s.getPhone(), s.getRole(), s.isActive(), s.getId()) > 0;
    }

    public boolean update(java.sql.Connection conn, Staff s) throws SQLException {
        return executeUpdate(conn, """
                UPDATE staff SET user_id = ?, cinema_id = ?, full_name = ?, email = ?, phone = ?, role = ?, is_active = ?
                WHERE id = ?
                """,
                s.getUserId(), s.getCinemaId(), s.getFullName(), s.getEmail(),
                s.getPhone(), s.getRole(), s.isActive(), s.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE staff SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    public boolean setActiveWithUser(int staffId, boolean active) {
        try (java.sql.Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                Integer userId = queryOne(conn, "SELECT user_id FROM staff WHERE id = ? FOR UPDATE",
                        rs -> getNullableInt(rs, "user_id"), staffId);
                int updated = executeUpdate(conn, "UPDATE staff SET is_active = ? WHERE id = ?", active, staffId);
                if (updated > 0 && userId != null) {
                    executeUpdate(conn, "UPDATE users SET is_active = ? WHERE id = ?", active, userId);
                }
                conn.commit();
                return updated > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể cập nhật trạng thái nhân viên {}", staffId, e);
            throw new com.cinema.util.DataAccessException("Lỗi cập nhật trạng thái nhân viên: " + friendlyMessage(e), e);
        }
    }

    private Staff mapRow(ResultSet rs) throws SQLException {
        Staff s = new Staff();
        s.setId(rs.getInt("id"));
        s.setUserId(getNullableInt(rs, "user_id"));
        s.setUsername(rs.getString("username"));
        s.setCinemaId(getNullableInt(rs, "cinema_id"));
        s.setCinemaName(rs.getString("cinema_name"));
        s.setFullName(rs.getString("full_name"));
        s.setEmail(rs.getString("email"));
        s.setPhone(rs.getString("phone"));
        s.setRole(rs.getString("role"));
        s.setActive(rs.getBoolean("is_active"));
        return s;
    }
}
