package com.cinema.service;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.FoodItem;
import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.Staff;
import com.cinema.model.Theater;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.util.AppConfig;
import com.cinema.util.AuthorizationException;
import com.cinema.util.ConflictException;
import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.ValidationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Logic Audit reproduction test suite against `cinema_desktop_test`.
 * Tests for confirmed bugs assert the EXPECTED business rule and therefore FAIL
 * while the bug still exists in `src/main`.
 * Never touches `cinema_desktop`.
 */
class LogicAuditTest {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";

    private User admin;
    private User staff1;
    private User customer1;
    private User customer2;
    private Movie cyberMovie;
    private Showtime demoShowtime;
    private Theater screen1;
    private Theater screen2;
    private FoodItem popcornM;

    @BeforeAll
    static void initPool() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(TEST_DB_URL, user, password);
        DatabaseManager.initialize(cfg);
    }

    @AfterAll
    static void shutdownPool() {
        DatabaseManager.shutdown();
    }

    @BeforeEach
    void resetAndSeed() throws Exception {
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

        cyberMovie = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false).get(0);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        demoShowtime = AppServices.SHOWTIME.findShowtimes(cyberMovie.getId(), null, null, tomorrow, false, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19 && "Screen 01".equals(s.getTheaterName()))
                .findFirst().orElseThrow();

        List<Theater> theaters = AppServices.CATALOG.listTheaters(null, true);
        screen1 = theaters.stream().filter(t -> "Screen 01".equals(t.getName())).findFirst().orElseThrow();
        screen2 = theaters.stream().filter(t -> t.getName().startsWith("Screen 02")).findFirst().orElseThrow();
        popcornM = AppServices.CATALOG.listFoodItems(true).stream()
                .filter(f -> "Bắp rang".equals(f.getFoodName()) && "M".equals(f.getSize()))
                .findFirst().orElseThrow();
    }

    private ShowtimeSeat seatByLabel(int showtimeId, String label) {
        return AppServices.SHOWTIME.getShowtimeSeats(showtimeId).stream()
                .filter(s -> label.equals(s.getSeatLabel()))
                .findFirst().orElseThrow();
    }

    @Test
    void bug04_N05_updateShowtimeShouldRejectChangesWhenHasBookingsAndNotLeaveOrphanTheaterSeats() throws Exception {
        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.VNPAY, null);

        LocalDateTime safeTime = LocalDate.now().plusDays(12).atTime(15, 0);
        assertThrows(ConflictException.class,
                () -> AppServices.SHOWTIME.updateShowtime(admin, demoShowtime.getId(),
                        cyberMovie.getId(), screen2.getId(), safeTime, new BigDecimal("120000"), true),
                "N05: Không được phép đổi phòng/giờ/giá suất chiếu đã có vé; thực tế code vẫn cho sửa và trộn ghế 2 phòng");
    }

    @Test
    void bug05_N06_saveLayoutShouldSyncFutureShowtimeSeats() throws Exception {
        // Shrink Screen 01 from 8x10 to 6x8 and make row C VIP
        AppServices.CATALOG.saveSeatLayout(admin, screen1.getId(), 6, 8, Set.of("C", "D", "E", "F"), Set.of());

        try (Connection conn = DatabaseManager.getConnection()) {
            // Check no inactive seats remain active/available in future demo showtime
            try (PreparedStatement ps = conn.prepareStatement("""
                    SELECT COUNT(*) FROM showtime_seats ss
                    JOIN seats s ON s.id = ss.seat_id
                    WHERE ss.showtime_id = ? AND s.is_active = 0
                    """)) {
                ps.setInt(1, demoShowtime.getId());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    assertEquals(0, rs.getInt(1),
                            "N06: Suất tương lai vẫn chứa ghế đã bị bỏ khỏi sơ đồ phòng (H1..H10, G1..G10, cột 9..10)");
                }
            }
            // Check VIP surcharge synced for row C
            try (PreparedStatement ps = conn.prepareStatement("""
                    SELECT ss.price_modifier FROM showtime_seats ss
                    JOIN seats s ON s.id = ss.seat_id
                    WHERE ss.showtime_id = ? AND s.row_label = 'C' AND s.seat_number = 1
                    """)) {
                ps.setInt(1, demoShowtime.getId());
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(0, PricingService.VIP_SURCHARGE.compareTo(rs.getBigDecimal(1)),
                            "N06: Hàng C đã đổi sang VIP nhưng showtime_seats tương lai vẫn price_modifier = 0");
                }
            }
        }
    }

    @Test
    void bug06_N08_deactivatedMovieOrTheaterOrCinemaMustNotBeBookable() {
        // Deactivate movie Cyber Horizon 2099
        AppServices.MOVIE.setMovieActive(admin, cyberMovie.getId(), false);

        List<Showtime> listed = AppServices.SHOWTIME.findShowtimes(
                cyberMovie.getId(), null, null, LocalDate.now().plusDays(1), false, false);
        assertTrue(listed.isEmpty(),
                "N08: Phim đã ngừng chiếu nhưng findShowtimes(includeInactive=false) vẫn trả về suất chiếu");

        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        assertThrows(ValidationException.class,
                () -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                        customer1, demoShowtime.getId(),
                        List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                        List.of(), null, false, null, null),
                "N08: Phim đã ngừng chiếu nhưng vẫn đặt vé thành công");
    }

    @Test
    void bug07_N09_deactivatedShowtimeMustNotAllowPaymentOrCheckIn() {
        // Part A: PENDING booking paid after showtime is deactivated
        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        Booking pending = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        AppServices.SHOWTIME.deleteOrDeactivate(admin, demoShowtime.getId());

        assertThrows(ConflictException.class,
                () -> AppServices.BOOKING.payBooking(customer1, pending.getId(), PaymentMethod.VNPAY, null),
                "N09: Suất chiếu đã ngừng hoạt động nhưng đơn PENDING vẫn thanh toán được");

        // Part B: Check-in on deactivated showtime
        Integer todayShowtimeId = AppServices.SHOWTIME.findShowtimes(null, null, null, LocalDate.now(), false, false).stream()
                .filter(s -> "Midnight in the City".equals(s.getMovieTitle()) && s.getStartTime().getHour() == 20)
                .map(Showtime::getId).findFirst().orElseThrow();
        AppServices.SHOWTIME.deleteOrDeactivate(admin, todayShowtimeId);

        CheckInService.CheckInResult res = AppServices.CHECKIN.checkIn(staff1, "DEMO-CHECKIN");
        assertNotEquals(CheckInService.CheckInStatus.VALID, res.status(),
                "N09: Suất chiếu đã ngừng nhưng vé DEMO-CHECKIN vẫn soát ra VALID");
    }

    @Test
    void bug08_N11_lockedOrDemotedUserMustBeBlockedImmediatelyInActiveSession() {
        User staleCustomer = AppServices.AUTH.login("customer1", "user1234");
        User staleStaff = AppServices.AUTH.login("staff1", "staff1234");

        // Admin locks customer1 and demotes staff1 while both keep their in-memory User objects
        AppServices.CATALOG.setUserActive(admin, staleCustomer.getId(), false);
        AppServices.CATALOG.updateUserRole(admin, staleStaff.getId(), UserRole.CUSTOMER);

        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        assertThrows(AuthorizationException.class,
                () -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                        staleCustomer, demoShowtime.getId(),
                        List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                        List.of(), null, false, null, null),
                "N11: Tài khoản đã bị khóa nhưng phiên cũ vẫn đặt vé được");

        assertThrows(AuthorizationException.class,
                () -> AppServices.CHECKIN.checkIn(staleStaff, "DEMO-CHECKIN"),
                "N11: Nhân viên đã bị hạ quyền CUSTOMER nhưng phiên cũ vẫn soát vé được");
    }

    @Test
    void bug09_payBookingMustRejectAfterShowtimeHasStarted() throws Exception {
        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        Booking pending = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);

        // Simulate time advancing past showtime start while still inside the 5-minute hold
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE showtimes SET start_time = DATE_SUB(NOW(), INTERVAL 5 MINUTE) WHERE id = ?")) {
            ps.setInt(1, demoShowtime.getId());
            ps.executeUpdate();
        }

        assertThrows(ConflictException.class,
                () -> AppServices.BOOKING.payBooking(customer1, pending.getId(), PaymentMethod.VNPAY, null),
                "BUG-09: Đã quá giờ bắt đầu chiếu nhưng đơn PENDING vẫn thanh toán thành công");
    }

    @Test
    void bug12_N10_deactivatedStaffMustNotLoginOrSeeAllCinemas() {
        assertNotNull(staff1.getStaffId());
        assertNotNull(staff1.getStaffCinemaId());
        AppServices.CATALOG.setStaffActive(admin, staff1.getStaffId(), false);

        assertThrows(ValidationException.class,
                () -> AppServices.AUTH.login("staff1", "staff1234"),
                "N10: Nhân viên đã ngừng hoạt động phải bị khóa tài khoản và không đăng nhập được");
    }

    @Test
    void bug13_N12_concurrentStockDecrementMustNotBeOverwrittenByStaleFoodUpdate() throws Exception {
        int initialStock = popcornM.getStockQuantity();
        FoodItem staleCopy = AppServices.CATALOG.listFoodItems(false).stream()
                .filter(f -> f.getId() == popcornM.getId()).findFirst().orElseThrow();

        // Customer buys 3 Popcorn M -> DB stock drops by 3
        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(new BookingService.FoodSelection(popcornM.getId(), 3)),
                null, false, null, null);

        // Admin edits price using stale form copy carrying old stockQuantity
        staleCopy.setPrice(new BigDecimal("55000"));
        AppServices.CATALOG.saveFoodItem(admin, staleCopy);

        int stockAfter = AppServices.CATALOG.listFoodItems(false).stream()
                .filter(f -> f.getId() == popcornM.getId()).findFirst().orElseThrow().getStockQuantity();
        assertEquals(initialStock - 3, stockAfter,
                "N12: Cập nhật giá món bắp nước bằng form cũ đã ghi đè tồn kho từ "
                        + (initialStock - 3) + " ngược về " + stockAfter);
    }

    @Test
    void bug15a_N15_createShowtimeMustRejectPastStartTime() {
        LocalDateTime pastTime = LocalDate.now().minusDays(10).atTime(10, 0);
        assertThrows(ValidationException.class,
                () -> AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                        pastTime, new BigDecimal("90000")),
                "N15a: ShowtimeService cho phép tạo suất chiếu ở thời điểm quá khứ");
    }

    @Test
    void bug15b_N15_concurrentCreateOverlappingShowtimeMustAllowOnlyOne() throws Exception {
        int overlapCount = 0;
        for (int attempt = 0; attempt < 5; attempt++) {
            LocalDateTime start = LocalDate.now().plusDays(10 + attempt).atTime(20, 0);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            AtomicInteger ok = new AtomicInteger();

            Runnable task = () -> {
                ready.countDown();
                try {
                    go.await();
                    AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                            start, new BigDecimal("90000"));
                    ok.incrementAndGet();
                } catch (ConflictException | DataAccessException ignored) {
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

            if (ok.get() > 1) {
                overlapCount++;
                break;
            }
        }
        assertEquals(0, overlapCount,
                "N15b: Hai admin tạo suất trùng giờ đồng thời đã cùng lọt qua kiểm tra trùng giờ!");
    }

    @Test
    void bug16_N16_updateMovieDurationMustSyncFutureShowtimeEndTime() throws Exception {
        List<Integer> genreIds = cyberMovie.getGenres().stream().map(Genre::getId).toList();
        cyberMovie.setDurationMinutes(170);
        AppServices.MOVIE.updateMovie(admin, cyberMovie, genreIds);

        Showtime reloaded = AppServices.SHOWTIME.getById(demoShowtime.getId());
        long diffMin = java.time.Duration.between(reloaded.getStartTime(), reloaded.getEndTime()).toMinutes();
        assertEquals(170, diffMin,
                "N16: Đã đổi thời lượng phim từ 140 lên 170 phút nhưng end_time suất tương lai vẫn lệch (chênh " + diffMin + " phút)");
    }

    @Test
    void bug18_catalogServiceSensitiveReadsMustRequireAdminActor() {
        List<Method> listStaffMethods = Arrays.stream(CatalogService.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("listStaff")).toList();
        boolean listStaffRequiresUser = listStaffMethods.stream()
                .allMatch(m -> m.getParameterCount() > 0 && m.getParameterTypes()[0] == User.class);

        List<Method> listPromoMethods = Arrays.stream(CatalogService.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("listPromotions")).toList();
        boolean listPromoRequiresUser = listPromoMethods.stream()
                .allMatch(m -> m.getParameterCount() > 0 && m.getParameterTypes()[0] == User.class);

        assertTrue(listStaffRequiresUser && listPromoRequiresUser,
                "BUG-18: CatalogService.listStaff(String) và listPromotions(String) thiếu tham số User actor / kiểm tra quyền ADMIN");
    }

    @Test
    void bug19_saveStaffShouldValidateUsernameLength() {
        Staff s = new Staff();
        s.setFullName("Nhân viên test");
        s.setEmail("nvtest@cinema.local");
        s.setPhone("0911111111");
        s.setRole("Thu ngân");
        s.setActive(true);
        assertThrows(ValidationException.class,
                () -> AppServices.CATALOG.saveStaff(admin, s, "ab", "12345678"),
                "BUG-19: saveStaff chấp nhận username 2 ký tự ('ab') vi phạm quy tắc >= 5 ký tự");
    }

    @Test
    void bug20_dashboardOccupancyShouldExcludeInactiveShowtimes() {
        LocalDate from = LocalDate.now().plusDays(1);
        LocalDate to = LocalDate.now().plusDays(1);
        double before = AppServices.REPORT.getDashboardSummary(admin, from, to).occupancyRate();

        // Add a brand-new showtime tomorrow with 0 sold seats, then deactivate it
        int newStId = AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                LocalDate.now().plusDays(1).atTime(22, 0), new BigDecimal("90000"));
        // Force deactivate by simulating a booking first or directly updating is_active=0
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE showtimes SET is_active = FALSE WHERE id = ?")) {
            ps.setInt(1, newStId);
            ps.executeUpdate();
        } catch (Exception e) {
            fail(e);
        }

        // First sell 1 seat on demoShowtime so before/after > 0
        ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
        Booking b = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        AppServices.BOOKING.payBooking(customer1, b.getId(), PaymentMethod.VNPAY, null);

        double withInactive = AppServices.REPORT.getDashboardSummary(admin, from, to).occupancyRate();
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM showtimes WHERE id = ?")) {
            ps.setInt(1, newStId);
            ps.executeUpdate();
        } catch (Exception e) {
            fail(e);
        }
        double withoutInactive = AppServices.REPORT.getDashboardSummary(admin, from, to).occupancyRate();
        assertEquals(withoutInactive, withInactive, 0.0001,
                "BUG-20: Tỷ lệ lấp đầy tính cả suất đã ngừng (có suất ngừng=" + withInactive + "%, bỏ suất ngừng=" + withoutInactive + "%)");
    }

    @Test
    void bug23_N18_mixedDbNowAndJavaNowFailsWhenDbSessionIsUtc() throws Exception {
        java.util.TimeZone originalTz = java.util.TimeZone.getDefault();
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
            ShowtimeSeat a1 = seatByLabel(demoShowtime.getId(), "A1");
            Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                    customer1, demoShowtime.getId(),
                    List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                    List.of(), null, false, null, null);
            long remaining = held.getRemainingSeconds();
            assertTrue(remaining >= 290 && remaining <= 300,
                    "N18: Khi JVM chạy UTC (DB giữ time_zone=+07:00), remainingSeconds từ DB phải trong [290, 300] nhưng là " + remaining);
        } finally {
            java.util.TimeZone.setDefault(originalTz);
        }
    }

    @Test
    void bug30_concurrentRefundAndCheckInCheck() throws Exception {
        // 23:30 today is guaranteed conflict-free on Screen 01 and > 2h away at daytime run
        LocalDateTime laterToday = LocalDate.now().atTime(23, 30);
        if (laterToday.isBefore(LocalDateTime.now().plusHours(2).plusMinutes(5))) {
            return;
        }
        int stId = AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                laterToday, new BigDecimal("90000"));
        boolean bothSucceeded = false;
        boolean deadlockOrError = false;
        String detail = "";

        for (int i = 1; i <= 3; i++) {
            ShowtimeSeat seat = seatByLabel(stId, "A" + i);
            Booking held = AppServices.BOOKING.holdSeatsAndCreateBooking(
                    customer1, stId,
                    List.of(new BookingService.SeatSelection(seat.getSeatId(), TicketType.ADULT)),
                    List.of(), null, false, null, null);
            Booking paid = AppServices.BOOKING.payBooking(customer1, held.getId(), PaymentMethod.VNPAY, null);
            String ticketCode = paid.getTickets().get(0).getTicketCode();

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            AtomicBoolean refunded = new AtomicBoolean();
            AtomicBoolean checkedIn = new AtomicBoolean();
            AtomicReference<Throwable> err = new AtomicReference<>();

            Future<?> f1 = pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    Booking r = AppServices.BOOKING.cancelOrRefundBooking(customer1, paid.getId());
                    refunded.set(r.getPaymentStatus() == BookingStatus.REFUNDED);
                } catch (ConflictException ignored) {
                } catch (Throwable t) {
                    err.set(t);
                }
            });
            Future<?> f2 = pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    CheckInService.CheckInResult r = AppServices.CHECKIN.checkIn(staff1, ticketCode);
                    checkedIn.set(r.status() == CheckInService.CheckInStatus.VALID);
                } catch (Throwable t) {
                    err.set(t);
                }
            });
            ready.await();
            go.countDown();
            f1.get();
            f2.get();
            pool.shutdown();

            if (refunded.get() && checkedIn.get()) {
                bothSucceeded = true;
                detail = "Cả refund lẫn check-in cùng thành công ở vòng " + i;
                break;
            }
            if (err.get() != null) {
                deadlockOrError = true;
                detail = err.get().getClass().getSimpleName() + ": " + err.get().getMessage();
                break;
            }
        }
        assertFalse(bothSucceeded || deadlockOrError, "BUG-30: " + detail);
    }

    @Test
    void verifyNotABug_midnightShowtimeAndStockRollback() throws Exception {
        // 1. Overnight showtime conflict detection
        LocalDate d = LocalDate.now().plusDays(15);
        LocalDateTime lateStart = d.atTime(23, 30); // Cyber Horizon 140m -> ends next day 01:50 (+15m buffer -> 02:05)
        AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(), lateStart, new BigDecimal("90000"));
        assertThrows(ConflictException.class,
                () -> AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen1.getId(),
                        d.plusDays(1).atTime(1, 0), new BigDecimal("90000")));

        // 2. Rollback restores seat when food stock is insufficient
        ShowtimeSeat a7 = seatByLabel(demoShowtime.getId(), "A7");
        assertThrows(ConflictException.class,
                () -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                        customer1, demoShowtime.getId(),
                        List.of(new BookingService.SeatSelection(a7.getSeatId(), TicketType.ADULT)),
                        List.of(new BookingService.FoodSelection(popcornM.getId(), 999999)),
                        null, false, null, null));
        assertEquals(ShowtimeSeat.Status.AVAILABLE, seatByLabel(demoShowtime.getId(), "A7").getStatus());
    }
}
