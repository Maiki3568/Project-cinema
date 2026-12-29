package com.cinema.dao;

import com.cinema.model.MovieRating;
import com.cinema.model.ScreenType;
import com.cinema.model.Showtime;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ShowtimeDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT st.*,
              t.name AS theater_name, t.screen_type,
              c.id AS cinema_id, c.name AS cinema_name,
              ct.name AS city_name,
              m.title AS movie_title, m.duration_minutes, m.rating AS movie_rating, m.poster_url AS movie_poster,
              (SELECT COUNT(*) FROM showtime_seats ss WHERE ss.showtime_id = st.id AND ss.status = 'AVAILABLE') AS available_seats,
              (SELECT COUNT(*) FROM showtime_seats ss WHERE ss.showtime_id = st.id) AS total_seats
            FROM showtimes st
            JOIN theaters t ON t.id = st.theater_id
            JOIN cinemas c ON c.id = t.cinema_id
            LEFT JOIN cities ct ON ct.id = c.city_id
            JOIN movies m ON m.id = st.movie_id
            """;

    public List<Showtime> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? BASE_SELECT + " ORDER BY st.start_time DESC"
                : BASE_SELECT + " WHERE st.is_active = TRUE ORDER BY st.start_time ASC";
        return query(sql, this::mapRow);
    }

    public List<Showtime> findByFilter(Integer movieId, Integer cinemaId, Integer theaterId, LocalDate date, boolean onlyUpcoming, boolean includeInactive) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (!includeInactive) {
            sql.append(" AND st.is_active = TRUE AND m.is_active = TRUE AND t.is_active = TRUE AND c.is_active = TRUE AND COALESCE(ct.is_active, TRUE) = TRUE ");
        }
        if (movieId != null && movieId > 0) {
            sql.append(" AND st.movie_id = ? ");
            params.add(movieId);
        }
        if (cinemaId != null && cinemaId > 0) {
            sql.append(" AND c.id = ? ");
            params.add(cinemaId);
        }
        if (theaterId != null && theaterId > 0) {
            sql.append(" AND st.theater_id = ? ");
            params.add(theaterId);
        }
        if (date != null) {
            sql.append(" AND DATE(st.start_time) = ? ");
            params.add(date);
        }
        if (onlyUpcoming) {
            sql.append(" AND st.start_time > NOW() ");
        }
        sql.append(" ORDER BY st.start_time ASC, c.name, t.name");
        return query(sql.toString(), this::mapRow, params.toArray());
    }

    public Showtime findById(int id) {
        return queryOne(BASE_SELECT + " WHERE st.id = ?", this::mapRow, id);
    }

    public Showtime findById(Connection conn, int id) throws SQLException {
        return queryOne(conn, BASE_SELECT + " WHERE st.id = ?", this::mapRow, id);
    }

    /**
     * Checks overlap with [startTime, endTime + bufferMinutes] on the same theater.
     * Existing showtime occupies [existing.start_time, existing.end_time + bufferMinutes].
     */
    public Showtime findConflicting(Connection conn, int theaterId, LocalDateTime startTime, LocalDateTime endTime,
                                    int bufferMinutes, Integer excludeShowtimeId) throws SQLException {
        LocalDateTime newBlockEnd = endTime.plusMinutes(bufferMinutes);
        StringBuilder sql = new StringBuilder(BASE_SELECT)
                .append(" WHERE st.theater_id = ? AND st.is_active = TRUE ")
                .append(" AND st.start_time < ? AND DATE_ADD(st.end_time, INTERVAL ? MINUTE) > ? ");
        List<Object> params = new ArrayList<>();
        params.add(theaterId);
        params.add(newBlockEnd);
        params.add(bufferMinutes);
        params.add(startTime);
        if (excludeShowtimeId != null && excludeShowtimeId > 0) {
            sql.append(" AND st.id <> ? ");
            params.add(excludeShowtimeId);
        }
        sql.append(" LIMIT 1");
        return queryOne(conn, sql.toString(), this::mapRow, params.toArray());
    }

    public int insert(Connection conn, Showtime st) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO showtimes (start_time, end_time, base_price, theater_id, movie_id, is_active)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                st.getStartTime(), st.getEndTime(), st.getBasePrice(),
                st.getTheaterId(), st.getMovieId(), st.isActive());
        st.setId(id);
        return id;
    }

    public boolean update(Connection conn, Showtime st) throws SQLException {
        return executeUpdate(conn, """
                UPDATE showtimes SET start_time = ?, end_time = ?, base_price = ?, theater_id = ?, movie_id = ?, is_active = ?
                WHERE id = ?
                """,
                st.getStartTime(), st.getEndTime(), st.getBasePrice(),
                st.getTheaterId(), st.getMovieId(), st.isActive(), st.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE showtimes SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    public boolean setActive(Connection conn, int id, boolean active) throws SQLException {
        return executeUpdate(conn, "UPDATE showtimes SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    public boolean hasBookings(int showtimeId) {
        Integer cnt = queryOne("""
                SELECT COUNT(*) FROM tickets t
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                WHERE ss.showtime_id = ?
                """, rs -> rs.getInt(1), showtimeId);
        return cnt != null && cnt > 0;
    }

    public boolean hasBookings(Connection conn, int showtimeId) throws SQLException {
        Integer cnt = queryOne(conn, """
                SELECT COUNT(*) FROM tickets t
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                WHERE ss.showtime_id = ?
                """, rs -> rs.getInt(1), showtimeId);
        return cnt != null && cnt > 0;
    }

    public void lockTheater(Connection conn, int theaterId) throws SQLException {
        queryOne(conn, "SELECT id FROM theaters WHERE id = ? FOR UPDATE", rs -> rs.getInt(1), theaterId);
    }

    public LocalDateTime getDbNow(Connection conn) throws SQLException {
        return queryOne(conn, "SELECT NOW() AS db_now", rs -> getLocalDateTime(rs, "db_now"));
    }

    public boolean hasStarted(Connection conn, int showtimeId) throws SQLException {
        Integer started = queryOne(conn,
                "SELECT CASE WHEN start_time <= NOW() THEN 1 ELSE 0 END FROM showtimes WHERE id = ?",
                rs -> rs.getInt(1), showtimeId);
        return started != null && started == 1;
    }

    public boolean isFullyActive(Connection conn, int showtimeId) throws SQLException {
        Integer cnt = queryOne(conn, """
                SELECT COUNT(*) FROM showtimes st
                JOIN movies m ON m.id = st.movie_id
                JOIN theaters t ON t.id = st.theater_id
                JOIN cinemas c ON c.id = t.cinema_id
                LEFT JOIN cities ct ON ct.id = c.city_id
                WHERE st.id = ?
                  AND st.is_active = TRUE
                  AND m.is_active = TRUE
                  AND t.is_active = TRUE
                  AND c.is_active = TRUE
                  AND COALESCE(ct.is_active, TRUE) = TRUE
                """, rs -> rs.getInt(1), showtimeId);
        return cnt != null && cnt > 0;
    }

    public int deleteHard(int showtimeId) {
        return executeUpdate("DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    public int deleteHard(Connection conn, int showtimeId) throws SQLException {
        return executeUpdate(conn, "DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    private Showtime mapRow(ResultSet rs) throws SQLException {
        Showtime st = new Showtime();
        st.setId(rs.getInt("id"));
        st.setStartTime(getLocalDateTime(rs, "start_time"));
        st.setEndTime(getLocalDateTime(rs, "end_time"));
        st.setBasePrice(rs.getBigDecimal("base_price"));
        st.setTheaterId(rs.getInt("theater_id"));
        st.setTheaterName(rs.getString("theater_name"));
        st.setScreenType(ScreenType.fromString(rs.getString("screen_type")));
        st.setCinemaId(rs.getInt("cinema_id"));
        st.setCinemaName(rs.getString("cinema_name"));
        st.setCityName(rs.getString("city_name"));
        st.setMovieId(rs.getInt("movie_id"));
        st.setMovieTitle(rs.getString("movie_title"));
        st.setMovieDurationMinutes(rs.getInt("duration_minutes"));
        st.setMovieRating(MovieRating.fromString(rs.getString("movie_rating")));
        st.setMoviePosterUrl(rs.getString("movie_poster"));
        st.setAvailableSeats(rs.getInt("available_seats"));
        st.setTotalSeats(rs.getInt("total_seats"));
        st.setActive(rs.getBoolean("is_active"));
        return st;
    }
}
