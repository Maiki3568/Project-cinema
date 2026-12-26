package com.cinema.app;

import com.cinema.service.AuthService;
import com.cinema.service.BookingService;
import com.cinema.service.CatalogService;
import com.cinema.service.CheckInService;
import com.cinema.service.DatabaseSeedService;
import com.cinema.service.MovieService;
import com.cinema.service.ReportService;
import com.cinema.service.ReviewService;
import com.cinema.service.ShowtimeService;

/** Central service locator for the desktop application. */
public final class AppServices {
    public static final AuthService AUTH = new AuthService();
    public static final MovieService MOVIE = new MovieService();
    public static final ShowtimeService SHOWTIME = new ShowtimeService();
    public static final BookingService BOOKING = new BookingService();
    public static final CheckInService CHECKIN = new CheckInService();
    public static final ReviewService REVIEW = new ReviewService();
    public static final CatalogService CATALOG = new CatalogService();
    public static final ReportService REPORT = new ReportService();
    public static final DatabaseSeedService SEED = new DatabaseSeedService();

    private AppServices() {}
}
