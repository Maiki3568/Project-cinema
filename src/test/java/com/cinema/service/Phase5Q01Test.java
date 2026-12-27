package com.cinema.service;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.Movie;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.Staff;
import com.cinema.model.Theater;
import com.cinema.model.Ticket;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.util.AppConfig;
import com.cinema.util.AuthorizationException;
import com.cinema.util.DatabaseManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Q01 verification: STAFF may only operate on bookings, counter sales, check-ins, and lookups
 * belonging to their assigned cinema (read from DB). ADMIN has all-cinema access.
 * STAFF without an assigned cinema is denied. Personal self-bookings remain accessible online.
 */
class Phase5Q01Test {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";

    private User admin;
    private User staffA;     // staff1 -> Cinema Central
    private User customer1;
    private User customer2;
    private Showtime stCinemaA; // Screen 01 (Cinema Central)
    private Showtime stCinemaB; // Screen 03 (Cinema Westlake)
    private Showtime stCinemaBToday; // Screen 03 today (for check-in test)
    private int cinemaBId;

    @BeforeAll
    static void initDb() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(TEST_DB_URL, user, password);
        DatabaseManager.initialize(cfg);
    }

    @AfterAll
    static void closeDb() {
        DatabaseManager.shutdown();
    }

    @BeforeEach
    void reset() throws Exception {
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
                st.executeUpdate("DELETE FROM " + t);
            }
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        AppServices.SEED.seedDemoData();

        admin = AppServices.AUTH.login("admin", "admin1234");
        staffA = AppServices.AUTH.login("staff1", "staff1234");
        customer1 = AppServices.AUTH.login("customer1", "user1234");
        customer2 = AppServices.AUTH.login("customer2", "user1234");

        Movie cyber = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false).get(0);
        Theater screen1 = AppServices.CATALOG.listTheaters(null, false).stream()
                .filter(t -> "Screen 01".equals(t.getName()) && "Cinema Central".equals(t.getCinemaName()))
                .findFirst().orElseThrow();
        Theater screen3 = AppServices.CATALOG.listTheaters(null, false).stream()
                .filter(t -> "Screen 03 (3D)".equals(t.getName()) && "Cinema Westlake".equals(t.getCinemaName()))
                .findFirst().orElseThrow();
        cinemaBId = screen3.getCinemaId();

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        stCinemaA = AppServices.SHOWTIME.findShowtimes(cyber.getId(), screen1.getCinemaId(), screen1.getId(), tomorrow, true, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19).findFirst().orElseThrow();

        // Create dedicated non-conflicting slots at Cinema Westlake (Screen 03)
        int stBId = AppServices.SHOWTIME.createShowtime(admin, cyber.getId(), screen3.getId(),
                LocalDate.now().plusDays(10).atTime(15, 0), new BigDecimal("100000"));
        stCinemaB = AppServices.SHOWTIME.findShowtimes(cyber.getId(), cinemaBId, screen3.getId(),
                LocalDate.now().plusDays(10), true, false).stream()
                .filter(s -> s.getId() == stBId).findFirst().orElseThrow();

        LocalDateTime todaySlot = LocalDate.now().atTime(23, 30);
        if (todaySlot.isBefore(LocalDateTime.now().plusMinutes(10))) {
            todaySlot = LocalDateTime.now().plusMinutes(2);
        }
        int stBTodayId = AppServices.SHOWTIME.createShowtime(admin, cyber.getId(), screen3.getId(),
                todaySlot, new BigDecimal("100000"));
        stCinemaBToday = AppServices.SHOWTIME.findShowtimes(cyber.getId(), cinemaBId, screen3.getId(),
                LocalDate.now(), false, false).stream()
                .filter(s -> s.getId() == stBTodayId).findFirst().orElseThrow();
    }

    private ShowtimeSeat seat(int showtimeId, String label) {
        return AppServices.SHOWTIME.getShowtimeSeats(showtimeId).stream()
                .filter(s -> label.equals(s.getSeatLabel()))
                .findFirst().orElseThrow();
    }

    @Test
    void staffAIsDeniedEveryOperationAtCinemaB_whileAdminAllowed() {
        ShowtimeSeat bA1 = seat(stCinemaB.getId(), "A1");
        ShowtimeSeat bA2 = seat(stCinemaB.getId(), "A2");
        ShowtimeSeat bTodayA1 = seat(stCinemaBToday.getId(), "A1");

        // Customer creates PENDING and PAID bookings at Cinema B
        Booking pendingB = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        Booking paidBHeld = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA2.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        Booking paidB = AppServices.BOOKING.payBooking(customer1, paidBHeld.getId(), PaymentMethod.VNPAY, null);

        // Customer creates today's PAID booking at Cinema B for check-in
        Booking todayBHeld = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, stCinemaBToday.getId(),
                List.of(new BookingService.SeatSelection(bTodayA1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        Booking todayBPaid = AppServices.BOOKING.payBooking(customer1, todayBHeld.getId(), PaymentMethod.VNPAY, null);
        String todayBTicket = todayBPaid.getTickets().get(0).getTicketCode();

        // 1. Counter sale at Cinema B -> denied for staffA
        ShowtimeSeat bA3 = seat(stCinemaB.getId(), "A3");
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.createAndPayCounterSale(
                staffA, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA3.getSeatId(), TicketType.ADULT)),
                List.of(), null, "Khách", null, PaymentMethod.CASH, new BigDecimal("200000")));
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                staffA, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA3.getSeatId(), TicketType.ADULT)),
                List.of(), null, true, "Khách", null));

        // 2. Collect payment (CASH & VNPAY) on Cinema B booking -> denied for staffA
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.payBooking(staffA, pendingB.getId(), PaymentMethod.CASH, new BigDecimal("200000")));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.payBooking(staffA, pendingB.getId(), PaymentMethod.VNPAY, null));

        // 3. Cancel / Refund Cinema B bookings -> denied for staffA
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.cancelOrRefundBooking(staffA, pendingB.getId()));
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.cancelOrRefundBooking(staffA, paidB.getId()));

        // 4. View booking detail of Cinema B -> denied for staffA
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.getBookingDetail(staffA, paidB.getId()));

        // 5. Check-in ticket of Cinema B -> denied for staffA
        assertThrows(AuthorizationException.class, () -> AppServices.CHECKIN.checkIn(staffA, todayBTicket));

        // 6. Search bookings of staffA must NOT include Cinema B bookings; ADMIN sees them
        List<Booking> staffSearch = AppServices.BOOKING.searchBookings(staffA, paidB.getBookingCode(), null, null, null);
        assertTrue(staffSearch.isEmpty(), "staffA không được thấy đơn rạp B khi tra cứu");
        List<Booking> adminSearch = AppServices.BOOKING.searchBookings(admin, paidB.getBookingCode(), null, null, null);
        assertEquals(1, adminSearch.size(), "ADMIN phải thấy đơn rạp B");

        // 7. ADMIN checks in Cinema B ticket; staffA recent check-ins must NOT include it; ADMIN sees it
        CheckInService.CheckInResult adminCi = AppServices.CHECKIN.checkIn(admin, todayBTicket);
        assertEquals(CheckInService.CheckInStatus.VALID, adminCi.status());
        List<Ticket> staffHist = AppServices.CHECKIN.getRecentCheckIns(staffA, 50);
        assertTrue(staffHist.stream().noneMatch(t -> todayBTicket.equals(t.getTicketCode())),
                "Lịch sử soát vé của staffA không được lẫn vé rạp B");
        List<Ticket> adminHist = AppServices.CHECKIN.getRecentCheckIns(admin, 50);
        assertTrue(adminHist.stream().anyMatch(t -> todayBTicket.equals(t.getTicketCode())),
                "ADMIN phải thấy lịch sử soát vé rạp B");

        // 8. ADMIN can cancel/refund Cinema B booking and sell at Cinema B
        assertEquals(BookingStatus.CANCELLED, AppServices.BOOKING.cancelOrRefundBooking(admin, pendingB.getId()).getPaymentStatus());
        Booking adminCounter = AppServices.BOOKING.createAndPayCounterSale(
                admin, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA3.getSeatId(), TicketType.ADULT)),
                List.of(), null, "Admin Sale", null, PaymentMethod.CASH, new BigDecimal("200000"));
        assertEquals(BookingStatus.PAID, adminCounter.getPaymentStatus());
    }

    @Test
    void unassignedStaffIsDeniedAllStaffOperations() {
        // Promote customer2 to STAFF WITHOUT a staff profile (cinemaId = null)
        AppServices.CATALOG.updateUserRole(admin, customer2.getId(), UserRole.STAFF);
        User unassigned = AppServices.AUTH.login("customer2", "user1234");
        assertNull(unassigned.getStaffCinemaId());

        ShowtimeSeat a1 = seat(stCinemaA.getId(), "A1");
        Booking custBooking = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, stCinemaA.getId(),
                List.of(new BookingService.SeatSelection(a1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);

        ShowtimeSeat a2 = seat(stCinemaA.getId(), "A2");
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.createAndPayCounterSale(
                unassigned, stCinemaA.getId(),
                List.of(new BookingService.SeatSelection(a2.getSeatId(), TicketType.ADULT)),
                List.of(), null, "Walk-in", null, PaymentMethod.CASH, new BigDecimal("200000")));
        assertThrows(AuthorizationException.class, () -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                unassigned, stCinemaA.getId(),
                List.of(new BookingService.SeatSelection(a2.getSeatId(), TicketType.ADULT)),
                List.of(), null, true, "Walk-in", null));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.payBooking(unassigned, custBooking.getId(), PaymentMethod.CASH, new BigDecimal("200000")));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.payBooking(unassigned, custBooking.getId(), PaymentMethod.VNPAY, null));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.cancelOrRefundBooking(unassigned, custBooking.getId()));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.getBookingDetail(unassigned, custBooking.getId()));
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.searchBookings(unassigned, null, null, null, null));
        assertThrows(AuthorizationException.class, () ->
                AppServices.CHECKIN.checkIn(unassigned, "DEMO-CHECKIN"));
        assertThrows(AuthorizationException.class, () ->
                AppServices.CHECKIN.getRecentCheckIns(unassigned, 20));
    }

    @Test
    void staffCanStillAccessOwnPersonalBookingAtAnotherCinemaOnline_butNotCash() {
        ShowtimeSeat bA5 = seat(stCinemaB.getId(), "A5");
        // Staff buys personal online ticket at Cinema B (isCounterSale = false)
        Booking self = AppServices.BOOKING.holdSeatsAndCreateBooking(
                staffA, stCinemaB.getId(),
                List.of(new BookingService.SeatSelection(bA5.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        assertEquals(staffA.getId(), self.getUserId());

        // Self can view detail
        assertNotNull(AppServices.BOOKING.getBookingDetail(staffA, self.getId()));
        // Self CANNOT pay by CASH at Cinema B (counter cash requires matching cinema)
        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.payBooking(staffA, self.getId(), PaymentMethod.CASH, new BigDecimal("200000")));
        // Self CAN pay online (VNPAY) and cancel/refund own booking
        Booking paid = AppServices.BOOKING.payBooking(staffA, self.getId(), PaymentMethod.VNPAY, null);
        assertEquals(BookingStatus.PAID, paid.getPaymentStatus());
        Booking refunded = AppServices.BOOKING.cancelOrRefundBooking(staffA, paid.getId());
        assertEquals(BookingStatus.REFUNDED, refunded.getPaymentStatus());
    }

    @Test
    void staffWithNullCinemaInStaffTableIsDenied() {
        Staff s = new Staff();
        s.setFullName("Nhân viên chưa gán rạp");
        s.setCinemaId(null);
        s.setEmail("nocinema@cinema.local");
        s.setRole("Thu ngân");
        s.setActive(true);
        AppServices.CATALOG.saveStaff(admin, s, "nocinema1", "pass12345");
        User noCinUser = AppServices.AUTH.login("nocinema1", "pass12345");
        assertNull(noCinUser.getStaffCinemaId());

        assertThrows(AuthorizationException.class, () ->
                AppServices.BOOKING.searchBookings(noCinUser, null, null, null, null));
        assertThrows(AuthorizationException.class, () ->
                AppServices.CHECKIN.checkIn(noCinUser, "DEMO-CHECKIN"));
        assertThrows(AuthorizationException.class, () ->
                AppServices.CHECKIN.getRecentCheckIns(noCinUser, 10));
    }
}
