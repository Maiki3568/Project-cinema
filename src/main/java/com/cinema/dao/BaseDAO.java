package com.cinema.dao;

import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Base DAO helper that NEVER swallows SQL exceptions (fixes legacy bug #9).
 */
public abstract class BaseDAO {
    protected final Logger log = LoggerFactory.getLogger(getClass());

    @FunctionalInterface
    protected interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    protected Connection getConnection() throws SQLException {
        return DatabaseManager.getConnection();
    }

    protected <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
                return list;
            }
        } catch (SQLException e) {
            log.error("SQL query failed: {}", sql, e);
            throw new DataAccessException("Lỗi truy vấn dữ liệu: " + friendlyMessage(e), e);
        }
    }

    protected <T> List<T> query(Connection conn, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            setParams(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
                return list;
            }
        }
    }

    protected <T> T queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = query(sql, mapper, params);
        return list.isEmpty() ? null : list.get(0);
    }

    protected <T> T queryOne(Connection conn, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> list = query(conn, sql, mapper, params);
        return list.isEmpty() ? null : list.get(0);
    }

    protected int executeUpdate(String sql, Object... params) {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setParams(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            log.error("SQL update failed: {}", sql, e);
            throw new DataAccessException("Lỗi cập nhật dữ liệu: " + friendlyMessage(e), e);
        }
    }

    protected int executeUpdate(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            setParams(ps, params);
            return ps.executeUpdate();
        }
    }

    protected int insertAndGetId(String sql, Object... params) {
        try (Connection conn = getConnection()) {
            return insertAndGetId(conn, sql, params);
        } catch (SQLException e) {
            log.error("SQL insert failed: {}", sql, e);
            throw new DataAccessException("Lỗi thêm dữ liệu: " + friendlyMessage(e), e);
        }
    }

    protected int insertAndGetId(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setParams(ps, params);
            int affected = ps.executeUpdate();
            if (affected == 0) return -1;
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) return rs.getInt(1);
                return -1;
            }
        }
    }

    protected void setParams(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p instanceof LocalDate ld) {
                ps.setDate(i + 1, Date.valueOf(ld));
            } else if (p instanceof LocalDateTime ldt) {
                ps.setTimestamp(i + 1, Timestamp.valueOf(ldt));
            } else {
                ps.setObject(i + 1, p);
            }
        }
    }

    protected static LocalDate getLocalDate(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }

    protected static LocalDateTime getLocalDateTime(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toLocalDateTime();
    }

    protected static Integer getNullableInt(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    protected static String friendlyMessage(SQLException e) {
        if (e.getErrorCode() == 1062) return "Dữ liệu bị trùng lặp.";
        if (e.getErrorCode() == 1451 || e.getErrorCode() == 1452) return "Dữ liệu đang được tham chiếu ở bảng khác.";
        return e.getMessage();
    }
}
