package com.cinema.dao;

import com.cinema.model.Seat;
import com.cinema.model.SeatType;
import com.cinema.service.PricingService;
import com.cinema.util.DataAccessException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

public class SeatDAO extends BaseDAO {
    public List<Seat> findByTheaterId(int theaterId) {
        return query("""
                SELECT * FROM seats WHERE theater_id = ? AND is_active = TRUE
                ORDER BY row_label, seat_number
                """, rs -> {
            Seat s = new Seat();
            s.setId(rs.getInt("id"));
            s.setRowLabel(rs.getString("row_label"));
            s.setSeatNumber(rs.getInt("seat_number"));
            s.setSeatType(SeatType.fromString(rs.getString("seat_type")));
            s.setBroken(rs.getBoolean("is_broken"));
            s.setActive(rs.getBoolean("is_active"));
            s.setTheaterId(rs.getInt("theater_id"));
            return s;
        }, theaterId);
    }

    public boolean hasShowtimeHistory(int theaterId) {
        Integer count = queryOne("""
                SELECT COUNT(*) FROM showtime_seats ss
                JOIN seats s ON ss.seat_id = s.id
                WHERE s.theater_id = ?
                """, rs -> rs.getInt(1), theaterId);
        return count != null && count > 0;
    }

    public void toggleBroken(int seatId, boolean broken) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                executeUpdate(conn, "UPDATE seats SET is_broken = ? WHERE id = ?", broken, seatId);
                // Sync future AVAILABLE/UNDER_REPAIR showtime seats
                String newStatus = broken ? "UNDER_REPAIR" : "AVAILABLE";
                String oldStatus = broken ? "AVAILABLE" : "UNDER_REPAIR";
                executeUpdate(conn, """
                        UPDATE showtime_seats ss
                        JOIN showtimes st ON st.id = ss.showtime_id
                        SET ss.status = ?
                        WHERE ss.seat_id = ? AND ss.status = ? AND st.start_time > NOW()
                        """, newStatus, seatId, oldStatus);
                conn.commit();
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể cập nhật trạng thái ghế hỏng", e);
            throw new DataAccessException("Lỗi cập nhật trạng thái ghế: " + friendlyMessage(e), e);
        }
    }

    public void updateSeatType(int seatId, SeatType type) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                executeUpdate(conn, "UPDATE seats SET seat_type = ? WHERE id = ?", type.name(), seatId);
                executeUpdate(conn, """
                        UPDATE showtime_seats ss
                        JOIN showtimes st ON st.id = ss.showtime_id
                        SET ss.price_modifier = ?
                        WHERE ss.seat_id = ? AND ss.status IN ('AVAILABLE', 'UNDER_REPAIR') AND st.start_time > NOW()
                        """, PricingService.seatSurcharge(type), seatId);
                conn.commit();
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể cập nhật loại ghế", e);
            throw new DataAccessException("Lỗi cập nhật loại ghế: " + friendlyMessage(e), e);
        }
    }

    /**
     * Generates/updates seat layout for a theater cleanly (rows A..Z, seats 1..cols).
     * Existing seats are updated in place to preserve FK history.
     */
    public void saveLayout(int theaterId, int rowCount, int colsPerRow, Set<String> vipRows, Set<String> brokenLabels) {
        saveLayout(theaterId, rowCount, colsPerRow, vipRows, brokenLabels, Set.of());
    }

    public void saveLayout(int theaterId, int rowCount, int colsPerRow, Set<String> vipRows,
                           Set<String> brokenLabels, Set<String> extraVipSeatLabels) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Lock theater row to serialize layout changes against showtime creation/updates
                queryOne(conn, "SELECT id FROM theaters WHERE id = ? FOR UPDATE", rs -> rs.getInt(1), theaterId);

                // First deactivate seats outside the new grid (only safe if not booked, soft-deactivate otherwise)
                List<Seat> existing = query(conn, "SELECT * FROM seats WHERE theater_id = ?", rs -> {
                    Seat s = new Seat();
                    s.setId(rs.getInt("id"));
                    s.setRowLabel(rs.getString("row_label"));
                    s.setSeatNumber(rs.getInt("seat_number"));
                    return s;
                }, theaterId);

                // Identify seats outside the new grid
                java.util.List<Integer> outOfRangeIds = new java.util.ArrayList<>();
                for (Seat s : existing) {
                    int rIdx = s.getRowLabel().charAt(0) - 'A';
                    if (s.getRowLabel().length() != 1 || rIdx < 0 || rIdx >= rowCount || s.getSeatNumber() > colsPerRow) {
                        outOfRangeIds.add(s.getId());
                    }
                }

                // Refuse shrinking if any removed seat is reserved/booked or has tickets on a future showtime
                if (!outOfRangeIds.isEmpty()) {
                    String placeholders = String.join(",", java.util.Collections.nCopies(outOfRangeIds.size(), "?"));
                    Integer blockedCount = queryOne(conn,
                            "SELECT COUNT(*) FROM showtime_seats ss "
                                    + "JOIN showtimes st ON st.id = ss.showtime_id "
                                    + "WHERE ss.seat_id IN (" + placeholders + ") "
                                    + "  AND st.start_time > NOW() "
                                    + "  AND (ss.status IN ('RESERVED', 'BOOKED') "
                                    + "       OR EXISTS (SELECT 1 FROM tickets t WHERE t.showtime_seat_id = ss.id))",
                            rs -> rs.getInt(1),
                            outOfRangeIds.toArray());
                    if (blockedCount != null && blockedCount > 0) {
                        throw new com.cinema.util.ConflictException(
                                "Không thể thu nhỏ sơ đồ ghế vì có ghế bị bỏ đang được giữ, đã bán hoặc đã có lịch sử vé ở suất chiếu tương lai.");
                    }
                }

                Set<String> extraVip = extraVipSeatLabels != null ? extraVipSeatLabels : Set.of();
                try (PreparedStatement upsert = conn.prepareStatement("""
                        INSERT INTO seats (row_label, seat_number, seat_type, is_broken, is_active, theater_id)
                        VALUES (?, ?, ?, ?, TRUE, ?)
                        ON DUPLICATE KEY UPDATE
                          seat_type = VALUES(seat_type),
                          is_broken = VALUES(is_broken),
                          is_active = TRUE
                        """)) {
                    for (int r = 0; r < rowCount; r++) {
                        String rowLabel = String.valueOf((char) ('A' + r));
                        for (int c = 1; c <= colsPerRow; c++) {
                            String label = rowLabel + c;
                            SeatType type = (vipRows.contains(rowLabel) || extraVip.contains(label))
                                    ? SeatType.VIP : SeatType.REGULAR;
                            boolean broken = brokenLabels.contains(label);
                            upsert.setString(1, rowLabel);
                            upsert.setInt(2, c);
                            upsert.setString(3, type.name());
                            upsert.setBoolean(4, broken);
                            upsert.setInt(5, theaterId);
                            upsert.addBatch();
                        }
                    }
                    upsert.executeBatch();
                }

                // Deactivate out-of-range seats and remove them from future showtimes
                if (!outOfRangeIds.isEmpty()) {
                    String placeholders = String.join(",", java.util.Collections.nCopies(outOfRangeIds.size(), "?"));
                    executeUpdate(conn,
                            "DELETE ss FROM showtime_seats ss "
                                    + "JOIN showtimes st ON st.id = ss.showtime_id "
                                    + "WHERE ss.seat_id IN (" + placeholders + ") AND st.start_time > NOW()",
                            outOfRangeIds.toArray());
                    executeUpdate(conn,
                            "UPDATE seats SET is_active = FALSE WHERE id IN (" + placeholders + ")",
                            outOfRangeIds.toArray());
                }

                // Add any newly created active seats to all future showtimes of this theater
                executeUpdate(conn, """
                        INSERT INTO showtime_seats (price_modifier, status, seat_id, showtime_id)
                        SELECT
                          CASE WHEN s.seat_type = 'VIP' THEN ? ELSE 0 END,
                          CASE WHEN s.is_broken = TRUE THEN 'UNDER_REPAIR' ELSE 'AVAILABLE' END,
                          s.id,
                          st.id
                        FROM seats s
                        JOIN showtimes st ON st.theater_id = s.theater_id
                        WHERE s.theater_id = ? AND s.is_active = TRUE AND st.start_time > NOW()
                          AND NOT EXISTS (
                            SELECT 1 FROM showtime_seats ss WHERE ss.showtime_id = st.id AND ss.seat_id = s.id
                          )
                        """, PricingService.VIP_SURCHARGE, theaterId);

                // Sync VIP surcharge and broken status on unsold seats of future showtimes
                executeUpdate(conn, """
                        UPDATE showtime_seats ss
                        JOIN seats s ON s.id = ss.seat_id
                        JOIN showtimes st ON st.id = ss.showtime_id
                        SET ss.price_modifier = CASE WHEN s.seat_type = 'VIP' THEN ? ELSE 0 END,
                            ss.status = CASE WHEN s.is_broken = TRUE THEN 'UNDER_REPAIR' ELSE 'AVAILABLE' END
                        WHERE s.theater_id = ? AND s.is_active = TRUE
                          AND st.start_time > NOW()
                          AND ss.status IN ('AVAILABLE', 'UNDER_REPAIR')
                        """, PricingService.VIP_SURCHARGE, theaterId);

                int totalActive = rowCount * colsPerRow;
                executeUpdate(conn, "UPDATE theaters SET total_seats = ? WHERE id = ?", totalActive, theaterId);
                conn.commit();
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Không thể lưu sơ đồ ghế phòng {}", theaterId, e);
            throw new DataAccessException("Lỗi lưu sơ đồ ghế: " + friendlyMessage(e), e);
        }
    }
}
