package com.cinema.service;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.City;
import com.cinema.model.FoodItem;
import com.cinema.model.Movie;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Seat;
import com.cinema.model.SeatType;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.Staff;
import com.cinema.model.Theater;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.util.AppConfig;
import com.cinema.util.AuthorizationException;
import com.cinema.util.ConflictException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.ValidationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Targeted verification tests for Phase 3 fixes on `cinema_desktop_test`.
 */
class Phase3VerificationTest {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";

    private User admin;
    private User staff1;
    private User customer1;
    private Movie cyberMovie;
    private Showtime demoShowtime;
    private Theater screen1;
    private FoodItem popcornM;

    @BeforeAll
    static void initPool() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        DatabaseManager.initialize(AppConfig.forTest(TEST_DB_URL, user, password));
    }

    @AfterAll
    static void shutdownPool() {
        DatabaseManager.shutdown();
    }

    @BeforeEach
    void resetAndSeed() {
        User tempAdmin = null;
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            String[] tables = {
                "food_orders", "payments", "tickets", "bookings", "reviews",
                "showtime_seats", "showtimes", "movie_genres", "movies", "genres",
                "seats", "theaters", "staff", "cinemas", "cities",
                "food_items", "food", "promotions", "users"
            };
            for (String t : tables) st.executeUpdate("DELETE FROM " + t);
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        } catch (Exception e) {
            fail(e);
        }
        AppServices.SEED.seedDemoData();
        admin = AppServices.AUTH.login("admin", "admin1234");
        staff1 = AppServices.AUTH.login("staff1", "staff1234");
        customer1 = AppServices.AUTH.login("customer1", "user1234");
        cyberMovie = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false).get(0);
        demoShowtime = AppServices.SHOWTIME.findShowtimes(cyberMovie.getId(), null, null, LocalDate.now().plusDays(1), false, false)
                .stream().filter(s -> s.getStartTime().getHour() == 19 && "Screen 01".equals(s.getTheaterName()))
                .findFirst().orElseThrow();
        screen1 = AppServices.CATALOG.listTheaters(null, true).stream()
                .filter(t -> "Screen 01".equals(t.getName())).findFirst().orElseThrow();
        popcornM = AppServices.CATALOG.listFoodItems(true).stream()
                .filter(f -> "Bắp rang".equals(f.getFoodName()) && "M".equals(f.getSize())).findFirst().orElseThrow();
        assertNotNull(admin);
        assertEquals(tempAdmin, null);
    }

    @Test
    void l12_counterSaleRollsBackSeatsStockAndBookingOnPaymentFailure() throws Exception {
        ShowtimeSeat a1 = AppServices.SHOWTIME.getShowtimeSeats(demoShowtime.getId()).stream()
                .filter(s -> "A1".equals(s.getSeatLabel())).findFirst().orElseThrow();
        int stockBefore = getFoodStock(popcornM.getId());
        int bookingCountBefore = countTable("bookings");

        // Insufficient cash forces failure inside single transaction
        assertThrows(ValidationException.class, () -> AppServices.BOOKING.createAndPayCounterSale(
                staff1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(new BookingService.FoodSelection(popcornM.getId(), 2)),
                null, "Khách lẻ", "0901112222",
                PaymentMethod.CASH, new BigDecimal("50000")));

        ShowtimeSeat a1After = AppServices.SHOWTIME.getShowtimeSeats(demoShowtime.getId()).stream()
                .filter(s -> "A1".equals(s.getSeatLabel())).findFirst().orElseThrow();
        assertEquals(ShowtimeSeat.Status.AVAILABLE, a1After.getStatus());
        assertEquals(stockBefore, getFoodStock(popcornM.getId()));
        assertEquals(bookingCountBefore, countTable("bookings"));
    }

    @Test
    void l21_concurrentCreateOverlappingShowtimesAllowsExactlyOne() throws Exception {
        LocalDateTime start = LocalDate.now().plusDays(12).atTime(20, 0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        Runnable task = () -> {
            ready.countDown();
            try {
                go.await();
                AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                        start, new BigDecimal("95000"));
                success.incrementAndGet();
            } catch (ConflictException e) {
                conflicts.incrementAndGet();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        Future<?> f1 = pool.submit(task);
        Future<?> f2 = pool.submit(task);
        ready.await();
        go.countDown();
        f1.get();
        f2.get();
        pool.shutdown();

        assertEquals(1, success.get(), "Exactly one thread must succeed");
        assertEquals(1, conflicts.get(), "Exactly one thread must throw ConflictException");
    }

    @Test
    void l23_resetDemoDataRollsBackAndRestoresForeignKeyChecksOnFailure() throws Exception {
        AppServices.CATALOG.saveCity(admin, new City(0, "Đà Nẵng Marker", true));
        int citiesBefore = countTable("cities");
        int moviesBefore = countTable("movies");

        assertThrows(RuntimeException.class, () ->
                AppServices.SEED.resetDemoData(admin, () -> {
                    throw new RuntimeException("Simulated mid-reset crash");
                }));

        assertEquals(citiesBefore, countTable("cities"));
        assertEquals(moviesBefore, countTable("movies"));
        assertTrue(AppServices.CATALOG.listCities(true).stream()
                .anyMatch(c -> "Đà Nẵng Marker".equals(c.getName())));

        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT @@SESSION.foreign_key_checks")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1), "FOREIGN_KEY_CHECKS must always be restored to 1");
        }
    }

    @Test
    void l18_listStaffAndPromotionsRequireAdmin() {
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.listStaff(customer1, null));
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.listStaff(staff1, null));
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.listPromotions(customer1, null));
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.listPromotions(staff1, null));
        assertFalse(AppServices.CATALOG.listStaff(admin, null).isEmpty());
        assertFalse(AppServices.CATALOG.listPromotions(admin, null).isEmpty());
    }

    @Test
    void l19_saveStaffValidatesFieldsAndIsAtomic() {
        Staff s = new Staff();
        s.setFullName("Nhân viên Atomic");
        s.setEmail("bad-email");
        s.setRole("Thu ngân");
        s.setActive(true);
        assertThrows(ValidationException.class, () -> AppServices.CATALOG.saveStaff(admin, s, "staffnew", "password123"));

        s.setEmail("atomic@cinema.local");
        assertThrows(ValidationException.class, () -> AppServices.CATALOG.saveStaff(admin, s, "ab", "password123"));
        assertThrows(ValidationException.class, () -> AppServices.CATALOG.saveStaff(admin, s, "staffnew", "123"));

        // Successful atomic creation
        int staffId = AppServices.CATALOG.saveStaff(admin, s, "staffnew", "password123");
        assertTrue(staffId > 0);
        User created = AppServices.AUTH.login("staffnew", "password123");
        assertEquals(staffId, created.getStaffId());
    }

    @Test
    void l22_saveLayoutPreservesSingleVipSeatWithoutTurningWholeRowVip() {
        // Flip only A1 to VIP
        Seat a1 = AppServices.CATALOG.getSeatsByTheater(screen1.getId()).stream()
                .filter(s -> "A1".equals(s.getSeatLabel())).findFirst().orElseThrow();
        AppServices.CATALOG.updateSeatType(admin, a1.getId(), SeatType.VIP);

        // Apply layout keeping full VIP rows D,E,F and extra single VIP seat A1
        AppServices.CATALOG.saveSeatLayout(admin, screen1.getId(), 8, 10,
                Set.of("D", "E", "F"), Set.of(), Set.of("A1"));

        List<Seat> after = AppServices.CATALOG.getSeatsByTheater(screen1.getId());
        assertEquals(SeatType.VIP, after.stream().filter(s -> "A1".equals(s.getSeatLabel())).findFirst().orElseThrow().getSeatType());
        assertEquals(SeatType.REGULAR, after.stream().filter(s -> "A2".equals(s.getSeatLabel())).findFirst().orElseThrow().getSeatType());
    }

    @Test
    void l13_bookingRemainingSecondsComesFromDbClock() {
        ShowtimeSeat a2 = AppServices.SHOWTIME.getShowtimeSeats(demoShowtime.getId()).stream()
                .filter(s -> "A2".equals(s.getSeatLabel())).findFirst().orElseThrow();
        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a2.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        assertTrue(held.getRemainingSeconds() >= 295 && held.getRemainingSeconds() <= 300,
                "Expected DB remainingSeconds near 300, got " + held.getRemainingSeconds());
    }

    private int getFoodStock(int id) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT stock_quantity FROM food_items WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private int countTable(String table) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }
}
