package com.cinema.service;

import com.cinema.dao.GenreDAO;
import com.cinema.dao.MovieDAO;
import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.MovieRating;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;
import com.cinema.util.ValidationException;

import java.time.LocalDate;
import java.util.List;

public class MovieService {
    private final MovieDAO movieDAO = new MovieDAO();
    private final GenreDAO genreDAO = new GenreDAO();

    public List<Movie> listActiveMovies() {
        return movieDAO.findAll(false);
    }

    public List<Movie> searchMovies(String title, Integer genreId, MovieRating rating, LocalDate showDate, boolean includeInactive) {
        return movieDAO.search(title, genreId, rating, showDate, includeInactive);
    }

    public Movie getMovieDetail(int id) {
        return movieDAO.findById(id);
    }

    public List<Genre> listActiveGenres() {
        return genreDAO.findAll(false);
    }

    public int createMovie(User actor, Movie movie, List<Integer> genreIds) {
        AuthorizationService.requireAdmin(actor);
        validateMovie(movie);
        return movieDAO.insert(movie, genreIds);
    }

    public void updateMovie(User actor, Movie movie, List<Integer> genreIds) {
        AuthorizationService.requireAdmin(actor);
        validateMovie(movie);
        movieDAO.update(movie, genreIds);
    }

    public void setMovieActive(User actor, int movieId, boolean active) {
        AuthorizationService.requireAdmin(actor);
        movieDAO.setActive(movieId, active);
    }

    private void validateMovie(Movie m) {
        if (m == null) throw new ValidationException("Thông tin phim không hợp lệ.");
        if (m.getTitle() == null || m.getTitle().isBlank()) {
            throw new ValidationException("Tên phim không được để trống.");
        }
        if (m.getDurationMinutes() <= 0 || m.getDurationMinutes() > 600) {
            throw new ValidationException("Thời lượng phim phải từ 1 đến 600 phút.");
        }
        if (m.getRating() == null) {
            m.setRating(MovieRating.P);
        }
    }
}
