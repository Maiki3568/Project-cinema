package com.cinema.dao;

import com.cinema.model.BookingStatus;
import com.cinema.model.SeatType;
import com.cinema.model.Ticket;
import com.cinema.model.TicketType;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class TicketDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT t.*,
              CONCAT(se.row_label, se.seat_number) AS seat_label,
              se.seat_type,
              m.title AS movie_title,
              c.id AS cinema_id,
              c.name AS cinema_name,
              th.name AS theater_name,
              st.start_time AS showtime_start,
              st.end_time AS showtime_end,
              st.is_active AS showtime_active,
              b.booking_code,
              b.payment_status AS booking_status,
              COALESCE(NULLIF(b.customer_name,''), u.full_name, u.username, 'Khách vãng lai') AS customer_display
            FROM tickets t
            JOIN bookings b ON b.id = t.booking_id
            LEFT JOIN users u ON u.id = b.user_id
            JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
            JOIN seats se ON se.id = ss.seat_id
            JOIN showtimes st ON st.id = ss.showtime_id
            JOIN theaters th ON th.id = st.theater_id
            JOIN cinemas c ON c.id = th.cinema_id
            JOIN movies m ON m.id = st.movie_id
            """;

    public List<Ticket> findByBookingId(int bookingId) {
        return query(BASE_SELECT + " WHERE t.booking_id = ? ORDER BY se.row_label, se.seat_number", this::mapRow, bookingId);
    }

    public List<Ticket> findByBookingId(Connection conn, int bookingId) throws SQLException {
        return query(conn, BASE_SELECT + " WHERE t.booking_id = ? ORDER BY se.row_label, se.seat_number", this::mapRow, bookingId);
    }

    public Ticket findByCode(String ticketCode) {
        return queryOne(BASE_SELECT + " WHERE UPPER(t.ticket_code) = UPPER(?)", this::mapRow, ticketCode.trim());
    }

    public Integer findBookingIdByCode(Connection conn, String ticketCode) throws SQLException {
        return queryOne(conn, "SELECT booking_id FROM tickets WHERE UPPER(ticket_code) = UPPER(?)",
                rs -> rs.getInt(1), ticketCode.trim());
    }

    public Ticket findByCodeForUpdate(Connection conn, String ticketCode) throws SQLException {
        return queryOne(conn, BASE_SELECT + " WHERE UPPER(t.ticket_code) = UPPER(?) FOR UPDATE",
                this::mapRow, ticketCode.trim());
    }

    public List<Ticket> findRecentCheckedIn(int limit) {
        return findRecentCheckedIn(limit, null);
    }

    public List<Ticket> findRecentCheckedIn(int limit, Integer cinemaId) {
        if (cinemaId != null) {
            return query(BASE_SELECT + " WHERE t.checked_in_at IS NOT NULL AND c.id = ? ORDER BY t.checked_in_at DESC LIMIT ?",
                    this::mapRow, cinemaId, limit);
        }
        return query(BASE_SELECT + " WHERE t.checked_in_at IS NOT NULL ORDER BY t.checked_in_at DESC LIMIT ?",
                this::mapRow, limit);
    }

    public int insert(Connection conn, Ticket t) throws SQLException {
        int id = insertAndGetId(conn, """
                INSERT INTO tickets (ticket_code, booking_id, showtime_seat_id, ticket_type, price, checked_in_at, active_seat_flag)
                VALUES (?, ?, ?, ?, ?, ?, 1)
                """,
                t.getTicketCode(), t.getBookingId(), t.getShowtimeSeatId(),
                t.getTicketType().name(), t.getPrice(), t.getCheckedInAt());
        t.setId(id);
        return id;
    }

    public void deactivateByBooking(Connection conn, int bookingId) throws SQLException {
        executeUpdate(conn, "UPDATE tickets SET active_seat_flag = NULL WHERE booking_id = ?", bookingId);
    }

    public boolean markCheckedIn(Connection conn, int ticketId, LocalDateTime when) throws SQLException {
        return executeUpdate(conn, "UPDATE tickets SET checked_in_at = ? WHERE id = ? AND checked_in_at IS NULL",
                when, ticketId) == 1;
    }

    private Ticket mapRow(ResultSet rs) throws SQLException {
        Ticket t = new Ticket();
        t.setId(rs.getInt("id"));
        t.setTicketCode(rs.getString("ticket_code"));
        t.setBookingId(rs.getInt("booking_id"));
        t.setShowtimeSeatId(rs.getInt("showtime_seat_id"));
        t.setTicketType(TicketType.fromString(rs.getString("ticket_type")));
        t.setPrice(rs.getBigDecimal("price"));
        t.setCheckedInAt(getLocalDateTime(rs, "checked_in_at"));
        int flag = rs.getInt("active_seat_flag");
        t.setActiveSeatFlag(rs.wasNull() ? null : flag == 1);
        t.setSeatLabel(rs.getString("seat_label"));
        t.setSeatType(SeatType.fromString(rs.getString("seat_type")));
        t.setMovieTitle(rs.getString("movie_title"));
        t.setCinemaId(getNullableInt(rs, "cinema_id"));
        t.setCinemaName(rs.getString("cinema_name"));
        t.setTheaterName(rs.getString("theater_name"));
        t.setShowtimeStart(getLocalDateTime(rs, "showtime_start"));
        t.setShowtimeEnd(getLocalDateTime(rs, "showtime_end"));
        t.setBookingCode(rs.getString("booking_code"));
        t.setBookingStatus(BookingStatus.fromString(rs.getString("booking_status")));
        t.setShowtimeActive(rs.getBoolean("showtime_active"));
        t.setCustomerDisplay(rs.getString("customer_display"));
        return t;
    }
}
