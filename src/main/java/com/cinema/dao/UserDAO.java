package com.cinema.dao;

import com.cinema.model.User;
import com.cinema.model.UserRole;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class UserDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT u.*, s.id AS staff_id, s.cinema_id AS staff_cinema_id, c.name AS staff_cinema_name
            FROM users u
            LEFT JOIN staff s ON s.user_id = u.id AND s.is_active = TRUE
            LEFT JOIN cinemas c ON c.id = s.cinema_id
            """;

    public List<User> findAll() {
        return query(BASE_SELECT + " ORDER BY u.id DESC", this::mapRow);
    }

    public List<User> search(String keyword) {
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return query(BASE_SELECT + """
                WHERE u.username LIKE ? OR u.email LIKE ? OR COALESCE(u.full_name, '') LIKE ? OR COALESCE(u.phone, '') LIKE ?
                ORDER BY u.id DESC
                """, this::mapRow, like, like, like, like);
    }

    public User findById(int id) {
        return queryOne(BASE_SELECT + " WHERE u.id = ?", this::mapRow, id);
    }

    public User findByUsername(String username) {
        return queryOne(BASE_SELECT + " WHERE u.username = ?", this::mapRow, username);
    }

    public User findByUsername(java.sql.Connection conn, String username) throws SQLException {
        return queryOne(conn, BASE_SELECT + " WHERE u.username = ?", this::mapRow, username);
    }

    public User findByEmail(String email) {
        return queryOne(BASE_SELECT + " WHERE u.email = ?", this::mapRow, email);
    }

    public User findByEmail(java.sql.Connection conn, String email) throws SQLException {
        return queryOne(conn, BASE_SELECT + " WHERE u.email = ?", this::mapRow, email);
    }

    public int insert(User u) {
        int id = insertAndGetId("""
                INSERT INTO users (username, email, password_hash, full_name, phone, role, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                u.getUsername(), u.getEmail(), u.getPasswordHash(),
                u.getFullName(), u.getPhone(),
                u.getRole() != null ? u.getRole().name() : UserRole.CUSTOMER.name(),
                u.isActive());
        u.setId(id);
        return id;
    }

    public int insert(java.sql.Connection conn, User u) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO users (username, email, password_hash, full_name, phone, role, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                u.getUsername(), u.getEmail(), u.getPasswordHash(),
                u.getFullName(), u.getPhone(),
                u.getRole() != null ? u.getRole().name() : UserRole.CUSTOMER.name(),
                u.isActive());
        u.setId(id);
        return id;
    }

    public boolean updateProfile(User u) {
        return executeUpdate("""
                UPDATE users SET email = ?, full_name = ?, phone = ? WHERE id = ?
                """, u.getEmail(), u.getFullName(), u.getPhone(), u.getId()) > 0;
    }

    public boolean updatePassword(int userId, String passwordHash) {
        return executeUpdate("UPDATE users SET password_hash = ? WHERE id = ?", passwordHash, userId) > 0;
    }

    public boolean updateRole(int userId, UserRole role) {
        return executeUpdate("UPDATE users SET role = ? WHERE id = ?", role.name(), userId) > 0;
    }

    public boolean updateActive(int userId, boolean active) {
        return executeUpdate("UPDATE users SET is_active = ? WHERE id = ?", active, userId) > 0;
    }

    public boolean updateActive(Connection conn, int userId, boolean active) throws SQLException {
        return executeUpdate(conn, "UPDATE users SET is_active = ? WHERE id = ?", active, userId) > 0;
    }

    private User mapRow(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getInt("id"));
        u.setUsername(rs.getString("username"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setFullName(rs.getString("full_name"));
        u.setPhone(rs.getString("phone"));
        u.setRole(UserRole.fromString(rs.getString("role")));
        u.setActive(rs.getBoolean("is_active"));
        u.setCreatedAt(getLocalDateTime(rs, "created_at"));
        u.setStaffId(getNullableInt(rs, "staff_id"));
        u.setStaffCinemaId(getNullableInt(rs, "staff_cinema_id"));
        u.setStaffCinemaName(rs.getString("staff_cinema_name"));
        return u;
    }
}
