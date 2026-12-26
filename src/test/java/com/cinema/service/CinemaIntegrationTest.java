package com.cinema.service;

import com.cinema.app.AppServices;
import com.cinema.dao.ReportDAO;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.City;
import com.cinema.model.FoodItem;
import com.cinema.model.Movie;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.util.AppConfig;
import com.cinema.util.AuthorizationException;
import com.cinema.util.ConflictException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.ExcelExportUtil;
import com.cinema.util.FormatUtil;
import com.cinema.util.PdfExportUtil;
import com.cinema.util.ValidationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full end-to-end integration tests running against `cinema_desktop_test` database.
 * Covers pricing, promo rules, concurrency double-booking guard, expiry release,
 * cancel/refund + resell, showtime 15-min cleaning buffer, RBAC, login/register,
 * check-in, reviews, and Vietnamese PDF/Excel exports.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CinemaIntegrationTest {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";

    private static User admin;
    private static User staff1;
    private static User customer1;
    private static User customer2;
    private static Showtime demoShowtime;
    private static FoodItem popcornM;
    private static FoodItem popcornS;

    @BeforeAll
    static void setUpDatabase() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(TEST_DB_URL, user, password);
        DatabaseManager.initialize(cfg);

        // Truncate and re-seed fresh demo data
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            String[] tables = {
                "food_orders", "payments", "tickets", "bookings", "reviews",
                "showtime_seats", "showtimes", "movie_genres", "movies", "genres",
                "seats", "theaters", "staff", "cinemas", "cities",
                "food_items", "food", "promotions", "users"
            };
            for (String t : tables) {
                st.executeUpdate("TRUNCATE TABLE " + t);
            }
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        AppServices.SEED.seedDemoData();

        admin = AppServices.AUTH.login("admin", "admin1234");
        staff1 = AppServices.AUTH.login("staff1", "staff1234");
        customer1 = AppServices.AUTH.login("customer1", "user1234");
        customer2 = AppServices.AUTH.login("customer2", "user1234");

        // Locate demo showtime: Cyber Horizon 2099 tomorrow 19:00, Cinema Central, Screen 01, base 100,000
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<Movie> cyberList = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false);
        assertFalse(cyberList.isEmpty(), "Demo movie Cyber Horizon 2099 must exist");
        int cyberId = cyberList.get(0).getId();

        demoShowtime = AppServices.SHOWTIME.findShowtimes(cyberId, null, null, tomorrow, false, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19 && s.getStartTime().getMinute() == 0
                        && "Cinema Central".equals(s.getCinemaName())
                        && "Screen 01".equals(s.getTheaterName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Demo showtime Cyber Horizon 2099 tomorrow 19:00 Screen 01 not found"));

        List<FoodItem> foods = AppServices.CATALOG.listFoodItems(true);
        popcornM = foods.stream().filter(f -> "Bắp rang".equals(f.getFoodName()) && "M".equals(f.getSize())).findFirst().orElseThrow();
        popcornS = foods.stream().filter(f -> "Bắp rang".equals(f.getFoodName()) && "S".equals(f.getSize())).findFirst().orElseThrow();
    }

    @AfterAll
    static void tearDown() {
        DatabaseManager.shutdown();
    }

    private ShowtimeSeat seatByLabel(int showtimeId, String label) {
        return AppServices.SHOWTIME.getShowtimeSeats(showtimeId).stream()
                .filter(s -> label.equals(s.getSeatLabel()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Seat not found: " + label));
    }

    @Test
    @Order(1)
    void loginAndRegistrationValidation() {
        assertEquals("ADMIN", admin.getRole().name());
        assertEquals("STAFF", staff1.getRole().name());
        assertEquals("CUSTOMER", customer1.getRole().name());
        assertNotNull(staff1.getStaffId(), "staff1 must be linked to a staff profile");

        assertThrows(ValidationException.class, () -> AppServices.AUTH.login("customer1", "wrongpass"));
        assertThrows(ValidationException.class, () -> AppServices.AUTH.login("nonexistent", "12345678"));

        // Invalid registrations
        assertThrows(ValidationException.class, () -> AppServices.AUTH.register("abc", "a@b.com", "12345678", "12345678", "Short", null));
        assertThrows(ValidationException.class, () -> AppServices.AUTH.register("validuser", "bademail", "12345678", "12345678", "Bad Email", null));
        assertThrows(ValidationException.class, () -> AppServices.AUTH.register("validuser", "v@example.com", "short", "short", "Short PW", null));
        assertThrows(ValidationException.class, () -> AppServices.AUTH.register("customer1", "unique@example.com", "12345678", "12345678", "Dup User", null));
        assertThrows(ValidationException.class, () -> AppServices.AUTH.register("newuser99", "customer1@cinema.local", "12345678", "12345678", "Dup Email", null));

        // Valid registration + login
        User reg = AppServices.AUTH.register("testuser99", "testuser99@example.com", "Password123", "Password123", "Test User", "0912345678");
        assertTrue(reg.getId() > 0);
        User loggedIn = AppServices.AUTH.login("testuser99", "Password123");
        assertEquals("testuser99", loggedIn.getUsername());
    }

    @Test
    @Order(2)
    void demoShowtimeSampleBookingMatches225500AndPreventsDoublePay() {
        assertEquals(0, new BigDecimal("100000").compareTo(demoShowtime.getBasePrice()));
        assertEquals(80, demoShowtime.getAvailableSeats(), "Demo showtime must start with 0 sold seats");

        // Expired promo rejected
        assertThrows(ValidationException.class, () -> AppServices.BOOKING.validatePromotionCode("HETHAN"));

        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        ShowtimeSeat d1 = seatByLabel(demoShowtime.getId(), "D1");
        assertEquals("A", a1.getRowLabel(), "row_label must never be null/empty (bug #2)");
        assertEquals("D", d1.getRowLabel());

        // Hold A1 (ADULT: 100,000) + D1 (CHILD+VIP: 95,000) + GIAM10 + 1 Popcorn M (50,000)
        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1,
                demoShowtime.getId(),
                List.of(
                        new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT),
                        new BookingService.SeatSelection(d1.getSeatId(), TicketType.CHILD)
                ),
                List.of(new BookingService.FoodSelection(popcornM.getId(), 1)),
                "GIAM10",
                false, null, null);

        assertEquals(BookingStatus.PENDING, held.getPaymentStatus());
        assertEquals(0, new BigDecimal("195000").compareTo(held.getTicketSubtotal()));
        assertEquals(0, new BigDecimal("19500").compareTo(held.getDiscountAmount()));
        assertEquals(0, new BigDecimal("50000").compareTo(held.getFoodSubtotal()));
        assertEquals(0, new BigDecimal("225500").compareTo(held.getTotalAmount()));
        assertEquals("225.500 ₫", FormatUtil.money(held.getTotalAmount()));

        // Pay once succeeds
        Booking paid = AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.VNPAY, null);
        assertEquals(BookingStatus.PAID, paid.getPaymentStatus());

        // Double pay rejected inside transaction (bug #10)
        assertThrows(ConflictException.class,
                () -> AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.MOMO, null));
    }

    @Test
    @Order(3)
    void concurrentBookingSameSeatOnlyOneSucceeds() throws Exception {
        ShowtimeSeat a2 = seatByLabel(demoShowtime.getId(), "A2");
        ExecutorService exec = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        Future<?> f1 = exec.submit(() -> attemptHold(customer1, a2.getSeatId(), ready, go, successCount, conflictCount));
        Future<?> f2 = exec.submit(() -> attemptHold(customer2, a2.getSeatId(), ready, go, successCount, conflictCount));

        ready.await();
        go.countDown();
        f1.get();
        f2.get();
        exec.shutdown();

        assertEquals(1, successCount.get(), "Exactly one thread should reserve seat A2");
        assertEquals(1, conflictCount.get(), "Exactly one thread should receive ConflictException");
    }

    private void attemptHold(User u, int seatId, CountDownLatch ready, CountDownLatch go,
                             AtomicInteger success, AtomicInteger conflict) {
        ready.countDown();
        try {
            go.await();
            AppServices.BOOKING.holdSeatsAndCreateBooking(
                    u, demoShowtime.getId(),
                    List.of(new BookingService.SeatSelection(seatId, TicketType.ADULT)),
                    List.of(), null, false, null, null);
            success.incrementAndGet();
        } catch (ConflictException e) {
            conflict.incrementAndGet();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @Order(4)
    void expiredHoldReleasesSeatsAndRestoresStock() throws Exception {
        int stockBefore = getFoodStock(popcornS.getId());
        ShowtimeSeat a3 = seatByLabel(demoShowtime.getId(), "A3");

        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a3.getSeatId(), TicketType.ADULT)),
                List.of(new BookingService.FoodSelection(popcornS.getId(), 2)),
                null, false, null, null);

        assertEquals(stockBefore - 2, getFoodStock(popcornS.getId()), "Food stock must decrement on hold");

        // Force expiration in DB
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE bookings SET expires_at = DATE_SUB(NOW(), INTERVAL 1 MINUTE) WHERE id = ?")) {
            ps.setInt(1, held.getId());
            ps.executeUpdate();
        }

        int expired = AppServices.BOOKING.expireOverdueBookings();
        assertTrue(expired >= 1);

        Booking after = AppServices.BOOKING.getBookingDetail(customer1, held.getId());
        assertEquals(BookingStatus.EXPIRED, after.getPaymentStatus());
        assertEquals(stockBefore, getFoodStock(popcornS.getId()), "Food stock must be restored on expiry");
        assertEquals(ShowtimeSeat.Status.AVAILABLE, seatByLabel(demoShowtime.getId(), "A3").getStatus());

        // Another customer can now book A3
        Booking rebook = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer2, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a3.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        assertEquals(BookingStatus.PENDING, rebook.getPaymentStatus());
    }

    @Test
    @Order(5)
    void cancelPaidBookingRefundsAndAllowsResellWhileKeepingHistory() throws Exception {
        int stockBefore = getFoodStock(popcornS.getId());
        ShowtimeSeat a4 = seatByLabel(demoShowtime.getId(), "A4");

        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a4.getSeatId(), TicketType.ADULT)),
                List.of(new BookingService.FoodSelection(popcornS.getId(), 1)),
                null, false, null, null);
        Booking paid = AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.BANKING, null);
        String oldTicketCode = paid.getTickets().get(0).getTicketCode();

        // Refund (showtime is tomorrow 19:00, > 2h away)
        Booking refunded = AppServices.BOOKING.cancelOrRefundBooking(customer1, paid.getId());
        assertEquals(BookingStatus.REFUNDED, refunded.getPaymentStatus());
        assertEquals(stockBefore, getFoodStock(popcornS.getId()), "Food stock must be restored on refund");
        assertEquals(ShowtimeSeat.Status.AVAILABLE, seatByLabel(demoShowtime.getId(), "A4").getStatus());

        // Old ticket history still preserved with active_seat_flag = NULL
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT active_seat_flag FROM tickets WHERE ticket_code = ?")) {
            ps.setString(1, oldTicketCode);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Old ticket history row must remain");
                assertNull(rs.getObject("active_seat_flag"), "active_seat_flag must be NULL so seat can be resold");
            }
        }

        // Resell same seat A4 to customer2
        Booking resellHeld = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer2, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a4.getSeatId(), TicketType.SENIOR)),
                List.of(), null, false, null, null);
        Booking resellPaid = AppServices.BOOKING.payBooking(customer2, resellHeld.getId(), PaymentMethod.MOMO, null);
        assertEquals(BookingStatus.PAID, resellPaid.getPaymentStatus());
    }

    @Test
    @Order(6)
    void showtimeOverlapWith15MinBufferRejected() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        int movieId = demoShowtime.getMovieId();
        int theaterId = demoShowtime.getTheaterId();

        // Cyber Horizon 2099 is 140 min: 19:00 -> 21:20, plus 15 min buffer -> 21:35
        LocalDateTime overlapping = tomorrow.atTime(21, 25);
        assertThrows(ConflictException.class, () ->
                AppServices.SHOWTIME.createShowtime(admin, movieId, theaterId, overlapping, new BigDecimal("95000")));

        // Exactly at 21:35 is allowed (no overlap)
        LocalDateTime validAfterBuffer = tomorrow.atTime(21, 35);
        int createdId = AppServices.SHOWTIME.createShowtime(admin, movieId, theaterId, validAfterBuffer, new BigDecimal("95000"));
        assertTrue(createdId > 0);
    }

    @Test
    @Order(7)
    void roleBasedAuthorizationEnforcedAtServiceLayer() {
        City c = new City(0, "Đà Nẵng", true);
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.saveCity(customer1, c));
        assertThrows(AuthorizationException.class, () -> AppServices.CATALOG.saveCity(staff1, c));
        assertThrows(AuthorizationException.class, () -> AppServices.SHOWTIME.createShowtime(
                customer1, demoShowtime.getMovieId(), demoShowtime.getTheaterId(),
                LocalDateTime.now().plusDays(5).withHour(10).withMinute(0), new BigDecimal("90000")));
        assertThrows(AuthorizationException.class, () -> AppServices.REPORT.getDashboardSummary(
                customer1, LocalDate.now().minusDays(7), LocalDate.now()));
        assertThrows(AuthorizationException.class, () -> AppServices.SEED.resetDemoData(staff1));
        assertThrows(AuthorizationException.class, () -> AppServices.CHECKIN.checkIn(customer1, "DEMO-CHECKIN"));

        // Customer cannot pay with CASH
        ShowtimeSeat a5 = seatByLabel(demoShowtime.getId(), "A5");
        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a5.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        assertThrows(AuthorizationException.class,
                () -> AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.CASH, new BigDecimal("200000")));

        // Customer2 cannot read or cancel customer1's booking
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.getBookingDetail(customer2, held.getId()));
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.cancelOrRefundBooking(customer2, held.getId()));
        // Clean up customer1 hold
        AppServices.BOOKING.cancelOrRefundBooking(customer1, held.getId());
    }

    @Test
    @Order(8)
    void checkInDemoTicketAndEdgeCases() {
        CheckInService.CheckInResult valid = AppServices.CHECKIN.checkIn(staff1, "DEMO-CHECKIN");
        assertEquals(CheckInService.CheckInStatus.VALID, valid.status());

        CheckInService.CheckInResult dup = AppServices.CHECKIN.checkIn(staff1, "DEMO-CHECKIN");
        assertEquals(CheckInService.CheckInStatus.ALREADY_USED, dup.status());

        // Tomorrow's ticket -> WRONG_DATE
        ShowtimeSeat a6 = seatByLabel(demoShowtime.getId(), "A6");
        Booking tomHeld = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a6.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        Booking tomPaid = AppServices.BOOKING.payBooking(customer1, tomHeld.getId(), PaymentMethod.VNPAY, null);
        String tomCode = tomPaid.getTickets().get(0).getTicketCode();
        assertEquals(CheckInService.CheckInStatus.WRONG_DATE, AppServices.CHECKIN.checkIn(staff1, tomCode).status());

        // Cancelled/refunded ticket -> CANCELLED
        AppServices.BOOKING.cancelOrRefundBooking(customer1, tomPaid.getId());
        assertEquals(CheckInService.CheckInStatus.CANCELLED, AppServices.CHECKIN.checkIn(staff1, tomCode).status());
    }

    @Test
    @Order(9)
    void reviewEligibilityAndUniqueness() {
        int grandId = AppServices.MOVIE.searchMovies("The Grand Adventure", null, null, null, false).get(0).getId();

        // customer1 has a PAID booking for yesterday's showtime of The Grand Adventure
        assertTrue(AppServices.REVIEW.canReview(customer1, grandId));
        AppServices.REVIEW.submitReview(customer1, grandId, 5, "Phim phiêu lưu tuyệt vời!");
        assertThrows(ConflictException.class, () -> AppServices.REVIEW.submitReview(customer1, grandId, 4, "Đánh giá lần 2"));

        // customer2 did NOT watch yesterday's Grand Adventure showtime
        assertFalse(AppServices.REVIEW.canReview(customer2, grandId));
        assertThrows(ValidationException.class, () -> AppServices.REVIEW.submitReview(customer2, grandId, 3, "Chưa xem"));
    }

    @Test
    @Order(10)
    void pdfAndExcelExportSmokeTest() throws Exception {
        File dir = new File("target/test-exports");
        assertTrue(dir.mkdirs() || dir.exists());

        // Pick one of customer1's bookings
        Booking b = AppServices.BOOKING.getMyBookings(customer1).get(0);
        Booking full = AppServices.BOOKING.getBookingDetail(customer1, b.getId());

        File ticketPdf = new File(dir, "ticket-test.pdf");
        PdfExportUtil.exportBookingTicketPdf(full, ticketPdf);
        byte[] ticketBytes = Files.readAllBytes(ticketPdf.toPath());
        assertTrue(ticketBytes.length > 1000);
        assertEquals("%PDF", new String(ticketBytes, 0, 4));

        LocalDate from = LocalDate.now().minusDays(29);
        LocalDate to = LocalDate.now();
        List<ReportDAO.RevenueRow> byDate = AppServices.REPORT.getRevenueByDate(admin, from, to);
        List<ReportDAO.RevenueRow> byMovie = AppServices.REPORT.getRevenueByMovie(admin, from, to);
        List<ReportDAO.RevenueRow> byCinema = AppServices.REPORT.getRevenueByCinema(admin, from, to);

        File reportPdf = new File(dir, "report-test.pdf");
        PdfExportUtil.exportRevenueReportPdf(from, to, byDate, byMovie, byCinema, reportPdf);
        byte[] repBytes = Files.readAllBytes(reportPdf.toPath());
        assertTrue(repBytes.length > 1000);
        assertEquals("%PDF", new String(repBytes, 0, 4));

        File reportXlsx = new File(dir, "report-test.xlsx");
        ExcelExportUtil.exportRevenueReportExcel(from, to, byDate, byMovie, byCinema, reportXlsx);
        byte[] xlsxBytes = Files.readAllBytes(reportXlsx.toPath());
        assertTrue(xlsxBytes.length > 1000);
        assertEquals("PK", new String(xlsxBytes, 0, 2));
    }

    private int getFoodStock(int foodItemId) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT stock_quantity FROM food_items WHERE id = ?")) {
            ps.setInt(1, foodItemId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }
}
