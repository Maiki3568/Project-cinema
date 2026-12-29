package com.cinema.service;

import com.cinema.dao.MovieDAO;
import com.cinema.dao.ShowtimeDAO;
import com.cinema.dao.ShowtimeSeatDAO;
import com.cinema.model.Movie;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;
import com.cinema.util.ConflictException;
import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import com.cinema.util.FormatUtil;
import com.cinema.util.ValidationException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Manages showtimes with strict cleaning-buffer overlap validation ([start, start + duration + 15 min]).
 * Fixes legacy bug #7.
 */
public class ShowtimeService {
    public static final int CLEANING_BUFFER_MINUTES = 15;

    private final ShowtimeDAO showtimeDAO = new ShowtimeDAO();
    private final ShowtimeSeatDAO showtimeSeatDAO = new ShowtimeSeatDAO();
    private final MovieDAO movieDAO = new MovieDAO();

    public List<Showtime> findShowtimes(Integer movieId, Integer cinemaId, Integer theaterId,
                                        LocalDate date, boolean onlyUpcoming, boolean includeInactive) {
        return showtimeDAO.findByFilter(movieId, cinemaId, theaterId, date, onlyUpcoming, includeInactive);
    }

    public Showtime getById(int id) {
        return showtimeDAO.findById(id);
    }

    public List<ShowtimeSeat> getShowtimeSeats(int showtimeId) {
        return showtimeSeatDAO.findByShowtimeId(showtimeId);
    }

    public int createShowtime(User actor, int movieId, int theaterId, LocalDateTime startTime, BigDecimal basePrice) {
        AuthorizationService.requireAdmin(actor);
        validateBasic(movieId, theaterId, startTime, basePrice);

        Movie movie = movieDAO.findById(movieId);
        if (movie == null) throw new ValidationException("Không tìm thấy phim đã chọn.");
        LocalDateTime endTime = startTime.plusMinutes(movie.getDurationMinutes());

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                showtimeDAO.lockTheater(conn, theaterId);
                LocalDateTime dbNow = showtimeDAO.getDbNow(conn);
                if (startTime.isBefore(dbNow)) {
                    throw new ValidationException("Không thể tạo suất chiếu ở thời điểm quá khứ.");
                }
                Showtime conflict = showtimeDAO.findConflicting(conn, theaterId, startTime, endTime, CLEANING_BUFFER_MINUTES, null);
                if (conflict != null) {
                    throw new ConflictException(buildConflictMessage(conflict));
                }
                Showtime st = new Showtime();
                st.setMovieId(movieId);
                st.setTheaterId(theaterId);
                st.setStartTime(startTime);
                st.setEndTime(endTime);
                st.setBasePrice(basePrice);
                st.setActive(true);
                int id = showtimeDAO.insert(conn, st);
                showtimeSeatDAO.populateForShowtime(conn, id, theaterId);
                conn.commit();
                return id;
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
            throw new DataAccessException("Không thể tạo suất chiếu: " + e.getMessage(), e);
        }
    }

    public void updateShowtime(User actor, int showtimeId, int movieId, int theaterId,
                               LocalDateTime startTime, BigDecimal basePrice, boolean active) {
        AuthorizationService.requireAdmin(actor);
        validateBasic(movieId, theaterId, startTime, basePrice);

        Movie movie = movieDAO.findById(movieId);
        if (movie == null) throw new ValidationException("Không tìm thấy phim đã chọn.");
        LocalDateTime endTime = startTime.plusMinutes(movie.getDurationMinutes());

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                showtimeDAO.lockTheater(conn, theaterId);
                Showtime existing = showtimeDAO.findById(conn, showtimeId);
                if (existing == null) throw new ValidationException("Không tìm thấy suất chiếu.");
                boolean detailsChanged = existing.getMovieId() != movieId
                        || existing.getTheaterId() != theaterId
                        || !existing.getStartTime().equals(startTime)
                        || existing.getBasePrice().compareTo(basePrice) != 0;
                if (showtimeDAO.hasBookings(conn, showtimeId) && detailsChanged) {
                    throw new ConflictException("Suất chiếu đã có vé đặt, không thể đổi phim, phòng, giờ chiếu hoặc giá cơ bản.");
                }
                if (!existing.getStartTime().equals(startTime) && startTime.isBefore(showtimeDAO.getDbNow(conn))) {
                    throw new ValidationException("Không thể đổi giờ chiếu về thời điểm quá khứ.");
                }
                boolean theaterChanged = existing.getTheaterId() != theaterId;
                if (active) {
                    Showtime conflict = showtimeDAO.findConflicting(conn, theaterId, startTime, endTime,
                            CLEANING_BUFFER_MINUTES, showtimeId);
                    if (conflict != null) {
                        throw new ConflictException(buildConflictMessage(conflict));
                    }
                }
                existing.setMovieId(movieId);
                existing.setTheaterId(theaterId);
                existing.setStartTime(startTime);
                existing.setEndTime(endTime);
                existing.setBasePrice(basePrice);
                existing.setActive(active);
                showtimeDAO.update(conn, existing);
                if (theaterChanged) {
                    showtimeSeatDAO.deleteByShowtimeId(conn, showtimeId);
                }
                showtimeSeatDAO.populateForShowtime(conn, showtimeId, theaterId);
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
            throw new DataAccessException("Không thể cập nhật suất chiếu: " + e.getMessage(), e);
        }
    }

    public void deleteOrDeactivate(User actor, int showtimeId) {
        AuthorizationService.requireAdmin(actor);
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Showtime existing = showtimeDAO.findById(conn, showtimeId);
                if (existing == null) {
                    conn.rollback();
                    return;
                }
                showtimeDAO.lockTheater(conn, existing.getTheaterId());
                if (showtimeDAO.hasBookings(conn, showtimeId)) {
                    showtimeDAO.setActive(conn, showtimeId, false);
                } else {
                    showtimeDAO.deleteHard(conn, showtimeId);
                }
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
            throw new DataAccessException("Không thể xóa/ngừng suất chiếu: " + e.getMessage(), e);
        }
    }

    private void validateBasic(int movieId, int theaterId, LocalDateTime startTime, BigDecimal basePrice) {
        if (movieId <= 0) throw new ValidationException("Vui lòng chọn phim.");
        if (theaterId <= 0) throw new ValidationException("Vui lòng chọn phòng chiếu.");
        if (startTime == null) throw new ValidationException("Vui lòng chọn ngày và giờ chiếu.");
        if (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException("Giá cơ bản phải lớn hơn 0.");
        }
    }

    private String buildConflictMessage(Showtime c) {
        return String.format(
                "Trùng giờ phòng %s với suất '%s' (%s %s – %s, cộng %d phút dọn phòng).",
                c.getTheaterName(),
                c.getMovieTitle(),
                FormatUtil.dateFromDateTime(c.getStartTime()),
                FormatUtil.time(c.getStartTime()),
                FormatUtil.time(c.getEndTime()),
                CLEANING_BUFFER_MINUTES
        );
    }
}
