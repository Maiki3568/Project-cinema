package com.cinema.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class Movie {
    private int id;
    private String title;
    private int durationMinutes;
    private String description;
    private LocalDate releaseDate;
    private String posterUrl;
    private MovieRating rating = MovieRating.P;
    private boolean active = true;
    private List<Genre> genres = new ArrayList<>();
    private double averageRating;
    private int reviewCount;

    public Movie() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public LocalDate getReleaseDate() { return releaseDate; }
    public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }

    public String getPosterUrl() { return posterUrl; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }

    public MovieRating getRating() { return rating; }
    public void setRating(MovieRating rating) { this.rating = rating; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public List<Genre> getGenres() { return genres; }
    public void setGenres(List<Genre> genres) { this.genres = genres != null ? genres : new ArrayList<>(); }

    public double getAverageRating() { return averageRating; }
    public void setAverageRating(double averageRating) { this.averageRating = averageRating; }

    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }

    public String getGenresDisplay() {
        return genres.stream().map(Genre::getName).collect(Collectors.joining(", "));
    }

    @Override
    public String toString() { return title; }
}
