package com.cinema.dao;

import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.MovieRating;
import com.cinema.util.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class MovieDAO extends BaseDAO {
    private final GenreDAO genreDAO = new GenreDAO();

    private static final String SELECT_WITH_STATS = """
            SELECT m.*,
              COALESCE((SELECT AVG(r.rating) FROM reviews r WHERE r.movie_id = m.id AND r.is_visible = TRUE), 0) AS avg_rating,
              (SELECT COUNT(*) FROM reviews r WHERE r.movie_id = m.id AND r.is_visible = TRUE) AS review_count
            FROM movies m
            """;

    public List<Movie> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? SELECT_WITH_STATS + " ORDER BY m.id DESC"
                : SELECT_WITH_STATS + " WHERE m.is_active = TRUE ORDER BY m.release_date DESC, m.id DESC";
        List<Movie> movies = query(sql, this::mapRow);
        attachGenres(movies);
        return movies;
    }

    public List<Movie> search(String title, Integer genreId, MovieRating rating, LocalDate showDate, boolean includeInactive) {
        StringBuilder sql = new StringBuilder(SELECT_WITH_STATS).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (!includeInactive) {
            sql.append(" AND m.is_active = TRUE ");
        }
        if (title != null && !title.isBlank()) {
            sql.append(" AND LOWER(m.title) LIKE ? ");
            params.add("%" + title.trim().toLowerCase() + "%");
        }
        if (genreId != null && genreId > 0) {
            sql.append(" AND EXISTS (SELECT 1 FROM movie_genres mg WHERE mg.movie_id = m.id AND mg.genre_id = ?) ");
            params.add(genreId);
        }
        if (rating != null) {
            sql.append(" AND m.rating = ? ");
            params.add(rating.getCode());
        }
        if (showDate != null) {
            sql.append(" AND EXISTS (SELECT 1 FROM showtimes st WHERE st.movie_id = m.id AND st.is_active = TRUE AND DATE(st.start_time) = ?) ");
            params.add(showDate);
        }
        sql.append(" ORDER BY m.release_date DESC, m.id DESC");
        List<Movie> movies = query(sql.toString(), this::mapRow, params.toArray());
        attachGenres(movies);
        return movies;
    }

    public Movie findById(int id) {
        Movie m = queryOne(SELECT_WITH_STATS + " WHERE m.id = ?", this::mapRow, id);
        if (m != null) {
            m.setGenres(genreDAO.findByMovieId(m.getId()));
        }
        return m;
    }

    public int insert(Movie m, List<Integer> genreIds) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                int id = insertAndGetId(conn, """
                        INSERT INTO movies (title, duration_minutes, description, release_date, poster_url, rating, is_active)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                        m.getTitle(), m.getDurationMinutes(), m.getDescription(), m.getReleaseDate(),
                        m.getPosterUrl(), m.getRating() != null ? m.getRating().getCode() : MovieRating.P.getCode(),
                        m.isActive());
                m.setId(id);
                replaceGenres(conn, id, genreIds);
                conn.commit();
                return id;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể thêm phim {}", m.getTitle(), e);
            throw new DataAccessException("Lỗi thêm phim: " + friendlyMessage(e), e);
        }
    }

    public boolean update(Movie m, List<Integer> genreIds) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                Integer oldDuration = queryOne(conn,
                        "SELECT duration_minutes FROM movies WHERE id = ? FOR UPDATE",
                        rs -> rs.getInt(1), m.getId());

                if (oldDuration != null && oldDuration != m.getDurationMinutes()) {
                    // Lock affected theaters in deterministic order to serialize against showtime creation
                    query(conn, """
                            SELECT id FROM theaters
                            WHERE id IN (SELECT DISTINCT theater_id FROM showtimes WHERE movie_id = ? AND start_time > NOW())
                            ORDER BY id FOR UPDATE
                            """, rs -> rs.getInt(1), m.getId());

                    // Validate that updating duration does not cause any overlap (including 15-min cleaning buffer)
                    int newDur = m.getDurationMinutes();
                    Integer conflictId = queryOne(conn, """
                            SELECT a.id FROM showtimes a
                            JOIN showtimes b ON a.theater_id = b.theater_id AND a.id <> b.id
                            WHERE a.movie_id = ?
                              AND a.start_time > NOW()
                              AND a.is_active = TRUE
                              AND b.is_active = TRUE
                              AND a.start_time < DATE_ADD(
                                    CASE WHEN b.movie_id = ? THEN DATE_ADD(b.start_time, INTERVAL ? MINUTE) ELSE b.end_time END,
                                    INTERVAL 15 MINUTE)
                              AND b.start_time < DATE_ADD(DATE_ADD(a.start_time, INTERVAL ? MINUTE), INTERVAL 15 MINUTE)
                            LIMIT 1
                            """, rs -> rs.getInt(1), m.getId(), m.getId(), newDur, newDur);
                    if (conflictId != null) {
                        throw new com.cinema.util.ConflictException(
                                "Không thể đổi thời lượng phim thành " + newDur
                                        + " phút vì gây trùng lịch suất chiếu tương lai (kể cả 15 phút dọn phòng).");
                    }
                    executeUpdate(conn,
                            "UPDATE showtimes SET end_time = DATE_ADD(start_time, INTERVAL ? MINUTE) WHERE movie_id = ? AND start_time > NOW()",
                            newDur, m.getId());
                }

                int updated = executeUpdate(conn, """
                        UPDATE movies
                        SET title = ?, duration_minutes = ?, description = ?, release_date = ?, poster_url = ?, rating = ?, is_active = ?
                        WHERE id = ?
                        """,
                        m.getTitle(), m.getDurationMinutes(), m.getDescription(), m.getReleaseDate(),
                        m.getPosterUrl(), m.getRating() != null ? m.getRating().getCode() : MovieRating.P.getCode(),
                        m.isActive(), m.getId());
                replaceGenres(conn, m.getId(), genreIds);
                conn.commit();
                return updated > 0;
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể cập nhật phim {}", m.getId(), e);
            throw new DataAccessException("Lỗi cập nhật phim: " + friendlyMessage(e), e);
        }
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE movies SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    public boolean hasShowtimes(int movieId) {
        Integer count = queryOne("SELECT COUNT(*) FROM showtimes WHERE movie_id = ?", rs -> rs.getInt(1), movieId);
        return count != null && count > 0;
    }

    private void replaceGenres(Connection conn, int movieId, List<Integer> genreIds) throws SQLException {
        executeUpdate(conn, "DELETE FROM movie_genres WHERE movie_id = ?", movieId);
        if (genreIds == null || genreIds.isEmpty()) return;
        try (PreparedStatement ps = conn.prepareStatement("INSERT INTO movie_genres (movie_id, genre_id) VALUES (?, ?)")) {
            for (Integer gid : genreIds) {
                if (gid != null && gid > 0) {
                    ps.setInt(1, movieId);
                    ps.setInt(2, gid);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private void attachGenres(List<Movie> movies) {
        for (Movie m : movies) {
            List<Genre> genres = genreDAO.findByMovieId(m.getId());
            m.setGenres(genres);
        }
    }

    private Movie mapRow(ResultSet rs) throws SQLException {
        Movie m = new Movie();
        m.setId(rs.getInt("id"));
        m.setTitle(rs.getString("title"));
        m.setDurationMinutes(rs.getInt("duration_minutes"));
        m.setDescription(rs.getString("description"));
        m.setReleaseDate(getLocalDate(rs, "release_date"));
        m.setPosterUrl(rs.getString("poster_url"));
        m.setRating(MovieRating.fromString(rs.getString("rating")));
        m.setActive(rs.getBoolean("is_active"));
        m.setAverageRating(rs.getDouble("avg_rating"));
        m.setReviewCount(rs.getInt("review_count"));
        return m;
    }
}
