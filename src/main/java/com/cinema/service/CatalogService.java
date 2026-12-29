package com.cinema.service;

import com.cinema.dao.CinemaDAO;
import com.cinema.dao.CityDAO;
import com.cinema.dao.FoodDAO;
import com.cinema.dao.GenreDAO;
import com.cinema.dao.PromotionDAO;
import com.cinema.dao.SeatDAO;
import com.cinema.dao.StaffDAO;
import com.cinema.dao.TheaterDAO;
import com.cinema.dao.UserDAO;
import com.cinema.model.Cinema;
import com.cinema.model.City;
import com.cinema.model.Food;
import com.cinema.model.FoodItem;
import com.cinema.model.Genre;
import com.cinema.model.Promotion;
import com.cinema.model.Seat;
import com.cinema.model.SeatType;
import com.cinema.model.Staff;
import com.cinema.model.Theater;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.security.AuthorizationService;
import com.cinema.security.PasswordUtil;
import com.cinema.util.ValidationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * Service handling all catalog & administration CRUD with strict ADMIN authorization.
 */
public class CatalogService {
    private final CityDAO cityDAO = new CityDAO();
    private final CinemaDAO cinemaDAO = new CinemaDAO();
    private final TheaterDAO theaterDAO = new TheaterDAO();
    private final SeatDAO seatDAO = new SeatDAO();
    private final GenreDAO genreDAO = new GenreDAO();
    private final FoodDAO foodDAO = new FoodDAO();
    private final PromotionDAO promotionDAO = new PromotionDAO();
    private final StaffDAO staffDAO = new StaffDAO();
    private final UserDAO userDAO = new UserDAO();

    // --- Cities ---
    public List<City> listCities(boolean includeInactive) { return cityDAO.findAll(includeInactive); }
    public int saveCity(User actor, City city) {
        AuthorizationService.requireAdmin(actor);
        if (city.getName() == null || city.getName().isBlank()) throw new ValidationException("Tên thành phố không được để trống.");
        if (city.getId() <= 0) return cityDAO.insert(city);
        cityDAO.update(city);
        return city.getId();
    }
    public void setCityActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        cityDAO.setActive(id, active);
    }

    // --- Cinemas ---
    public List<Cinema> listCinemas(boolean includeInactive) { return cinemaDAO.findAll(includeInactive); }
    public int saveCinema(User actor, Cinema c) {
        AuthorizationService.requireAdmin(actor);
        if (c.getName() == null || c.getName().isBlank()) throw new ValidationException("Tên rạp không được để trống.");
        if (c.getAddress() == null || c.getAddress().isBlank()) throw new ValidationException("Địa chỉ rạp không được để trống.");
        if (c.getId() <= 0) return cinemaDAO.insert(c);
        cinemaDAO.update(c);
        return c.getId();
    }
    public void setCinemaActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        cinemaDAO.setActive(id, active);
    }

    // --- Theaters & Seats ---
    public List<Theater> listTheaters(Integer cinemaId, boolean includeInactive) {
        return (cinemaId != null && cinemaId > 0)
                ? theaterDAO.findByCinemaId(cinemaId, includeInactive)
                : theaterDAO.findAll(includeInactive);
    }
    public int saveTheater(User actor, Theater t) {
        AuthorizationService.requireAdmin(actor);
        if (t.getName() == null || t.getName().isBlank()) throw new ValidationException("Tên phòng chiếu không được để trống.");
        if (t.getCinemaId() == null || t.getCinemaId() <= 0) throw new ValidationException("Vui lòng chọn rạp.");
        if (t.getId() <= 0) return theaterDAO.insert(t);
        theaterDAO.update(t);
        return t.getId();
    }
    public void setTheaterActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        theaterDAO.setActive(id, active);
    }
    public List<Seat> getSeatsByTheater(int theaterId) { return seatDAO.findByTheaterId(theaterId); }
    public void saveSeatLayout(User actor, int theaterId, int rows, int cols, Set<String> vipRows, Set<String> brokenLabels) {
        saveSeatLayout(actor, theaterId, rows, cols, vipRows, brokenLabels, Set.of());
    }
    public void saveSeatLayout(User actor, int theaterId, int rows, int cols, Set<String> vipRows,
                               Set<String> brokenLabels, Set<String> extraVipSeatLabels) {
        AuthorizationService.requireAdmin(actor);
        if (rows < 1 || rows > 20) throw new ValidationException("Số hàng phải từ 1 đến 20.");
        if (cols < 1 || cols > 20) throw new ValidationException("Số ghế mỗi hàng phải từ 1 đến 20.");
        seatDAO.saveLayout(theaterId, rows, cols, vipRows, brokenLabels, extraVipSeatLabels);
    }
    public void toggleSeatBroken(User actor, int seatId, boolean broken) {
        AuthorizationService.requireAdmin(actor);
        seatDAO.toggleBroken(seatId, broken);
    }
    public void updateSeatType(User actor, int seatId, SeatType type) {
        AuthorizationService.requireAdmin(actor);
        seatDAO.updateSeatType(seatId, type);
    }

    // --- Genres ---
    public List<Genre> listGenres(boolean includeInactive) { return genreDAO.findAll(includeInactive); }
    public List<Genre> searchGenres(String keyword) { return genreDAO.search(keyword); }
    public int saveGenre(User actor, Genre g) {
        AuthorizationService.requireAdmin(actor);
        if (g.getName() == null || g.getName().isBlank()) throw new ValidationException("Tên thể loại không được để trống.");
        if (g.getId() <= 0) return genreDAO.insert(g);
        genreDAO.update(g);
        return g.getId();
    }
    public void setGenreActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        genreDAO.setActive(id, active);
    }

    // --- Food & Drinks ---
    public List<Food> listFoods(boolean includeUnavailable) { return foodDAO.findAllFoods(includeUnavailable); }
    public List<FoodItem> listFoodItems(boolean onlySellable) { return foodDAO.findAllItems(onlySellable); }
    public int saveFood(User actor, Food f) {
        AuthorizationService.requireAdmin(actor);
        if (f.getName() == null || f.getName().isBlank()) throw new ValidationException("Tên món không được để trống.");
        if (f.getId() <= 0) return foodDAO.insertFood(f);
        foodDAO.updateFood(f);
        return f.getId();
    }
    public int saveFoodItem(User actor, FoodItem fi) {
        AuthorizationService.requireAdmin(actor);
        if (fi.getFoodId() <= 0) throw new ValidationException("Vui lòng chọn món.");
        if (fi.getPrice() == null || fi.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Giá không được âm.");
        }
        if (fi.getStockQuantity() < 0) throw new ValidationException("Tồn kho không được âm.");
        if (fi.getId() <= 0) return foodDAO.insertFoodItem(fi);
        foodDAO.updateFoodItem(fi);
        return fi.getId();
    }

    /**
     * Atomically saves a FoodItem and applies an optional stock delta (for edits) in a single transaction.
     */
    public int saveFoodItemWithStockDelta(User actor, FoodItem fi, int stockDelta) {
        AuthorizationService.requireAdmin(actor);
        if (fi.getFoodId() <= 0) throw new ValidationException("Vui lòng chọn món.");
        if (fi.getPrice() == null || fi.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ValidationException("Giá không được âm.");
        }
        if (fi.getId() <= 0 && fi.getStockQuantity() < 0) {
            throw new ValidationException("Tồn kho không được âm.");
        }
        try (java.sql.Connection conn = com.cinema.util.DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int id;
                if (fi.getId() <= 0) {
                    id = foodDAO.insertFoodItem(conn, fi);
                } else {
                    foodDAO.updateFoodItem(conn, fi);
                    id = fi.getId();
                    if (stockDelta != 0 && !foodDAO.adjustStock(conn, id, stockDelta)) {
                        throw new ValidationException("Không thể điều chỉnh tồn kho (số lượng sau điều chỉnh không được âm).");
                    }
                }
                conn.commit();
                return id;
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (java.sql.SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (java.sql.SQLException e) {
            throw new com.cinema.util.DataAccessException("Không thể lưu món bắp nước: " + e.getMessage(), e);
        }
    }
    public void setFoodItemActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        foodDAO.setFoodItemActive(id, active);
    }
    public void adjustFoodStock(User actor, int foodItemId, int delta) {
        AuthorizationService.requireAdmin(actor);
        if (delta == 0) return;
        if (!foodDAO.adjustStock(foodItemId, delta)) {
            throw new ValidationException("Không thể điều chỉnh tồn kho (số lượng sau điều chỉnh không được âm).");
        }
    }

    // --- Promotions ---
    public List<Promotion> listPromotions(User actor, String keyword) {
        AuthorizationService.requireAdmin(actor);
        return (keyword == null || keyword.isBlank()) ? promotionDAO.findAll() : promotionDAO.search(keyword);
    }
    public int savePromotion(User actor, Promotion p) {
        AuthorizationService.requireAdmin(actor);
        if (p.getCode() == null || p.getCode().isBlank()) throw new ValidationException("Mã khuyến mãi không được để trống.");
        if (p.getDiscountPercentage() == null
                || p.getDiscountPercentage().compareTo(BigDecimal.ONE) < 0
                || p.getDiscountPercentage().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new ValidationException("Phần trăm giảm giá phải từ 1 đến 100.");
        }
        if (p.getExpiryDate() == null) throw new ValidationException("Vui lòng chọn ngày hết hạn.");
        if (p.getId() <= 0) return promotionDAO.insert(p);
        promotionDAO.update(p);
        return p.getId();
    }
    public void setPromotionActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        promotionDAO.setActive(id, active);
    }

    // --- Staff ---
    public List<Staff> listStaff(User actor, String keyword) {
        AuthorizationService.requireAdmin(actor);
        return (keyword == null || keyword.isBlank()) ? staffDAO.findAll(true) : staffDAO.search(keyword);
    }
    public int saveStaff(User actor, Staff s, String newUsername, String newPassword) {
        AuthorizationService.requireAdmin(actor);
        if (s.getFullName() == null || s.getFullName().isBlank()) throw new ValidationException("Họ tên nhân viên không được để trống.");

        boolean createAccount = s.getId() <= 0 && newUsername != null && !newUsername.isBlank();
        String validatedUsername = null;
        String validatedEmail = null;
        String validatedPassword = null;

        if (createAccount) {
            validatedUsername = AuthService.validateUsername(newUsername);
            validatedPassword = AuthService.validatePassword(newPassword);
            String rawMail = (s.getEmail() != null && !s.getEmail().isBlank())
                    ? s.getEmail()
                    : validatedUsername.toLowerCase() + "@cinema.local";
            validatedEmail = AuthService.validateEmail(rawMail);
            s.setEmail(validatedEmail);
        } else if (s.getEmail() != null && !s.getEmail().isBlank()) {
            s.setEmail(AuthService.validateEmail(s.getEmail()));
        }

        if (!createAccount) {
            if (s.getId() <= 0) return staffDAO.insert(s);
            try (java.sql.Connection conn = com.cinema.util.DatabaseManager.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    staffDAO.update(conn, s);
                    if (s.getUserId() != null) {
                        userDAO.updateActive(conn, s.getUserId(), s.isActive());
                    }
                    conn.commit();
                    return s.getId();
                } catch (RuntimeException | java.sql.SQLException e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            } catch (java.sql.SQLException e) {
                throw new com.cinema.util.DataAccessException("Không thể cập nhật nhân viên: " + e.getMessage(), e);
            }
        }

        try (java.sql.Connection conn = com.cinema.util.DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (userDAO.findByUsername(conn, validatedUsername) != null) {
                    throw new ValidationException("Tên đăng nhập đã tồn tại.");
                }
                if (userDAO.findByEmail(conn, validatedEmail) != null) {
                    throw new ValidationException("Email '" + validatedEmail + "' đã được sử dụng.");
                }
                User u = new User();
                u.setUsername(validatedUsername);
                u.setEmail(validatedEmail);
                u.setPasswordHash(PasswordUtil.hash(validatedPassword));
                u.setFullName(s.getFullName().trim());
                u.setPhone(s.getPhone());
                u.setRole(UserRole.STAFF);
                u.setActive(s.isActive());
                int uid = userDAO.insert(conn, u);
                s.setUserId(uid);
                int staffId = staffDAO.insert(conn, s);
                conn.commit();
                return staffId;
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (java.sql.SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (java.sql.SQLException e) {
            throw new com.cinema.util.DataAccessException("Không thể lưu hồ sơ nhân viên: " + e.getMessage(), e);
        }
    }
    public void setStaffActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        staffDAO.setActiveWithUser(id, active);
    }

    // --- Users ---
    public List<User> listUsers(User actor, String keyword) {
        AuthorizationService.requireAdmin(actor);
        return (keyword == null || keyword.isBlank()) ? userDAO.findAll() : userDAO.search(keyword);
    }
    public void updateUserRole(User actor, int userId, UserRole role) {
        AuthorizationService.requireAdmin(actor);
        if (actor.getId() == userId && role != UserRole.ADMIN) {
            throw new ValidationException("Bạn không thể tự hạ quyền ADMIN của chính mình.");
        }
        userDAO.updateRole(userId, role);
    }
    public void setUserActive(User actor, int userId, boolean active) {
        AuthorizationService.requireAdmin(actor);
        if (actor.getId() == userId && !active) {
            throw new ValidationException("Bạn không thể tự khóa tài khoản của chính mình.");
        }
        userDAO.updateActive(userId, active);
    }
    public void resetUserPassword(User actor, int userId, String newPassword) {
        AuthorizationService.requireAdmin(actor);
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 100) {
            throw new ValidationException("Mật khẩu mới phải từ 8 đến 100 ký tự.");
        }
        userDAO.updatePassword(userId, PasswordUtil.hash(newPassword));
    }
}
