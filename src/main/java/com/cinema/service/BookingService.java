package com.cinema.service;

import com.cinema.dao.BookingDAO;
import com.cinema.dao.FoodDAO;
import com.cinema.dao.PaymentDAO;
import com.cinema.dao.PromotionDAO;
import com.cinema.dao.ShowtimeDAO;
import com.cinema.dao.ShowtimeSeatDAO;
import com.cinema.dao.TicketDAO;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.FoodItem;
import com.cinema.model.FoodOrder;
import com.cinema.model.Payment;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Promotion;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.Ticket;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.security.AuthorizationService;
import com.cinema.util.AuthorizationException;
import com.cinema.util.ConflictException;
import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Full transactional booking lifecycle:
 * - Hold seats for 5 minutes (PENDING) with FOR UPDATE locking to prevent double booking
 * - Auto-expire overdue holds releasing seats and restoring food stock
 * - Atomic payment inside transaction (prevents double payment, fixes legacy bug #10)
 * - Cancel PENDING / Refund PAID (>= 2h before showtime, unchecked-in), releasing seats while keeping history (fixes legacy bug #6)
 */
public class BookingService {
    private static final Logger log = LoggerFactory.getLogger(BookingService.class);
    public static final int HOLD_MINUTES = 5;
    public static final int REFUND_CUTOFF_HOURS = 2;
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingDAO bookingDAO = new BookingDAO();
    private final ShowtimeDAO showtimeDAO = new ShowtimeDAO();
    private final ShowtimeSeatDAO showtimeSeatDAO = new ShowtimeSeatDAO();
    private final TicketDAO ticketDAO = new TicketDAO();
    private final FoodDAO foodDAO = new FoodDAO();
    private final PromotionDAO promotionDAO = new PromotionDAO();
    private final PaymentDAO paymentDAO = new PaymentDAO();

    public record SeatSelection(int seatId, TicketType ticketType) {}
    public record FoodSelection(int foodItemId, int quantity) {}

    public Promotion validatePromotionCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ValidationException("Vui lòng nhập mã khuyến mãi.");
        }
        Promotion p = promotionDAO.findByCode(code);
        if (p == null) {
            throw new ValidationException("Không tìm thấy mã khuyến mãi '" + code.trim().toUpperCase() + "'.");
        }
        if (!p.isActive()) {
            throw new ValidationException("Mã khuyến mãi '" + p.getCode() + "' đang tạm ngừng áp dụng.");
        }
        if (!p.isValidToday()) {
            throw new ValidationException("Mã khuyến mãi '" + p.getCode() + "' đã hết hạn.");
        }
        return p;
    }

    /**
     * Releases all PENDING bookings whose expires_at < NOW().
     * Restores reserved seats and decremented food stock atomically.
     */
    public int expireOverdueBookings() {
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                List<Integer> expiredIds = bookingDAO.findExpiredPendingIdsForUpdate(conn);
                for (int bookingId : expiredIds) {
                    releaseBookingResources(conn, bookingId, BookingStatus.EXPIRED);
                }
                conn.commit();
                if (!expiredIds.isEmpty()) {
                    log.info("Đã tự động hủy {} đơn giữ ghế quá hạn.", expiredIds.size());
                }
                return expiredIds.size();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Lỗi khi giải phóng đơn quá hạn", e);
            throw new DataAccessException("Lỗi kiểm tra đơn giữ ghế quá hạn: " + e.getMessage(), e);
        }
    }

    /**
     * Holds seats and creates a PENDING booking valid for HOLD_MINUTES.
     * Supports both customer online booking and staff walk-in POS sale.
     */
    public Booking holdSeatsAndCreateBooking(User actor, int showtimeId, List<SeatSelection> seatSelections,
                                             List<FoodSelection> foodSelections, String promoCode,
                                             boolean isCounterSale, String customerName, String customerPhone) {
        AuthorizationService.requireLoggedIn(actor);
        if (isCounterSale) {
            AuthorizationService.requireStaffCinemaId(actor);
        }
        if (seatSelections == null || seatSelections.isEmpty()) {
            throw new ValidationException("Vui lòng chọn ít nhất một ghế.");
        }

        // First clean up any expired holds so seats are up to date
        expireOverdueBookings();

        List<Integer> requestedSeatIds = seatSelections.stream().map(SeatSelection::seatId).distinct().toList();
        if (requestedSeatIds.size() != seatSelections.size()) {
            throw new ValidationException("Danh sách ghế bị trùng lặp.");
        }
        Map<Integer, TicketType> typeBySeatId = seatSelections.stream()
                .collect(Collectors.toMap(SeatSelection::seatId, s -> s.ticketType() != null ? s.ticketType() : TicketType.ADULT));

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Showtime showtime = showtimeDAO.findById(conn, showtimeId);
                if (showtime == null || !showtime.isActive() || !showtimeDAO.isFullyActive(conn, showtimeId)) {
                    throw new ValidationException("Suất chiếu không tồn tại hoặc phim/phòng/rạp đã ngừng hoạt động.");
                }
                if (isCounterSale) {
                    AuthorizationService.requireCinemaScope(actor, showtime.getCinemaId());
                }
                if (showtimeDAO.hasStarted(conn, showtimeId)) {
                    throw new ValidationException("Không thể đặt vé cho suất chiếu đã bắt đầu.");
                }

                // Lock seats in deterministic ID order to avoid deadlocks
                List<ShowtimeSeat> lockedSeats = showtimeSeatDAO.findByIdsForUpdate(conn, showtimeId, requestedSeatIds);
                if (lockedSeats.size() != requestedSeatIds.size()) {
                    throw new ConflictException("Một số ghế không tồn tại cho suất chiếu này.");
                }
                for (ShowtimeSeat ss : lockedSeats) {
                    if (ss.isBroken() || ss.getStatus() == ShowtimeSeat.Status.UNDER_REPAIR) {
                        throw new ConflictException("Ghế " + ss.getSeatLabel() + " đang hỏng/bảo trì, vui lòng chọn ghế khác.");
                    }
                    if (ss.getStatus() != ShowtimeSeat.Status.AVAILABLE) {
                        throw new ConflictException("Ghế " + ss.getSeatLabel() + " đã có người giữ hoặc đã bán. Sơ đồ sẽ tự tải lại.");
                    }
                }

                // Reserve seats atomically
                List<Integer> ssIds = lockedSeats.stream().map(ShowtimeSeat::getId).toList();
                if (!showtimeSeatDAO.markStatusIfCurrent(conn, ssIds, ShowtimeSeat.Status.AVAILABLE, ShowtimeSeat.Status.RESERVED)) {
                    throw new ConflictException("Ghế vừa được người khác chọn. Sơ đồ sẽ tự tải lại.");
                }

                // Validate promotion inside transaction using DB clock
                LocalDate dbToday = showtimeDAO.getDbNow(conn).toLocalDate();
                Promotion promo = null;
                if (promoCode != null && !promoCode.isBlank()) {
                    promo = promotionDAO.findByCode(conn, promoCode);
                    if (promo == null || !promo.isValidOn(dbToday)) {
                        throw new ValidationException("Mã khuyến mãi không hợp lệ hoặc đã hết hạn.");
                    }
                }

                // Validate & atomically decrement food stock inside transaction
                List<FoodOrder> preparedFood = new ArrayList<>();
                List<PricingService.FoodLine> foodLines = new ArrayList<>();
                if (foodSelections != null) {
                    List<FoodSelection> sortedFood = foodSelections.stream()
                            .filter(f -> f.quantity() > 0)
                            .sorted(Comparator.comparingInt(FoodSelection::foodItemId))
                            .toList();
                    for (FoodSelection fs : sortedFood) {
                        FoodItem fi = foodDAO.findItemByIdForUpdate(conn, fs.foodItemId());
                        if (fi == null || !fi.isActive() || !fi.isFoodAvailable()) {
                            throw new ValidationException("Món bắp nước đã chọn hiện ngừng bán.");
                        }
                        if (!foodDAO.decrementStock(conn, fi.getId(), fs.quantity())) {
                            throw new ConflictException("Món '" + fi.getDisplayName() + "' không đủ tồn kho (còn " + fi.getStockQuantity() + ").");
                        }
                        FoodOrder fo = new FoodOrder();
                        fo.setFoodItemId(fi.getId());
                        fo.setQuantity(fs.quantity());
                        fo.setPriceAtBooking(fi.getPrice());
                        preparedFood.add(fo);
                        foodLines.add(new PricingService.FoodLine(fi.getPrice(), fs.quantity()));
                    }
                }

                // Compute prices via single source of truth PricingService
                List<BigDecimal> ticketPrices = new ArrayList<>();
                List<Ticket> preparedTickets = new ArrayList<>();
                for (ShowtimeSeat ss : lockedSeats) {
                    TicketType tt = typeBySeatId.getOrDefault(ss.getSeatId(), TicketType.ADULT);
                    BigDecimal price = PricingService.calculateTicketPrice(ss, tt);
                    ticketPrices.add(price);

                    Ticket tk = new Ticket();
                    tk.setTicketCode(generateTicketCode());
                    tk.setShowtimeSeatId(ss.getId());
                    tk.setTicketType(tt);
                    tk.setPrice(price);
                    preparedTickets.add(tk);
                }

                PricingService.PriceBreakdown breakdown = PricingService.calculateTotal(
                        ticketPrices, promo, foodLines, dbToday);

                Booking booking = new Booking();
                booking.setBookingCode(generateBookingCode());
                booking.setTicketSubtotal(breakdown.ticketSubtotal());
                booking.setDiscountAmount(breakdown.discountAmount());
                booking.setFoodSubtotal(breakdown.foodSubtotal());
                booking.setTotalAmount(breakdown.totalAmount());
                booking.setPaymentStatus(BookingStatus.PENDING);
                booking.setPromotionId(promo != null ? promo.getId() : null);
                if (isCounterSale) {
                    booking.setUserId(null);
                    booking.setStaffId(actor.getStaffId());
                    booking.setCustomerName(customerName != null && !customerName.isBlank() ? customerName.trim() : null);
                    booking.setCustomerPhone(customerPhone != null && !customerPhone.isBlank() ? customerPhone.trim() : null);
                } else {
                    booking.setUserId(actor.getId());
                }

                int bookingId = bookingDAO.insertPendingWithDbClock(conn, booking, HOLD_MINUTES);
                for (Ticket tk : preparedTickets) {
                    tk.setBookingId(bookingId);
                    ticketDAO.insert(conn, tk);
                }
                for (FoodOrder fo : preparedFood) {
                    fo.setBookingId(bookingId);
                    foodDAO.insertFoodOrder(conn, fo);
                }

                conn.commit();
                return getBookingDetail(actor, bookingId);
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
            log.error("Lỗi giữ ghế tạo đơn", e);
            throw new DataAccessException("Không thể giữ ghế: " + e.getMessage(), e);
        }
    }

    /**
     * Atomic single-transaction counter POS sale: holds seats, decrements food stock,
     * validates payment (including CASH received >= total), records booking as PAID,
     * tickets, food orders, and payment. Any failure rolls back the entire transaction.
     */
    public Booking createAndPayCounterSale(User actor, int showtimeId, List<SeatSelection> seatSelections,
                                           List<FoodSelection> foodSelections, String promoCode,
                                           String customerName, String customerPhone,
                                           PaymentMethod method, BigDecimal cashReceived) {
        AuthorizationService.requireStaffCinemaId(actor);
        if (method == null) throw new ValidationException("Vui lòng chọn phương thức thanh toán.");
        if (seatSelections == null || seatSelections.isEmpty()) {
            throw new ValidationException("Vui lòng chọn ít nhất một ghế.");
        }

        expireOverdueBookings();

        List<Integer> requestedSeatIds = seatSelections.stream().map(SeatSelection::seatId).distinct().toList();
        if (requestedSeatIds.size() != seatSelections.size()) {
            throw new ValidationException("Danh sách ghế bị trùng lặp.");
        }
        Map<Integer, TicketType> typeBySeatId = seatSelections.stream()
                .collect(Collectors.toMap(SeatSelection::seatId, s -> s.ticketType() != null ? s.ticketType() : TicketType.ADULT));

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Showtime showtime = showtimeDAO.findById(conn, showtimeId);
                if (showtime == null || !showtime.isActive() || !showtimeDAO.isFullyActive(conn, showtimeId)) {
                    throw new ValidationException("Suất chiếu không tồn tại hoặc phim/phòng/rạp đã ngừng hoạt động.");
                }
                AuthorizationService.requireCinemaScope(actor, showtime.getCinemaId());
                if (showtimeDAO.hasStarted(conn, showtimeId)) {
                    throw new ValidationException("Không thể bán vé cho suất chiếu đã bắt đầu.");
                }

                List<ShowtimeSeat> lockedSeats = showtimeSeatDAO.findByIdsForUpdate(conn, showtimeId, requestedSeatIds);
                if (lockedSeats.size() != requestedSeatIds.size()) {
                    throw new ConflictException("Một số ghế không tồn tại cho suất chiếu này.");
                }
                for (ShowtimeSeat ss : lockedSeats) {
                    if (ss.isBroken() || ss.getStatus() == ShowtimeSeat.Status.UNDER_REPAIR) {
                        throw new ConflictException("Ghế " + ss.getSeatLabel() + " đang hỏng/bảo trì, vui lòng chọn ghế khác.");
                    }
                    if (ss.getStatus() != ShowtimeSeat.Status.AVAILABLE) {
                        throw new ConflictException("Ghế " + ss.getSeatLabel() + " đã có người giữ hoặc đã bán. Sơ đồ sẽ tự tải lại.");
                    }
                }

                List<Integer> ssIds = lockedSeats.stream().map(ShowtimeSeat::getId).toList();
                if (!showtimeSeatDAO.markStatusIfCurrent(conn, ssIds, ShowtimeSeat.Status.AVAILABLE, ShowtimeSeat.Status.BOOKED)) {
                    throw new ConflictException("Ghế vừa được người khác chọn. Sơ đồ sẽ tự tải lại.");
                }

                Promotion promo = null;
                if (promoCode != null && !promoCode.isBlank()) {
                    promo = promotionDAO.findByCode(conn, promoCode);
                    if (promo == null || !promo.isValidOn(showtimeDAO.getDbNow(conn).toLocalDate())) {
                        throw new ValidationException("Mã khuyến mãi không hợp lệ hoặc đã hết hạn.");
                    }
                }

                List<FoodOrder> preparedFood = new ArrayList<>();
                List<PricingService.FoodLine> foodLines = new ArrayList<>();
                if (foodSelections != null) {
                    List<FoodSelection> sortedFood = foodSelections.stream()
                            .filter(f -> f.quantity() > 0)
                            .sorted(Comparator.comparingInt(FoodSelection::foodItemId))
                            .toList();
                    for (FoodSelection fs : sortedFood) {
                        FoodItem fi = foodDAO.findItemByIdForUpdate(conn, fs.foodItemId());
                        if (fi == null || !fi.isActive() || !fi.isFoodAvailable()) {
                            throw new ValidationException("Món bắp nước đã chọn hiện ngừng bán.");
                        }
                        if (!foodDAO.decrementStock(conn, fi.getId(), fs.quantity())) {
                            throw new ConflictException("Món '" + fi.getDisplayName() + "' không đủ tồn kho (còn " + fi.getStockQuantity() + ").");
                        }
                        FoodOrder fo = new FoodOrder();
                        fo.setFoodItemId(fi.getId());
                        fo.setQuantity(fs.quantity());
                        fo.setPriceAtBooking(fi.getPrice());
                        preparedFood.add(fo);
                        foodLines.add(new PricingService.FoodLine(fi.getPrice(), fs.quantity()));
                    }
                }

                List<BigDecimal> ticketPrices = new ArrayList<>();
                List<Ticket> preparedTickets = new ArrayList<>();
                for (ShowtimeSeat ss : lockedSeats) {
                    TicketType tt = typeBySeatId.getOrDefault(ss.getSeatId(), TicketType.ADULT);
                    BigDecimal price = PricingService.calculateTicketPrice(ss, tt);
                    ticketPrices.add(price);

                    Ticket tk = new Ticket();
                    tk.setTicketCode(generateTicketCode());
                    tk.setShowtimeSeatId(ss.getId());
                    tk.setTicketType(tt);
                    tk.setPrice(price);
                    preparedTickets.add(tk);
                }

                LocalDate dbToday = showtimeDAO.getDbNow(conn).toLocalDate();
                PricingService.PriceBreakdown breakdown = PricingService.calculateTotal(
                        ticketPrices, promo, foodLines, dbToday);

                BigDecimal change = null;
                BigDecimal received = null;
                if (method == PaymentMethod.CASH) {
                    if (cashReceived == null || cashReceived.compareTo(breakdown.totalAmount()) < 0) {
                        throw new ValidationException("Tiền khách đưa phải lớn hơn hoặc bằng tổng tiền đơn hàng.");
                    }
                    received = cashReceived;
                    change = cashReceived.subtract(breakdown.totalAmount());
                }

                Booking booking = new Booking();
                booking.setBookingCode(generateBookingCode());
                booking.setTicketSubtotal(breakdown.ticketSubtotal());
                booking.setDiscountAmount(breakdown.discountAmount());
                booking.setFoodSubtotal(breakdown.foodSubtotal());
                booking.setTotalAmount(breakdown.totalAmount());
                booking.setPaymentStatus(BookingStatus.PAID);
                booking.setPromotionId(promo != null ? promo.getId() : null);
                booking.setUserId(null);
                booking.setStaffId(actor.getStaffId());
                booking.setCustomerName(customerName != null && !customerName.isBlank() ? customerName.trim() : null);
                booking.setCustomerPhone(customerPhone != null && !customerPhone.isBlank() ? customerPhone.trim() : null);

                int bookingId = bookingDAO.insertPaidWithDbClock(conn, booking);
                for (Ticket tk : preparedTickets) {
                    tk.setBookingId(bookingId);
                    ticketDAO.insert(conn, tk);
                }
                for (FoodOrder fo : preparedFood) {
                    fo.setBookingId(bookingId);
                    foodDAO.insertFoodOrder(conn, fo);
                }

                Payment payment = new Payment();
                payment.setBookingId(bookingId);
                payment.setAmount(booking.getTotalAmount());
                payment.setMethod(method);
                payment.setTransactionId((method.isSimulated() ? "SIM-" : "CASH-") + generateShortToken(10));
                payment.setCashReceived(received);
                payment.setChangeAmount(change);
                payment.setPaymentDate(null);
                paymentDAO.insert(conn, payment);

                conn.commit();
                return getBookingDetail(actor, bookingId);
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
            log.error("Lỗi bán vé tại quầy", e);
            throw new DataAccessException("Không thể bán vé tại quầy: " + e.getMessage(), e);
        }
    }

    /**
     * Completes payment inside a single transaction with row locking (fixes legacy bug #10).
     * CASH is restricted to STAFF / ADMIN counter sales only.
     */
    public Booking payBooking(User actor, int bookingId, PaymentMethod method, BigDecimal cashReceived) {
        AuthorizationService.requireLoggedIn(actor);
        if (method == null) throw new ValidationException("Vui lòng chọn phương thức thanh toán.");
        if (method == PaymentMethod.CASH && actor.getRole() != UserRole.STAFF && actor.getRole() != UserRole.ADMIN) {
            throw new AuthorizationException("Phương thức tiền mặt chỉ dành cho nhân viên tại quầy.");
        }

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Booking b = bookingDAO.findByIdForUpdate(conn, bookingId);
                if (b == null) throw new ValidationException("Không tìm thấy đơn đặt vé.");
                Integer bookingCinemaId = bookingDAO.findCinemaIdByBooking(conn, bookingId);
                if (method == PaymentMethod.CASH) {
                    AuthorizationService.requireCinemaScope(actor, bookingCinemaId);
                }
                AuthorizationService.requireBookingAccess(actor, b, bookingCinemaId);

                if (b.getPaymentStatus() == BookingStatus.PAID) {
                    throw new ConflictException("Đơn đặt vé này đã được thanh toán trước đó.");
                }
                if (b.getPaymentStatus() != BookingStatus.PENDING) {
                    throw new ConflictException("Không thể thanh toán đơn đang ở trạng thái: " + b.getPaymentStatus().getLabel());
                }
                if (bookingDAO.isExpired(conn, bookingId)) {
                    releaseBookingResources(conn, bookingId, BookingStatus.EXPIRED);
                    conn.commit();
                    throw new ConflictException("Thời gian giữ ghế đã hết hạn. Vui lòng đặt lại.");
                }
                Integer showtimeId = bookingDAO.findShowtimeIdByBooking(conn, bookingId);
                if (showtimeId != null) {
                    Showtime st = showtimeDAO.findById(conn, showtimeId);
                    if (st == null || !st.isActive() || !showtimeDAO.isFullyActive(conn, showtimeId)) {
                        releaseBookingResources(conn, bookingId, BookingStatus.EXPIRED);
                        conn.commit();
                        throw new ConflictException("Suất chiếu đã ngừng hoạt động. Đơn giữ ghế đã được giải phóng.");
                    }
                    if (showtimeDAO.hasStarted(conn, showtimeId)) {
                        releaseBookingResources(conn, bookingId, BookingStatus.EXPIRED);
                        conn.commit();
                        throw new ConflictException("Suất chiếu đã bắt đầu. Đơn giữ ghế đã được giải phóng.");
                    }
                }

                BigDecimal change = null;
                BigDecimal received = null;
                if (method == PaymentMethod.CASH) {
                    if (cashReceived == null || cashReceived.compareTo(b.getTotalAmount()) < 0) {
                        throw new ValidationException("Tiền khách đưa phải lớn hơn hoặc bằng tổng tiền đơn hàng.");
                    }
                    received = cashReceived;
                    change = cashReceived.subtract(b.getTotalAmount());
                }

                if (!bookingDAO.updateStatusIfCurrent(conn, bookingId, BookingStatus.PENDING, BookingStatus.PAID)) {
                    throw new ConflictException("Trạng thái đơn vừa thay đổi, không thể thanh toán.");
                }
                showtimeSeatDAO.updateStatusByBooking(conn, bookingId, ShowtimeSeat.Status.BOOKED);

                Payment payment = new Payment();
                payment.setBookingId(bookingId);
                payment.setAmount(b.getTotalAmount());
                payment.setMethod(method);
                payment.setTransactionId((method.isSimulated() ? "SIM-" : "CASH-") + generateShortToken(10));
                payment.setCashReceived(received);
                payment.setChangeAmount(change);
                payment.setPaymentDate(null);
                paymentDAO.insert(conn, payment);

                conn.commit();
                return getBookingDetail(actor, bookingId);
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
            log.error("Lỗi thanh toán đơn {}", bookingId, e);
            throw new DataAccessException("Thanh toán thất bại: " + e.getMessage(), e);
        }
    }

    /**
     * Cancels a PENDING booking (-> CANCELLED) or refunds a PAID booking (-> REFUNDED).
     * PAID refunds require >= 2 hours before showtime AND no checked-in tickets.
     */
    public Booking cancelOrRefundBooking(User actor, int bookingId) {
        AuthorizationService.requireLoggedIn(actor);
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Booking b = bookingDAO.findByIdForUpdate(conn, bookingId);
                if (b == null) throw new ValidationException("Không tìm thấy đơn đặt vé.");
                Integer bookingCinemaId = bookingDAO.findCinemaIdByBooking(conn, bookingId);
                AuthorizationService.requireBookingAccess(actor, b, bookingCinemaId);

                if (b.getPaymentStatus() == BookingStatus.PENDING) {
                    releaseBookingResources(conn, bookingId, BookingStatus.CANCELLED);
                } else if (b.getPaymentStatus() == BookingStatus.PAID) {
                    List<Ticket> tickets = ticketDAO.findByBookingId(conn, bookingId);
                    if (!tickets.isEmpty()) {
                        for (Ticket tk : tickets) {
                            if (tk.getCheckedInAt() != null) {
                                throw new ConflictException("Vé " + tk.getTicketCode() + " đã soát cổng, không thể hoàn tiền.");
                            }
                        }
                        LocalDateTime showStart = tickets.get(0).getShowtimeStart();
                        LocalDateTime dbNow = showtimeDAO.getDbNow(conn);
                        if (showStart != null && showStart.isBefore(dbNow.plusHours(REFUND_CUTOFF_HOURS))) {
                            throw new ConflictException("Chỉ có thể hủy/hoàn vé đã thanh toán trước giờ chiếu ít nhất "
                                    + REFUND_CUTOFF_HOURS + " giờ.");
                        }
                    }
                    releaseBookingResources(conn, bookingId, BookingStatus.REFUNDED);
                } else {
                    throw new ConflictException("Không thể hủy đơn ở trạng thái: " + b.getPaymentStatus().getLabel());
                }

                conn.commit();
                return getBookingDetail(actor, bookingId);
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
            log.error("Lỗi hủy/hoàn đơn {}", bookingId, e);
            throw new DataAccessException("Không thể hủy/hoàn vé: " + e.getMessage(), e);
        }
    }

    public List<Booking> getMyBookings(User actor) {
        AuthorizationService.requireLoggedIn(actor);
        expireOverdueBookings();
        return bookingDAO.findByUserId(actor.getId());
    }

    public List<Booking> searchBookings(User actor, String keyword, LocalDate fromDate, LocalDate toDate, BookingStatus status) {
        Integer cinemaScope = AuthorizationService.requireStaffCinemaId(actor);
        expireOverdueBookings();
        return bookingDAO.search(keyword, fromDate, toDate, status, cinemaScope);
    }

    public Booking getBookingDetail(User actor, int bookingId) {
        AuthorizationService.requireLoggedIn(actor);
        Booking b = bookingDAO.findById(bookingId);
        if (b == null) return null;
        AuthorizationService.requireBookingAccess(actor, b, b.getCinemaId());
        b.setTickets(ticketDAO.findByBookingId(bookingId));
        b.setFoodOrders(foodDAO.findOrdersByBookingId(bookingId));
        b.setPayments(paymentDAO.findByBookingId(bookingId));
        return b;
    }

    private void releaseBookingResources(Connection conn, int bookingId, BookingStatus targetStatus) throws SQLException {
        // Release seats back to AVAILABLE (only if not broken)
        showtimeSeatDAO.updateStatusByBooking(conn, bookingId, ShowtimeSeat.Status.AVAILABLE);
        // Set active_seat_flag = NULL so seats can be resold while keeping ticket history!
        ticketDAO.deactivateByBooking(conn, bookingId);
        // Restore food stock
        List<FoodOrder> orders = foodDAO.findOrdersByBookingId(conn, bookingId);
        for (FoodOrder fo : orders) {
            foodDAO.restoreStock(conn, fo.getFoodItemId(), fo.getQuantity());
        }
        bookingDAO.updateStatus(conn, bookingId, targetStatus);
    }

    private String generateBookingCode() {
        String datePart = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        return "BK-" + datePart + "-" + generateShortToken(5);
    }

    private String generateTicketCode() {
        return "TK-" + generateShortToken(8);
    }

    private String generateShortToken(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }
}
