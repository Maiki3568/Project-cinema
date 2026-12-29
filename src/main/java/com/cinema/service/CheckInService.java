package com.cinema.service;

import com.cinema.dao.TicketDAO;
import com.cinema.model.BookingStatus;
import com.cinema.model.Ticket;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;
import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.FormatUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Ticket check-in service supporting QR scanner keyboard-wedge input.
 */
public class CheckInService {
    public enum CheckInStatus {
        VALID, ALREADY_USED, WRONG_DATE, CANCELLED, NOT_FOUND
    }

    public record CheckInResult(CheckInStatus status, String message, Ticket ticket) {}

    private final com.cinema.dao.BookingDAO bookingDAO = new com.cinema.dao.BookingDAO();
    private final com.cinema.dao.ShowtimeDAO showtimeDAO = new com.cinema.dao.ShowtimeDAO();
    private final TicketDAO ticketDAO = new TicketDAO();

    public CheckInResult checkIn(User actor, String rawCode) {
        Integer staffCinemaId = AuthorizationService.requireStaffCinemaId(actor);
        String code = rawCode == null ? "" : rawCode.trim();
        if (code.isEmpty()) {
            return new CheckInResult(CheckInStatus.NOT_FOUND, "Vui lòng nhập hoặc quét mã vé.", null);
        }

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Integer bookingId = ticketDAO.findBookingIdByCode(conn, code);
                if (bookingId == null) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.NOT_FOUND,
                            "Không tìm thấy vé với mã '" + code + "'.", null);
                }
                // Lock bookings BEFORE tickets to match cancelOrRefundBooking lock order (prevents AB-BA deadlock)
                bookingDAO.findByIdForUpdate(conn, bookingId);
                Ticket t = ticketDAO.findByCodeForUpdate(conn, code);
                if (t == null) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.NOT_FOUND,
                            "Không tìm thấy vé với mã '" + code + "'.", null);
                }
                if (staffCinemaId != null && !staffCinemaId.equals(t.getCinemaId())) {
                    conn.rollback();
                    throw new com.cinema.util.AuthorizationException("Bạn chỉ được soát vé thuộc rạp mình quản lý.");
                }

                BookingStatus bs = t.getBookingStatus();
                if (bs == BookingStatus.CANCELLED || bs == BookingStatus.EXPIRED || bs == BookingStatus.REFUNDED) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.CANCELLED,
                            "Vé đã bị hủy / hoàn tiền / hết hạn (" + bs.getLabel() + ").", t);
                }
                if (bs != BookingStatus.PAID) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.CANCELLED,
                            "Vé chưa được thanh toán (" + bs.getLabel() + ").", t);
                }
                if (!t.isShowtimeActive()) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.CANCELLED,
                            "Suất chiếu của vé này đã ngừng hoạt động.", t);
                }
                if (t.getCheckedInAt() != null) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.ALREADY_USED,
                            "Vé đã được soát lúc " + FormatUtil.dateTime(t.getCheckedInAt()) + ".", t);
                }

                LocalDateTime now = showtimeDAO.getDbNow(conn);
                LocalDate today = now.toLocalDate();
                LocalDateTime showStart = t.getShowtimeStart();
                LocalDateTime showEnd = t.getShowtimeEnd();
                LocalDate showDate = showStart != null ? showStart.toLocalDate() : null;
                boolean withinEarlyMidnightWindow = showStart != null
                        && !now.isBefore(showStart.minusHours(2))
                        && (showEnd == null || !now.isAfter(showEnd));
                if (showDate == null || (!showDate.equals(today) && !withinEarlyMidnightWindow)) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.WRONG_DATE,
                            "Vé sai ngày chiếu! Suất chiếu vào ngày " + FormatUtil.date(showDate)
                                    + " (hôm nay là " + FormatUtil.date(today) + ").", t);
                }
                if (showEnd != null && now.isAfter(showEnd)) {
                    conn.rollback();
                    return new CheckInResult(CheckInStatus.WRONG_DATE,
                            "Suất chiếu đã kết thúc lúc " + FormatUtil.dateTime(showEnd) + ".", t);
                }

                ticketDAO.markCheckedIn(conn, t.getId(), now);
                t.setCheckedInAt(now);
                conn.commit();

                return new CheckInResult(CheckInStatus.VALID,
                        "VÉ HỢP LỆ — Mời khách vào rạp!", t);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Lỗi khi soát vé: " + e.getMessage(), e);
        }
    }

    public List<Ticket> getRecentCheckIns(User actor, int limit) {
        Integer staffCinemaId = AuthorizationService.requireStaffCinemaId(actor);
        return ticketDAO.findRecentCheckedIn(limit, staffCinemaId);
    }
}
