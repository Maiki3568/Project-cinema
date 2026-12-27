package com.cinema.dao;

import com.cinema.model.SeatType;
import com.cinema.model.ShowtimeSeat;
import com.cinema.service.PricingService;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ShowtimeSeatDAO ALWAYS includes row_label (fixes legacy bug #2)
 * and uses persisted price_modifier computed from PricingService (fixes legacy bug #1).
 */
public class ShowtimeSeatDAO extends BaseDAO {
    private static final String BASE_SELECT = """
            SELECT ss.*, s.row_label, s.seat_number, s.seat_type, s.is_broken, st.base_price
            FROM showtime_seats ss
            JOIN seats s ON s.id = ss.seat_id
            JOIN showtimes st ON st.id = ss.showtime_id
            """;

    public List<ShowtimeSeat> findByShowtimeId(int showtimeId) {
        return query(BASE_SELECT + """
                WHERE ss.showtime_id = ?
                ORDER BY s.row_label, s.seat_number
                """, this::mapRow, showtimeId);
    }

    public List<ShowtimeSeat> findByIdsForUpdate(Connection conn, int showtimeId, List<Integer> seatIds) throws SQLException {
        if (seatIds == null || seatIds.isEmpty()) return List.of();
        List<Integer> sorted = new ArrayList<>(seatIds);
        Collections.sort(sorted);

        String placeholders = String.join(",", Collections.nCopies(sorted.size(), "?"));
        String sql = BASE_SELECT + " WHERE ss.showtime_id = ? AND ss.seat_id IN (" + placeholders + ") ORDER BY ss.id FOR UPDATE";
        List<Object> params = new ArrayList<>();
        params.add(showtimeId);
        params.addAll(sorted);
        return query(conn, sql, this::mapRow, params.toArray());
    }

    public int populateForShowtime(Connection conn, int showtimeId, int theaterId) throws SQLException {
        String sql = """
                INSERT INTO showtime_seats (price_modifier, status, seat_id, showtime_id)
                SELECT
                  CASE WHEN s.seat_type = 'VIP' THEN ? ELSE 0 END,
                  CASE WHEN s.is_broken = TRUE THEN 'UNDER_REPAIR' ELSE 'AVAILABLE' END,
                  s.id,
                  ?
                FROM seats s
                WHERE s.theater_id = ? AND s.is_active = TRUE
                  AND NOT EXISTS (
                    SELECT 1 FROM showtime_seats ss WHERE ss.showtime_id = ? AND ss.seat_id = s.id
                  )
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, PricingService.VIP_SURCHARGE);
            ps.setInt(2, showtimeId);
            ps.setInt(3, theaterId);
            ps.setInt(4, showtimeId);
            return ps.executeUpdate();
        }
    }

    public boolean markStatusIfCurrent(Connection conn, List<Integer> showtimeSeatIds,
                                       ShowtimeSeat.Status expected, ShowtimeSeat.Status target) throws SQLException {
        if (showtimeSeatIds == null || showtimeSeatIds.isEmpty()) return true;
        String placeholders = String.join(",", Collections.nCopies(showtimeSeatIds.size(), "?"));
        String sql = "UPDATE showtime_seats SET status = ? WHERE id IN (" + placeholders + ") AND status = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, target.name());
            for (int i = 0; i < showtimeSeatIds.size(); i++) {
                ps.setInt(2 + i, showtimeSeatIds.get(i));
            }
            ps.setString(2 + showtimeSeatIds.size(), expected.name());
            return ps.executeUpdate() == showtimeSeatIds.size();
        }
    }

    public void deleteByShowtimeId(Connection conn, int showtimeId) throws SQLException {
        executeUpdate(conn, "DELETE FROM showtime_seats WHERE showtime_id = ?", showtimeId);
    }

    public void updateStatusByBooking(Connection conn, int bookingId, ShowtimeSeat.Status target) throws SQLException {
        if (target == ShowtimeSeat.Status.AVAILABLE) {
            executeUpdate(conn, """
                    UPDATE showtime_seats ss
                    JOIN tickets t ON t.showtime_seat_id = ss.id
                    JOIN seats s ON s.id = ss.seat_id
                    SET ss.status = CASE WHEN s.is_broken = TRUE THEN 'UNDER_REPAIR' ELSE 'AVAILABLE' END
                    WHERE t.booking_id = ? AND t.active_seat_flag = 1
                    """, bookingId);
        } else {
            executeUpdate(conn, """
                    UPDATE showtime_seats ss
                    JOIN tickets t ON t.showtime_seat_id = ss.id
                    SET ss.status = ?
                    WHERE t.booking_id = ? AND t.active_seat_flag = 1
                    """, target.name(), bookingId);
        }
    }

    private ShowtimeSeat mapRow(ResultSet rs) throws SQLException {
        ShowtimeSeat ss = new ShowtimeSeat();
        ss.setId(rs.getInt("id"));
        BigDecimal pm = rs.getBigDecimal("price_modifier");
        ss.setPriceModifier(pm != null ? pm : BigDecimal.ZERO);
        ss.setStatus(ShowtimeSeat.Status.fromString(rs.getString("status")));
        ss.setSeatId(rs.getInt("seat_id"));
        ss.setShowtimeId(rs.getInt("showtime_id"));
        ss.setRowLabel(rs.getString("row_label"));
        ss.setSeatNumber(rs.getInt("seat_number"));
        ss.setSeatType(SeatType.fromString(rs.getString("seat_type")));
        ss.setBroken(rs.getBoolean("is_broken"));
        BigDecimal base = rs.getBigDecimal("base_price");
        ss.setBasePrice(base != null ? base : BigDecimal.ZERO);
        return ss;
    }
}
