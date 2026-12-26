package com.cinema.dao;

import com.cinema.model.Review;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class ReviewDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT r.*, u.username, COALESCE(NULLIF(u.full_name, ''), u.username) AS user_display,
              m.title AS movie_title
            FROM reviews r
            JOIN users u ON u.id = r.user_id
            JOIN movies m ON m.id = r.movie_id
            """;

    public List<Review> findByMovieId(int movieId, boolean onlyVisible) {
        String sql = BASE_SELECT + " WHERE r.movie_id = ? "
                + (onlyVisible ? " AND r.is_visible = TRUE " : "") + " ORDER BY r.created_at DESC";
        return query(sql, this::mapRow, movieId);
    }

    public List<Review> findAll(Integer movieId, Boolean visibleFilter) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1 ");
        java.util.List<Object> params = new java.util.ArrayList<>();
        if (movieId != null && movieId > 0) {
            sql.append(" AND r.movie_id = ? ");
            params.add(movieId);
        }
        if (visibleFilter != null) {
            sql.append(" AND r.is_visible = ? ");
            params.add(visibleFilter);
        }
        sql.append(" ORDER BY r.created_at DESC");
        return query(sql.toString(), this::mapRow, params.toArray());
    }

    public Review findByUserAndMovie(int userId, int movieId) {
        return queryOne(BASE_SELECT + " WHERE r.user_id = ? AND r.movie_id = ?", this::mapRow, userId, movieId);
    }

    public boolean hasWatchedPaidMovie(int userId, int movieId) {
        Integer cnt = queryOne("""
                SELECT COUNT(*) FROM bookings b
                JOIN tickets t ON t.booking_id = b.id
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                JOIN showtimes st ON st.id = ss.showtime_id
                WHERE b.user_id = ? AND st.movie_id = ? AND b.payment_status = 'PAID' AND st.start_time <= NOW()
                """, rs -> rs.getInt(1), userId, movieId);
        return cnt != null && cnt > 0;
    }

    public int insert(Review r) {
        int id = insertAndGetId("""
                INSERT INTO reviews (user_id, movie_id, rating, comment, is_visible)
                VALUES (?, ?, ?, ?, ?)
                """, r.getUserId(), r.getMovieId(), r.getRating(), r.getComment(), r.isVisible());
        r.setId(id);
        return id;
    }

    public boolean setVisible(int id, boolean visible) {
        return executeUpdate("UPDATE reviews SET is_visible = ? WHERE id = ?", visible, id) > 0;
    }

    private Review mapRow(ResultSet rs) throws SQLException {
        Review r = new Review();
        r.setId(rs.getInt("id"));
        r.setUserId(rs.getInt("user_id"));
        r.setUsername(rs.getString("username"));
        r.setUserDisplayName(rs.getString("user_display"));
        r.setMovieId(rs.getInt("movie_id"));
        r.setMovieTitle(rs.getString("movie_title"));
        r.setRating(rs.getInt("rating"));
        r.setComment(rs.getString("comment"));
        r.setVisible(rs.getBoolean("is_visible"));
        r.setCreatedAt(getLocalDateTime(rs, "created_at"));
        return r;
    }
}
