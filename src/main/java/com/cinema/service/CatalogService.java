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
        AuthorizationService.requireAdmin(actor);
        if (rows < 1 || rows > 20) throw new ValidationException("Số hàng phải từ 1 đến 20.");
        if (cols < 1 || cols > 20) throw new ValidationException("Số ghế mỗi hàng phải từ 1 đến 20.");
        seatDAO.saveLayout(theaterId, rows, cols, vipRows, brokenLabels);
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
    public void setFoodItemActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        foodDAO.setFoodItemActive(id, active);
    }

    // --- Promotions ---
    public List<Promotion> listPromotions(String keyword) {
        return (keyword == null || keyword.isBlank()) ? promotionDAO.findAll() : promotionDAO.search(keyword);
    }
    public int savePromotion(User actor, Promotion p) {
        AuthorizationService.requireAdmin(actor);
        if (p.getCode() == null || p.getCode().isBlank()) throw new ValidationException("Mã khuyến mãi không được để trống.");
        if (p.getDiscountPercentage() == null
                || p.getDiscountPercentage().compareTo(BigDecimal.ZERO) <= 0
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
    public List<Staff> listStaff(String keyword) {
        return (keyword == null || keyword.isBlank()) ? staffDAO.findAll(true) : staffDAO.search(keyword);
    }
    public int saveStaff(User actor, Staff s, String newUsername, String newPassword) {
        AuthorizationService.requireAdmin(actor);
        if (s.getFullName() == null || s.getFullName().isBlank()) throw new ValidationException("Họ tên nhân viên không được để trống.");

        if (s.getId() <= 0 && newUsername != null && !newUsername.isBlank()) {
            if (newPassword == null || newPassword.length() < 8) {
                throw new ValidationException("Mật khẩu tài khoản nhân viên phải từ 8 ký tự.");
            }
            if (userDAO.findByUsername(newUsername.trim()) != null) {
                throw new ValidationException("Tên đăng nhập đã tồn tại.");
            }
            String mail = (s.getEmail() != null && AuthService.isValidEmail(s.getEmail()))
                    ? s.getEmail().trim().toLowerCase()
                    : newUsername.trim().toLowerCase() + "@cinema.local";
            if (userDAO.findByEmail(mail) != null) {
                throw new ValidationException("Email '" + mail + "' đã được sử dụng.");
            }
            User u = new User();
            u.setUsername(newUsername.trim());
            u.setEmail(mail);
            u.setPasswordHash(PasswordUtil.hash(newPassword));
            u.setFullName(s.getFullName().trim());
            u.setPhone(s.getPhone());
            u.setRole(UserRole.STAFF);
            u.setActive(true);
            int uid = userDAO.insert(u);
            s.setUserId(uid);
        }
        if (s.getId() <= 0) return staffDAO.insert(s);
        staffDAO.update(s);
        return s.getId();
    }
    public void setStaffActive(User actor, int id, boolean active) {
        AuthorizationService.requireAdmin(actor);
        staffDAO.setActive(id, active);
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
