package com.cinema.dao;

import com.cinema.model.Genre;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class GenreDAO extends BaseDAO {
    public List<Genre> findAll(boolean includeInactive) {
        String sql = includeInactive
                ? "SELECT * FROM genres ORDER BY name"
                : "SELECT * FROM genres WHERE is_active = TRUE ORDER BY name";
        return query(sql, this::mapRow);
    }

    public List<Genre> search(String keyword) {
        String like = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return query("SELECT * FROM genres WHERE name LIKE ? OR COALESCE(description,'') LIKE ? ORDER BY name",
                this::mapRow, like, like);
    }

    public List<Genre> findByMovieId(int movieId) {
        return query("""
                SELECT g.* FROM genres g
                JOIN movie_genres mg ON mg.genre_id = g.id
                WHERE mg.movie_id = ?
                ORDER BY g.name
                """, this::mapRow, movieId);
    }

    public int insert(Genre g) {
        int id = insertAndGetId("INSERT INTO genres (name, description, is_active) VALUES (?, ?, ?)",
                g.getName(), g.getDescription(), g.isActive());
        g.setId(id);
        return id;
    }

    public boolean update(Genre g) {
        return executeUpdate("UPDATE genres SET name = ?, description = ?, is_active = ? WHERE id = ?",
                g.getName(), g.getDescription(), g.isActive(), g.getId()) > 0;
    }

    public boolean setActive(int id, boolean active) {
        return executeUpdate("UPDATE genres SET is_active = ? WHERE id = ?", active, id) > 0;
    }

    private Genre mapRow(ResultSet rs) throws SQLException {
        return new Genre(rs.getInt("id"), rs.getString("name"),
                rs.getString("description"), rs.getBoolean("is_active"));
    }
}
