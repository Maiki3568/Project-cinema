package com.cinema.dao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class ReportDAO extends BaseDAO {
    public record DashboardSummary(BigDecimal revenue, int ticketsSold, double occupancyRate,
                                   String topMovie, int totalBookings, int activeMovies) {}
    public record RevenueRow(String label, int bookings, int tickets, BigDecimal ticketRevenue,
                             BigDecimal foodRevenue, BigDecimal discount, BigDecimal totalRevenue) {}
    public record DailyRevenue(LocalDate date, BigDecimal revenue, int tickets) {}
    public record TopMovie(String title, int ticketsSold, BigDecimal revenue) {}

    public DashboardSummary getDashboardSummary(LocalDate from, LocalDate to) {
        BigDecimal revenue = queryOne("""
                SELECT COALESCE(SUM(total_amount), 0) FROM bookings
                WHERE payment_status = 'PAID' AND DATE(booked_at) BETWEEN ? AND ?
                """, rs -> rs.getBigDecimal(1), from, to);

        Integer bookings = queryOne("""
                SELECT COUNT(*) FROM bookings
                WHERE payment_status = 'PAID' AND DATE(booked_at) BETWEEN ? AND ?
                """, rs -> rs.getInt(1), from, to);

        Integer tickets = queryOne("""
                SELECT COUNT(*) FROM tickets t
                JOIN bookings b ON b.id = t.booking_id
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                """, rs -> rs.getInt(1), from, to);

        Double occupancy = queryOne("""
                SELECT CASE WHEN COUNT(*) = 0 THEN 0
                  ELSE (SUM(CASE WHEN ss.status = 'BOOKED' THEN 1 ELSE 0 END) * 100.0 / COUNT(*)) END
                FROM showtime_seats ss
                JOIN showtimes st ON st.id = ss.showtime_id
                JOIN seats s ON s.id = ss.seat_id
                WHERE DATE(st.start_time) BETWEEN ? AND ?
                  AND st.is_active = TRUE
                  AND s.is_active = TRUE
                  AND ss.status <> 'UNDER_REPAIR'
                """, rs -> rs.getDouble(1), from, to);

        List<TopMovie> topMovies = getTopMovies(from, to, 1);
        String topMovie = topMovies.isEmpty() ? "Chưa có dữ liệu" : topMovies.get(0).title();

        Integer activeMovies = queryOne("SELECT COUNT(*) FROM movies WHERE is_active = TRUE", rs -> rs.getInt(1));

        return new DashboardSummary(
                revenue != null ? revenue : BigDecimal.ZERO,
                tickets != null ? tickets : 0,
                occupancy != null ? occupancy : 0.0,
                topMovie,
                bookings != null ? bookings : 0,
                activeMovies != null ? activeMovies : 0
        );
    }

    public List<DailyRevenue> getDailyRevenue(LocalDate from, LocalDate to) {
        return query("""
                SELECT DATE(b.booked_at) AS d,
                  COALESCE(SUM(b.total_amount), 0) AS rev,
                  COALESCE(SUM((SELECT COUNT(*) FROM tickets t WHERE t.booking_id = b.id)), 0) AS tks
                FROM bookings b
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                GROUP BY DATE(b.booked_at)
                ORDER BY d ASC
                """, rs -> new DailyRevenue(
                getLocalDate(rs, "d"),
                rs.getBigDecimal("rev"),
                rs.getInt("tks")), from, to);
    }

    public List<TopMovie> getTopMovies(LocalDate from, LocalDate to, int limit) {
        return query("""
                SELECT m.title,
                  COUNT(t.id) AS tickets_sold,
                  COALESCE(SUM(t.price), 0) AS revenue
                FROM tickets t
                JOIN bookings b ON b.id = t.booking_id
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                JOIN showtimes st ON st.id = ss.showtime_id
                JOIN movies m ON m.id = st.movie_id
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                GROUP BY m.id, m.title
                ORDER BY tickets_sold DESC, revenue DESC
                LIMIT ?
                """, rs -> new TopMovie(
                rs.getString("title"),
                rs.getInt("tickets_sold"),
                rs.getBigDecimal("revenue")), from, to, limit);
    }

    public List<RevenueRow> getRevenueByDate(LocalDate from, LocalDate to) {
        return query("""
                SELECT DATE_FORMAT(b.booked_at, '%d/%m/%Y') AS lbl,
                  COUNT(DISTINCT b.id) AS bookings,
                  COALESCE(SUM((SELECT COUNT(*) FROM tickets t WHERE t.booking_id = b.id)), 0) AS tickets,
                  COALESCE(SUM(b.ticket_subtotal), 0) AS ticket_rev,
                  COALESCE(SUM(b.food_subtotal), 0) AS food_rev,
                  COALESCE(SUM(b.discount_amount), 0) AS disc,
                  COALESCE(SUM(b.total_amount), 0) AS total_rev
                FROM bookings b
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                GROUP BY DATE(b.booked_at), lbl
                ORDER BY DATE(b.booked_at) DESC
                """, rs -> new RevenueRow(
                rs.getString("lbl"), rs.getInt("bookings"), rs.getInt("tickets"),
                rs.getBigDecimal("ticket_rev"), rs.getBigDecimal("food_rev"),
                rs.getBigDecimal("disc"), rs.getBigDecimal("total_rev")), from, to);
    }

    public List<RevenueRow> getRevenueByMovie(LocalDate from, LocalDate to) {
        return query("""
                SELECT m.title AS lbl,
                  COUNT(DISTINCT b.id) AS bookings,
                  COUNT(t.id) AS tickets,
                  COALESCE(SUM(t.price), 0) AS ticket_rev,
                  0 AS food_rev,
                  0 AS disc,
                  COALESCE(SUM(t.price), 0) AS total_rev
                FROM tickets t
                JOIN bookings b ON b.id = t.booking_id
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                JOIN showtimes st ON st.id = ss.showtime_id
                JOIN movies m ON m.id = st.movie_id
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                GROUP BY m.id, m.title
                ORDER BY total_rev DESC
                """, rs -> new RevenueRow(
                rs.getString("lbl"), rs.getInt("bookings"), rs.getInt("tickets"),
                rs.getBigDecimal("ticket_rev"), rs.getBigDecimal("food_rev"),
                rs.getBigDecimal("disc"), rs.getBigDecimal("total_rev")), from, to);
    }

    public List<RevenueRow> getRevenueByCinema(LocalDate from, LocalDate to) {
        return query("""
                SELECT c.name AS lbl,
                  COUNT(DISTINCT b.id) AS bookings,
                  COUNT(t.id) AS tickets,
                  COALESCE(SUM(t.price), 0) AS ticket_rev,
                  0 AS food_rev,
                  0 AS disc,
                  COALESCE(SUM(t.price), 0) AS total_rev
                FROM tickets t
                JOIN bookings b ON b.id = t.booking_id
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                JOIN showtimes st ON st.id = ss.showtime_id
                JOIN theaters th ON th.id = st.theater_id
                JOIN cinemas c ON c.id = th.cinema_id
                WHERE b.payment_status = 'PAID' AND DATE(b.booked_at) BETWEEN ? AND ?
                GROUP BY c.id, c.name
                ORDER BY total_rev DESC
                """, rs -> new RevenueRow(
                rs.getString("lbl"), rs.getInt("bookings"), rs.getInt("tickets"),
                rs.getBigDecimal("ticket_rev"), rs.getBigDecimal("food_rev"),
                rs.getBigDecimal("disc"), rs.getBigDecimal("total_rev")), from, to);
    }
}
