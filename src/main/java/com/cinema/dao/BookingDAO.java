package com.cinema.dao;

import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class BookingDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT b.*,
              u.username,
              s.full_name AS staff_name,
              p.code AS promotion_code,
              (SELECT st.id FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id WHERE t.booking_id = b.id LIMIT 1) AS showtime_id,
              (SELECT st.start_time FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id WHERE t.booking_id = b.id LIMIT 1) AS showtime_start,
              (SELECT m.id FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id JOIN movies m ON m.id = st.movie_id WHERE t.booking_id = b.id LIMIT 1) AS movie_id,
              (SELECT m.title FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id JOIN movies m ON m.id = st.movie_id WHERE t.booking_id = b.id LIMIT 1) AS movie_title,
              (SELECT th.name FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id JOIN theaters th ON th.id = st.theater_id WHERE t.booking_id = b.id LIMIT 1) AS theater_name,
              (SELECT th.cinema_id FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id JOIN theaters th ON th.id = st.theater_id WHERE t.booking_id = b.id LIMIT 1) AS cinema_id,
              (SELECT c.name FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN showtimes st ON st.id = ss.showtime_id JOIN theaters th ON th.id = st.theater_id JOIN cinemas c ON c.id = th.cinema_id WHERE t.booking_id = b.id LIMIT 1) AS cinema_name,
              (SELECT GROUP_CONCAT(CONCAT(se.row_label, se.seat_number) ORDER BY se.row_label, se.seat_number SEPARATOR ', ')
               FROM tickets t JOIN showtime_seats ss ON ss.id = t.showtime_seat_id JOIN seats se ON se.id = ss.seat_id WHERE t.booking_id = b.id) AS seat_summary,
              (SELECT pay.method FROM payments pay WHERE pay.booking_id = b.id ORDER BY pay.id DESC LIMIT 1) AS payment_method,
              (SELECT pay.transaction_id FROM payments pay WHERE pay.booking_id = b.id ORDER BY pay.id DESC LIMIT 1) AS transaction_id,
              CASE WHEN b.expires_at IS NULL THEN 0 ELSE GREATEST(0, TIMESTAMPDIFF(SECOND, NOW(), b.expires_at)) END AS remaining_seconds
            FROM bookings b
            LEFT JOIN users u ON u.id = b.user_id
            LEFT JOIN staff s ON s.id = b.staff_id
            LEFT JOIN promotions p ON p.id = b.promotion_id
            """;

    public Booking findById(int id) {
        return queryOne(BASE_SELECT + " WHERE b.id = ?", this::mapRow, id);
    }

    public Booking findByIdForUpdate(Connection conn, int id) throws SQLException {
        return queryOne(conn, "SELECT b.*, NULL AS username, NULL AS staff_name, NULL AS promotion_code, "
                + "NULL AS showtime_id, NULL AS showtime_start, NULL AS movie_id, NULL AS movie_title, "
                + "NULL AS theater_name, NULL AS cinema_id, NULL AS cinema_name, NULL AS seat_summary, NULL AS payment_method, NULL AS transaction_id, "
                + "CASE WHEN b.expires_at IS NULL THEN 0 ELSE GREATEST(0, TIMESTAMPDIFF(SECOND, NOW(), b.expires_at)) END AS remaining_seconds "
                + "FROM bookings b WHERE b.id = ? FOR UPDATE", this::mapRow, id);
    }

    public Booking findByCode(String code) {
        return queryOne(BASE_SELECT + " WHERE b.booking_code = ?", this::mapRow, code);
    }

    public List<Booking> findByUserId(int userId) {
        return query(BASE_SELECT + " WHERE b.user_id = ? ORDER BY b.booked_at DESC, b.id DESC", this::mapRow, userId);
    }

    public List<Booking> search(String keyword, LocalDate fromDate, LocalDate toDate, BookingStatus status) {
        return search(keyword, fromDate, toDate, status, null);
    }

    public List<Booking> search(String keyword, LocalDate fromDate, LocalDate toDate, BookingStatus status, Integer cinemaId) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim() + "%";
            sql.append(" AND (b.booking_code LIKE ? OR COALESCE(u.username,'') LIKE ? OR COALESCE(b.customer_phone,'') LIKE ? OR COALESCE(b.customer_name,'') LIKE ?) ");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (fromDate != null) {
            sql.append(" AND DATE(b.booked_at) >= ? ");
            params.add(fromDate);
        }
        if (toDate != null) {
            sql.append(" AND DATE(b.booked_at) <= ? ");
            params.add(toDate);
        }
        if (status != null) {
            sql.append(" AND b.payment_status = ? ");
            params.add(status.name());
        }
        if (cinemaId != null) {
            sql.append("""
                     AND EXISTS (
                       SELECT 1 FROM tickets t2
                       JOIN showtime_seats ss2 ON ss2.id = t2.showtime_seat_id
                       JOIN showtimes st2 ON st2.id = ss2.showtime_id
                       JOIN theaters th2 ON th2.id = st2.theater_id
                       WHERE t2.booking_id = b.id AND th2.cinema_id = ?
                     )
                    """);
            params.add(cinemaId);
        }
        sql.append(" ORDER BY b.booked_at DESC, b.id DESC LIMIT 500");
        return query(sql.toString(), this::mapRow, params.toArray());
    }

    public List<Integer> findExpiredPendingIdsForUpdate(Connection conn) throws SQLException {
        return query(conn, """
                SELECT id FROM bookings
                WHERE payment_status = 'PENDING' AND expires_at IS NOT NULL AND expires_at < NOW()
                FOR UPDATE
                """, rs -> rs.getInt(1));
    }

    public int insertPendingWithDbClock(Connection conn, Booking b, int holdMinutes) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO bookings (booking_code, ticket_subtotal, discount_amount, food_subtotal, total_amount,
                  payment_status, booked_at, expires_at, staff_id, promotion_id, user_id, customer_name, customer_phone)
                VALUES (?, ?, ?, ?, ?, ?, NOW(), DATE_ADD(NOW(), INTERVAL ? MINUTE), ?, ?, ?, ?, ?)
                """,
                b.getBookingCode(), b.getTicketSubtotal(), b.getDiscountAmount(), b.getFoodSubtotal(), b.getTotalAmount(),
                b.getPaymentStatus().name(), holdMinutes,
                b.getStaffId(), b.getPromotionId(), b.getUserId(), b.getCustomerName(), b.getCustomerPhone());
        b.setId(id);
        return id;
    }

    public int insertPaidWithDbClock(Connection conn, Booking b) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO bookings (booking_code, ticket_subtotal, discount_amount, food_subtotal, total_amount,
                  payment_status, booked_at, expires_at, staff_id, promotion_id, user_id, customer_name, customer_phone)
                VALUES (?, ?, ?, ?, ?, 'PAID', NOW(), NULL, ?, ?, ?, ?, ?)
                """,
                b.getBookingCode(), b.getTicketSubtotal(), b.getDiscountAmount(), b.getFoodSubtotal(), b.getTotalAmount(),
                b.getStaffId(), b.getPromotionId(), b.getUserId(), b.getCustomerName(), b.getCustomerPhone());
        b.setId(id);
        return id;
    }

    public boolean isExpired(Connection conn, int bookingId) throws SQLException {
        Integer expired = queryOne(conn,
                "SELECT CASE WHEN expires_at IS NOT NULL AND expires_at < NOW() THEN 1 ELSE 0 END FROM bookings WHERE id = ?",
                rs -> rs.getInt(1), bookingId);
        return expired != null && expired == 1;
    }

    public int insert(Connection conn, Booking b) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO bookings (booking_code, ticket_subtotal, discount_amount, food_subtotal, total_amount,
                  payment_status, booked_at, expires_at, staff_id, promotion_id, user_id, customer_name, customer_phone)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                b.getBookingCode(), b.getTicketSubtotal(), b.getDiscountAmount(), b.getFoodSubtotal(), b.getTotalAmount(),
                b.getPaymentStatus().name(), b.getBookedAt(), b.getExpiresAt(),
                b.getStaffId(), b.getPromotionId(), b.getUserId(), b.getCustomerName(), b.getCustomerPhone());
        b.setId(id);
        return id;
    }

    public boolean updateStatus(Connection conn, int bookingId, BookingStatus status) throws SQLException {
        return executeUpdate(conn, "UPDATE bookings SET payment_status = ? WHERE id = ?",
                status.name(), bookingId) > 0;
    }

    public Integer findShowtimeIdByBooking(Connection conn, int bookingId) throws SQLException {
        return queryOne(conn, """
                SELECT ss.showtime_id FROM tickets t
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                WHERE t.booking_id = ?
                LIMIT 1
                """, rs -> rs.getInt(1), bookingId);
    }

    public Integer findCinemaIdByBooking(Connection conn, int bookingId) throws SQLException {
        return queryOne(conn, """
                SELECT th.cinema_id FROM tickets t
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                JOIN showtimes st ON st.id = ss.showtime_id
                JOIN theaters th ON th.id = st.theater_id
                WHERE t.booking_id = ?
                LIMIT 1
                """, rs -> rs.getInt(1), bookingId);
    }

    public boolean updateStatusIfCurrent(Connection conn, int bookingId, BookingStatus expected, BookingStatus target) throws SQLException {
        return executeUpdate(conn, "UPDATE bookings SET payment_status = ? WHERE id = ? AND payment_status = ?",
                target.name(), bookingId, expected.name()) == 1;
    }

    private Booking mapRow(ResultSet rs) throws SQLException {
        Booking b = new Booking();
        b.setId(rs.getInt("id"));
        b.setBookingCode(rs.getString("booking_code"));
        b.setTicketSubtotal(rs.getBigDecimal("ticket_subtotal"));
        b.setDiscountAmount(rs.getBigDecimal("discount_amount"));
        b.setFoodSubtotal(rs.getBigDecimal("food_subtotal"));
        b.setTotalAmount(rs.getBigDecimal("total_amount"));
        b.setPaymentStatus(BookingStatus.fromString(rs.getString("payment_status")));
        b.setBookedAt(getLocalDateTime(rs, "booked_at"));
        b.setExpiresAt(getLocalDateTime(rs, "expires_at"));
        b.setStaffId(getNullableInt(rs, "staff_id"));
        b.setStaffName(rs.getString("staff_name"));
        b.setPromotionId(getNullableInt(rs, "promotion_id"));
        b.setPromotionCode(rs.getString("promotion_code"));
        b.setUserId(getNullableInt(rs, "user_id"));
        b.setUsername(rs.getString("username"));
        b.setCustomerName(rs.getString("customer_name"));
        b.setCustomerPhone(rs.getString("customer_phone"));
        b.setShowtimeId(getNullableInt(rs, "showtime_id"));
        b.setShowtimeStart(getLocalDateTime(rs, "showtime_start"));
        b.setMovieId(getNullableInt(rs, "movie_id"));
        b.setMovieTitle(rs.getString("movie_title"));
        b.setTheaterName(rs.getString("theater_name"));
        b.setCinemaId(getNullableInt(rs, "cinema_id"));
        b.setCinemaName(rs.getString("cinema_name"));
        b.setSeatSummary(rs.getString("seat_summary"));
        b.setPaymentMethod(rs.getString("payment_method"));
        b.setTransactionId(rs.getString("transaction_id"));
        b.setRemainingSeconds(rs.getLong("remaining_seconds"));
        return b;
    }
}
