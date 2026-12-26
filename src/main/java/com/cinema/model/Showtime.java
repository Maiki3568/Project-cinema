package com.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Showtime {
    private int id;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private BigDecimal basePrice;
    private int theaterId;
    private String theaterName;
    private ScreenType screenType;
    private int cinemaId;
    private String cinemaName;
    private String cityName;
    private int movieId;
    private String movieTitle;
    private int movieDurationMinutes;
    private MovieRating movieRating;
    private String moviePosterUrl;
    private int availableSeats;
    private int totalSeats;
    private boolean active = true;

    public Showtime() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }

    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }

    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal basePrice) { this.basePrice = basePrice; }

    public int getTheaterId() { return theaterId; }
    public void setTheaterId(int theaterId) { this.theaterId = theaterId; }

    public String getTheaterName() { return theaterName; }
    public void setTheaterName(String theaterName) { this.theaterName = theaterName; }

    public ScreenType getScreenType() { return screenType; }
    public void setScreenType(ScreenType screenType) { this.screenType = screenType; }

    public int getCinemaId() { return cinemaId; }
    public void setCinemaId(int cinemaId) { this.cinemaId = cinemaId; }

    public String getCinemaName() { return cinemaName; }
    public void setCinemaName(String cinemaName) { this.cinemaName = cinemaName; }

    public String getCityName() { return cityName; }
    public void setCityName(String cityName) { this.cityName = cityName; }

    public int getMovieId() { return movieId; }
    public void setMovieId(int movieId) { this.movieId = movieId; }

    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }

    public int getMovieDurationMinutes() { return movieDurationMinutes; }
    public void setMovieDurationMinutes(int movieDurationMinutes) { this.movieDurationMinutes = movieDurationMinutes; }

    public MovieRating getMovieRating() { return movieRating; }
    public void setMovieRating(MovieRating movieRating) { this.movieRating = movieRating; }

    public String getMoviePosterUrl() { return moviePosterUrl; }
    public void setMoviePosterUrl(String moviePosterUrl) { this.moviePosterUrl = moviePosterUrl; }

    public int getAvailableSeats() { return availableSeats; }
    public void setAvailableSeats(int availableSeats) { this.availableSeats = availableSeats; }

    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public boolean hasStarted() {
        return startTime != null && !startTime.isAfter(LocalDateTime.now());
    }
}
