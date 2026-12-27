package com.cinema.service;

import com.cinema.model.MovieRating;
import com.cinema.model.ScreenType;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;
import com.cinema.security.PasswordUtil;
import com.cinema.util.DataAccessException;
import com.cinema.util.DatabaseManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Seeds exact, date-relative demo data matching Section 8 requirements.
 * Works on both MySQL 8.0 and MariaDB 10.4.
 */
public class DatabaseSeedService {
    private static final Logger log = LoggerFactory.getLogger(DatabaseSeedService.class);

    public void resetDemoData(User actor) {
        resetDemoData(actor, null);
    }

    void resetDemoData(User actor, Runnable failHookForTest) {
        AuthorizationService.requireAdmin(actor);
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("SET FOREIGN_KEY_CHECKS = 0");
                String[] tables = {
                    "food_orders", "payments", "tickets", "bookings", "reviews",
                    "showtime_seats", "showtimes", "movie_genres", "movies", "genres",
                    "seats", "theaters", "staff", "cinemas", "cities",
                    "food_items", "food", "promotions", "users"
                };
                for (String t : tables) {
                    st.executeUpdate("DELETE FROM " + t);
                }
                seedDemoData(conn);
                if (failHookForTest != null) {
                    failHookForTest.run();
                }
                conn.commit();
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                try (Statement st = conn.createStatement()) {
                    st.execute("SET FOREIGN_KEY_CHECKS = 1");
                } catch (SQLException fkEx) {
                    log.error("Không thể bật lại FOREIGN_KEY_CHECKS", fkEx);
                }
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            log.error("Lỗi xóa dữ liệu để nạp lại demo", e);
            throw new DataAccessException("Không thể nạp lại dữ liệu demo: " + e.getMessage(), e);
        }
    }

    public void seedDemoData() {
        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                seedDemoData(conn);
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
            log.error("Lỗi khi nạp dữ liệu demo", e);
            throw new DataAccessException("Không thể nạp dữ liệu demo: " + e.getMessage(), e);
        }
    }

    private void seedDemoData(Connection conn) throws SQLException {
        log.info("Bắt đầu nạp dữ liệu demo (tính theo ngày hiện tại: {})...", LocalDate.now());
        // 1. Cities
                int hcmId = insertCity(conn, "TP. Hồ Chí Minh");
                int hnId = insertCity(conn, "Hà Nội");

                // 2. Cinemas
                int centralId = insertCinema(conn, "Cinema Central", "1 Nguyễn Huệ, Quận 1, TP. HCM", hcmId);
                int westlakeId = insertCinema(conn, "Cinema Westlake", "45 Xuân Diệu, Tây Hồ, Hà Nội", hnId);

                // 3. Theaters (4 rooms)
                int screen1 = insertTheater(conn, "Screen 01", 80, ScreenType.STANDARD, centralId);
                int screen2 = insertTheater(conn, "Screen 02 (IMAX)", 80, ScreenType.IMAX, centralId);
                int screen3 = insertTheater(conn, "Screen 03 (3D)", 80, ScreenType.THREE_D, westlakeId);
                int screen4 = insertTheater(conn, "Screen 04 (Dolby)", 80, ScreenType.DOLBY, westlakeId);

                // 4. Seats: A-H x 10 = 80 seats per room, rows D-F VIP
                int[] theaters = {screen1, screen2, screen3, screen4};
                for (int thId : theaters) {
                    insertSeatsForTheater(conn, thId);
                }

                // 5. Users (PBKDF2 hashed)
                int adminId = insertUser(conn, "admin", "admin@cinema.local", "admin1234", "Quản Trị Viên", "0900000001", "ADMIN");
                int staff1UserId = insertUser(conn, "staff1", "staff1@cinema.local", "staff1234", "Nguyễn Minh Quân", "0900000002", "STAFF");
                int cust1Id = insertUser(conn, "customer1", "customer1@cinema.local", "user1234", "Trần Thu Hà", "0901234567", "CUSTOMER");
                int cust2Id = insertUser(conn, "customer2", "customer2@cinema.local", "user1234", "Lê Hoàng Nam", "0909876543", "VIP_CUSTOMER");

                // 6. Staff profile linked to staff1
                int staff1Id = insertStaff(conn, staff1UserId, centralId, "Nguyễn Minh Quân", "staff1@cinema.local", "0900000002", "Thu ngân");

                // 7. Genres
                Map<String, Integer> genres = new HashMap<>();
                genres.put("Phiêu lưu", insertGenre(conn, "Phiêu lưu", "Hành trình khám phá kỳ thú"));
                genres.put("Hành động", insertGenre(conn, "Hành động", "Kịch tính, tốc độ cao"));
                genres.put("Tình cảm", insertGenre(conn, "Tình cảm", "Câu chuyện cảm xúc, lãng mạn"));
                genres.put("Âm nhạc", insertGenre(conn, "Âm nhạc", "Giai điệu và sân khấu"));
                genres.put("Khoa học viễn tưởng", insertGenre(conn, "Khoa học viễn tưởng", "Tương lai, công nghệ, không gian"));
                genres.put("Kinh dị", insertGenre(conn, "Kinh dị", "Tâm lý bí ẩn, hồi hộp"));
                genres.put("Hoạt hình", insertGenre(conn, "Hoạt hình", "Dành cho gia đình và trẻ em"));
                genres.put("Gia đình", insertGenre(conn, "Gia đình", "Ấm áp, nhân văn"));

                LocalDate today = LocalDate.now();

                // 8. Movies (8 movies with Vietnamese ratings P/K/T13/T16/T18 and local posters)
                int mGrand = insertMovie(conn, "The Grand Adventure", 125,
                        "Một chuyến phiêu lưu kỳ thú vượt qua đại dương và những vùng đất chưa từng được khám phá trên bản đồ.",
                        today.minusDays(25), "classpath:/images/posters/grand-adventure.png", MovieRating.T13);
                linkGenres(conn, mGrand, genres.get("Phiêu lưu"), genres.get("Hành động"));

                int mMidnight = insertMovie(conn, "Midnight in the City", 110,
                        "Câu chuyện tình cảm và âm nhạc đầy cảm xúc giữa lòng thành phố không ngủ, nơi hai tâm hồn tìm thấy nhau.",
                        today.minusDays(18), "classpath:/images/posters/midnight-city.png", MovieRating.K);
                linkGenres(conn, mMidnight, genres.get("Tình cảm"), genres.get("Âm nhạc"));

                int mCyber = insertMovie(conn, "Cyber Horizon 2099", 140,
                        "Khoa học viễn tưởng gay cấn về thế giới tương lai năm 2099, nơi con người và AI cùng đối mặt với ranh giới tồn vong.",
                        today.minusDays(10), "classpath:/images/posters/cyber-horizon.png", MovieRating.T16);
                linkGenres(conn, mCyber, genres.get("Khoa học viễn tưởng"), genres.get("Hành động"));

                int mEchoes = insertMovie(conn, "Echoes of Silence", 105,
                        "Phim kinh dị tâm lý đầy ám ảnh xoay quanh ngôi nhà cổ trên đỉnh đồi và những tiếng vọng từ quá khứ.",
                        today.minusDays(7), "classpath:/images/posters/echoes-silence.png", MovieRating.T18);
                linkGenres(conn, mEchoes, genres.get("Kinh dị"));

                int mStarlight = insertMovie(conn, "Starlight Melody", 98,
                        "Bộ phim hoạt hình âm nhạc rực rỡ kể về hành trình chinh phục sân khấu lớn của cô bé yêu ca hát.",
                        today.minusDays(14), "classpath:/images/posters/starlight-melody.png", MovieRating.P);
                linkGenres(conn, mStarlight, genres.get("Hoạt hình"), genres.get("Âm nhạc"), genres.get("Gia đình"));

                int mSaigon = insertMovie(conn, "Saigon Drift", 118,
                        "Cuộc đua nghẹt thở xuyên qua những con phố đêm Sài Gòn vì tình anh em và danh dự.",
                        today.minusDays(5), "classpath:/images/posters/saigon-drift.png", MovieRating.T16);
                linkGenres(conn, mSaigon, genres.get("Hành động"));

                int mChef = insertMovie(conn, "The Last Chef", 112,
                        "Một đầu bếp lớn tuổi trở về mở lại quán ăn xưa, truyền lửa đam mê qua từng hương vị ký ức.",
                        today.minusDays(20), "classpath:/images/posters/last-chef.png", MovieRating.P);
                linkGenres(conn, mChef, genres.get("Gia đình"), genres.get("Tình cảm"));

                int mShadow = insertMovie(conn, "Shadow Protocol", 132,
                        "Điệp viên kỳ cựu bị gài bẫy trong nhiệm vụ tối mật và phải chạy đua với thời gian để minh oan.",
                        today.minusDays(3), "classpath:/images/posters/shadow-protocol.png", MovieRating.T18);
                linkGenres(conn, mShadow, genres.get("Hành động"), genres.get("Khoa học viễn tưởng"));

                // 9. Food & items
                int fPop = insertFood(conn, "Bắp rang", "Bắp rang bơ thơm giòn nóng hổi", "Bắp rang");
                int popS = insertFoodItem(conn, fPop, "S", new BigDecimal("35000"), 120);
                int popM = insertFoodItem(conn, fPop, "M", new BigDecimal("50000"), 150);
                int popL = insertFoodItem(conn, fPop, "L", new BigDecimal("65000"), 100);

                int fDrink = insertFood(conn, "Nước ngọt", "Coca-Cola / Pepsi / Sprite mát lạnh", "Nước uống");
                int drinkM = insertFoodItem(conn, fDrink, "M", new BigDecimal("30000"), 200);
                int drinkL = insertFoodItem(conn, fDrink, "L", new BigDecimal("40000"), 160);

                int fTea = insertFood(conn, "Trà đào cam sả", "Trà trái cây tươi giải nhiệt", "Nước uống");
                int teaM = insertFoodItem(conn, fTea, "M", new BigDecimal("38000"), 90);
                insertFoodItem(conn, fTea, "L", new BigDecimal("48000"), 80);

                int fCombo = insertFood(conn, "Combo Solo", "1 Bắp rang M + 1 Nước ngọt M", "Combo");
                int comboSolo = insertFoodItem(conn, fCombo, "1 người", new BigDecimal("75000"), 80);

                int fCombo2 = insertFood(conn, "Combo Couple", "1 Bắp rang L + 2 Nước ngọt L", "Combo");
                int comboCouple = insertFoodItem(conn, fCombo2, "2 người", new BigDecimal("115000"), 70);

                // 10. Promotions
                int promoGiam10 = insertPromo(conn, "GIAM10", new BigDecimal("10"), today.plusDays(30), true);
                insertPromo(conn, "HETHAN", new BigDecimal("20"), today.minusDays(5), true);

                // 11. Showtimes (yesterday -> +7 days), strictly non-overlapping per room
                Map<Integer, Integer> movieDurations = Map.of(
                        mGrand, 125, mMidnight, 110, mCyber, 140, mEchoes, 105,
                        mStarlight, 98, mSaigon, 118, mChef, 112, mShadow, 132
                );

                // Required DEMO showtime: Cyber Horizon 2099 tomorrow 19:00, Cinema Central, Screen 01, base_price 100,000, NO seats sold
                // NO other showtime in Screen 01 tomorrow between 19:00 and 22:00
                LocalDate tomorrow = today.plusDays(1);
                insertShowtimeWithSeats(conn, mCyber, screen1, tomorrow.atTime(19, 0), 140, new BigDecimal("100000"));
                // Other non-overlapping Screen 01 showtimes tomorrow (morning & afternoon ending well before 19:00)
                insertShowtimeWithSeats(conn, mStarlight, screen1, tomorrow.atTime(10, 0), 98, new BigDecimal("80000"));
                insertShowtimeWithSeats(conn, mChef, screen1, tomorrow.atTime(13, 0), 112, new BigDecimal("85000"));
                insertShowtimeWithSeats(conn, mGrand, screen1, tomorrow.atTime(15, 30), 125, new BigDecimal("90000"));

                // Yesterday showtime for The Grand Adventure (customer1 watched -> can review!)
                LocalDate yesterday = today.minusDays(1);
                int stYesterdayGrand = insertShowtimeWithSeats(conn, mGrand, screen1, yesterday.atTime(18, 30), 125, new BigDecimal("90000"));
                createHistoricalBooking(conn, stYesterdayGrand, cust1Id, null,
                        List.of("B4", "B5"), TicketType.ADULT, new BigDecimal("90000"),
                        null, null, popM, 1, new BigDecimal("50000"),
                        "VNPAY", yesterday.atTime(15, 10), "BK-DEMO-REV1", null, null);

                // Today showtime with DEMO-CHECKIN unpaid/unchecked ticket ready for check-in
                int stTodayCheckin = insertShowtimeWithSeats(conn, mMidnight, screen2, today.atTime(20, 0), 110, new BigDecimal("95000"));
                createHistoricalBooking(conn, stTodayCheckin, cust1Id, staff1Id,
                        List.of("C5"), TicketType.ADULT, new BigDecimal("95000"),
                        null, null, 0, 0, BigDecimal.ZERO,
                        "CASH", today.atTime(9, 30), "BK-DEMO-CHECKIN", "DEMO-CHECKIN", null);

                // Schedule non-overlapping showtimes across remaining days (-1..+7) for all 4 rooms
                int[] movieCycle = {mGrand, mMidnight, mCyber, mEchoes, mStarlight, mSaigon, mChef, mShadow};
                LocalTime[] slots = {LocalTime.of(10, 0), LocalTime.of(13, 30), LocalTime.of(17, 0), LocalTime.of(20, 30)};

                for (int dayOffset = -1; dayOffset <= 7; dayOffset++) {
                    LocalDate d = today.plusDays(dayOffset);
                    for (int tIdx = 0; tIdx < theaters.length; tIdx++) {
                        int thId = theaters[tIdx];
                        BigDecimal base = (thId == screen2) ? new BigDecimal("110000")
                                : (thId == screen3) ? new BigDecimal("100000")
                                : (thId == screen4) ? new BigDecimal("105000")
                                : new BigDecimal("85000");

                        for (int sIdx = 0; sIdx < slots.length; sIdx++) {
                            // Keep Screen 01 tomorrow completely reserved for the curated block above
                            if (dayOffset == 1 && thId == screen1) continue;
                            // Keep Screen 01 yesterday 18:30 conflict-free
                            if (dayOffset == -1 && thId == screen1 && (sIdx == 2 || sIdx == 3)) continue;
                            // Keep Screen 02 today 20:00 conflict-free
                            if (dayOffset == 0 && thId == screen2 && (sIdx == 2 || sIdx == 3)) continue;

                            int mId = movieCycle[(dayOffset + 10 + tIdx * 2 + sIdx) % movieCycle.length];
                            int dur = movieDurations.get(mId);
                            LocalDateTime start = d.atTime(slots[sIdx]);
                            insertShowtimeWithSeats(conn, mId, thId, start, dur, base);
                        }
                    }
                }

                // 12. Historical PAID bookings across past 30 days for rich dashboard & report charts
                Random rnd = new Random(42);
                int[] foodPool = {popS, popM, popL, drinkM, drinkL, teaM, comboSolo, comboCouple};
                BigDecimal[] foodPrices = {
                        new BigDecimal("35000"), new BigDecimal("50000"), new BigDecimal("65000"),
                        new BigDecimal("30000"), new BigDecimal("40000"), new BigDecimal("38000"),
                        new BigDecimal("75000"), new BigDecimal("115000")
                };
                String[] methods = {"VNPAY", "MOMO", "BANKING", "CASH"};

                for (int daysAgo = 2; daysAgo <= 29; daysAgo++) {
                    LocalDate hd = today.minusDays(daysAgo);
                    int mId = movieCycle[daysAgo % movieCycle.length];
                    int thId = theaters[daysAgo % theaters.length];
                    int dur = movieDurations.get(mId);
                    BigDecimal base = (thId == screen2) ? new BigDecimal("110000") : new BigDecimal("85000");

                    int stId = insertShowtimeWithSeats(conn, mId, thId, hd.atTime(18, 0), dur, base);
                    int orders = 1 + (daysAgo % 2);
                    for (int o = 0; o < orders; o++) {
                        int userId = (o % 2 == 0) ? cust1Id : cust2Id;
                        int seatStart = 1 + (o * 2);
                        String row = (o % 2 == 0) ? "D" : "B"; // D is VIP
                        BigDecimal surcharge = row.equals("D") ? PricingService.VIP_SURCHARGE : BigDecimal.ZERO;
                        BigDecimal unitPrice = base.add(surcharge);

                        int fiIdx = rnd.nextInt(foodPool.length);
                        String method = methods[(daysAgo + o) % methods.length];
                        Integer promoId = (daysAgo % 5 == 0) ? promoGiam10 : null;
                        BigDecimal promoPct = (promoId != null) ? new BigDecimal("10") : null;

                        String bCode = String.format("BK-H%02d-%d", daysAgo, o + 1);
                        createHistoricalBooking(conn, stId, userId, method.equals("CASH") ? staff1Id : null,
                                List.of(row + seatStart, row + (seatStart + 1)),
                                TicketType.ADULT, unitPrice,
                                promoId, promoPct,
                                foodPool[fiIdx], 1 + (o % 2), foodPrices[fiIdx],
                                method, hd.atTime(14 + o, 15 + rnd.nextInt(30)),
                                bCode, null, hd.atTime(17, 50));
                    }
                }

                // Sample reviews from customer2 so movie details already look alive
                insertReview(conn, cust2Id, mCyber, 5, "Kỹ xảo mãn nhãn, âm thanh quá đỉnh trên màn hình lớn!");
                insertReview(conn, cust2Id, mMidnight, 4, "Nhạc phim hay, câu chuyện nhẹ nhàng và rất cảm xúc.");
                insertReview(conn, cust1Id, mChef, 5, "Một bộ phim ấm áp, rất thích hợp xem cùng gia đình.");

                log.info("Đã nạp xong toàn bộ dữ liệu demo!");
    }

    private int insertCity(Connection conn, String name) throws SQLException {
        return insertId(conn, "INSERT INTO cities (name, is_active) VALUES (?, TRUE)", name);
    }

    private int insertCinema(Connection conn, String name, String address, int cityId) throws SQLException {
        return insertId(conn, "INSERT INTO cinemas (name, address, city_id, is_active) VALUES (?, ?, ?, TRUE)",
                name, address, cityId);
    }

    private int insertTheater(Connection conn, String name, int totalSeats, ScreenType type, int cinemaId) throws SQLException {
        return insertId(conn, "INSERT INTO theaters (name, total_seats, screen_type, cinema_id, is_active) VALUES (?, ?, ?, ?, TRUE)",
                name, totalSeats, type.name(), cinemaId);
    }

    private void insertSeatsForTheater(Connection conn, int theaterId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO seats (row_label, seat_number, seat_type, is_broken, is_active, theater_id) VALUES (?, ?, ?, FALSE, TRUE, ?)")) {
            for (char row = 'A'; row <= 'H'; row++) {
                String type = (row >= 'D' && row <= 'F') ? "VIP" : "REGULAR";
                for (int num = 1; num <= 10; num++) {
                    ps.setString(1, String.valueOf(row));
                    ps.setInt(2, num);
                    ps.setString(3, type);
                    ps.setInt(4, theaterId);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private int insertUser(Connection conn, String username, String email, String plainPw,
                           String fullName, String phone, String role) throws SQLException {
        String hash = PasswordUtil.hash(plainPw);
        return insertId(conn,
                "INSERT INTO users (username, email, password_hash, full_name, phone, role, is_active) VALUES (?, ?, ?, ?, ?, ?, TRUE)",
                username, email, hash, fullName, phone, role);
    }

    private int insertStaff(Connection conn, int userId, int cinemaId, String fullName, String email, String phone, String role) throws SQLException {
        return insertId(conn,
                "INSERT INTO staff (user_id, cinema_id, full_name, email, phone, role, is_active) VALUES (?, ?, ?, ?, ?, ?, TRUE)",
                userId, cinemaId, fullName, email, phone, role);
    }

    private int insertGenre(Connection conn, String name, String desc) throws SQLException {
        return insertId(conn, "INSERT INTO genres (name, description, is_active) VALUES (?, ?, TRUE)", name, desc);
    }

    private int insertMovie(Connection conn, String title, int duration, String desc, LocalDate releaseDate,
                            String posterUrl, MovieRating rating) throws SQLException {
        return insertId(conn,
                "INSERT INTO movies (title, duration_minutes, description, release_date, poster_url, rating, is_active) VALUES (?, ?, ?, ?, ?, ?, TRUE)",
                title, duration, desc, Date.valueOf(releaseDate), posterUrl, rating.getCode());
    }

    private void linkGenres(Connection conn, int movieId, Integer... genreIds) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("INSERT INTO movie_genres (movie_id, genre_id) VALUES (?, ?)")) {
            for (Integer gid : genreIds) {
                if (gid != null) {
                    ps.setInt(1, movieId);
                    ps.setInt(2, gid);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private int insertFood(Connection conn, String name, String desc, String category) throws SQLException {
        return insertId(conn, "INSERT INTO food (name, description, category, is_available) VALUES (?, ?, ?, TRUE)",
                name, desc, category);
    }

    private int insertFoodItem(Connection conn, int foodId, String size, BigDecimal price, int stock) throws SQLException {
        return insertId(conn, "INSERT INTO food_items (food_id, size, price, stock_quantity, is_active) VALUES (?, ?, ?, ?, TRUE)",
                foodId, size, price, stock);
    }

    private int insertPromo(Connection conn, String code, BigDecimal pct, LocalDate expiry, boolean active) throws SQLException {
        return insertId(conn, "INSERT INTO promotions (code, discount_percentage, expiry_date, is_active) VALUES (?, ?, ?, ?)",
                code, pct, Date.valueOf(expiry), active);
    }

    private int insertShowtimeWithSeats(Connection conn, int movieId, int theaterId, LocalDateTime start,
                                        int durationMinutes, BigDecimal basePrice) throws SQLException {
        LocalDateTime end = start.plusMinutes(durationMinutes);
        int stId = insertId(conn,
                "INSERT INTO showtimes (start_time, end_time, base_price, theater_id, movie_id, is_active) VALUES (?, ?, ?, ?, ?, TRUE)",
                Timestamp.valueOf(start), Timestamp.valueOf(end), basePrice, theaterId, movieId);
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO showtime_seats (price_modifier, status, seat_id, showtime_id)
                SELECT CASE WHEN seat_type = 'VIP' THEN ? ELSE 0 END,
                       CASE WHEN is_broken = TRUE THEN 'UNDER_REPAIR' ELSE 'AVAILABLE' END,
                       id, ?
                FROM seats WHERE theater_id = ? AND is_active = TRUE
                """)) {
            ps.setBigDecimal(1, PricingService.VIP_SURCHARGE);
            ps.setInt(2, stId);
            ps.setInt(3, theaterId);
            ps.executeUpdate();
        }
        return stId;
    }

    private void createHistoricalBooking(Connection conn, int showtimeId, int userId, Integer staffId,
                                         List<String> seatLabels, TicketType ticketType, BigDecimal unitPrice,
                                         Integer promoId, BigDecimal promoPct,
                                         int foodItemId, int foodQty, BigDecimal foodUnitPrice,
                                         String method, LocalDateTime bookedAt, String bookingCode,
                                         String fixedTicketCode, LocalDateTime checkedInAt) throws SQLException {
        BigDecimal ticketSubtotal = unitPrice.multiply(BigDecimal.valueOf(seatLabels.size()));
        BigDecimal discount = BigDecimal.ZERO;
        if (promoPct != null) {
            discount = ticketSubtotal.multiply(promoPct).divide(BigDecimal.valueOf(100), 0, java.math.RoundingMode.HALF_UP);
        }
        BigDecimal foodSubtotal = (foodItemId > 0 && foodQty > 0)
                ? foodUnitPrice.multiply(BigDecimal.valueOf(foodQty))
                : BigDecimal.ZERO;
        BigDecimal total = ticketSubtotal.subtract(discount).add(foodSubtotal);

        int bookingId = insertId(conn, """
                INSERT INTO bookings (booking_code, ticket_subtotal, discount_amount, food_subtotal, total_amount,
                  payment_status, booked_at, expires_at, staff_id, promotion_id, user_id)
                VALUES (?, ?, ?, ?, ?, 'PAID', ?, NULL, ?, ?, ?)
                """, bookingCode, ticketSubtotal, discount, foodSubtotal, total,
                Timestamp.valueOf(bookedAt), staffId, promoId, userId);

        int idx = 1;
        for (String label : seatLabels) {
            String row = label.substring(0, 1);
            int num = Integer.parseInt(label.substring(1));
            int ssId = findShowtimeSeatId(conn, showtimeId, row, num);
            try (PreparedStatement up = conn.prepareStatement("UPDATE showtime_seats SET status = 'BOOKED' WHERE id = ?")) {
                up.setInt(1, ssId);
                up.executeUpdate();
            }
            String tCode = (fixedTicketCode != null && idx == 1)
                    ? fixedTicketCode
                    : bookingCode + "-T" + idx;
            insertId(conn, """
                    INSERT INTO tickets (ticket_code, booking_id, showtime_seat_id, ticket_type, price, checked_in_at, active_seat_flag)
                    VALUES (?, ?, ?, ?, ?, ?, 1)
                    """, tCode, bookingId, ssId, ticketType.name(), unitPrice,
                    checkedInAt != null ? Timestamp.valueOf(checkedInAt) : null);
            idx++;
        }

        if (foodItemId > 0 && foodQty > 0) {
            insertId(conn, "INSERT INTO food_orders (booking_id, food_item_id, quantity, price_at_booking) VALUES (?, ?, ?, ?)",
                    bookingId, foodItemId, foodQty, foodUnitPrice);
        }

        insertId(conn, """
                INSERT INTO payments (booking_id, amount, method, transaction_id, cash_received, change_amount, payment_date)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, bookingId, total, method, "TXN-" + bookingCode,
                method.equals("CASH") ? total : null,
                method.equals("CASH") ? BigDecimal.ZERO : null,
                Timestamp.valueOf(bookedAt));
    }

    private void insertReview(Connection conn, int userId, int movieId, int rating, String comment) throws SQLException {
        insertId(conn, "INSERT INTO reviews (user_id, movie_id, rating, comment, is_visible) VALUES (?, ?, ?, ?, TRUE)",
                userId, movieId, rating, comment);
    }

    private int findShowtimeSeatId(Connection conn, int showtimeId, String row, int num) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT ss.id FROM showtime_seats ss
                JOIN seats s ON s.id = ss.seat_id
                WHERE ss.showtime_id = ? AND s.row_label = ? AND s.seat_number = ?
                """)) {
            ps.setInt(1, showtimeId);
            ps.setString(2, row);
            ps.setInt(3, num);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                throw new SQLException("Không tìm thấy ghế " + row + num + " cho suất chiếu " + showtimeId);
            }
        }
    }

    private int insertId(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) return rs.getInt(1);
                throw new SQLException("Không lấy được ID vừa thêm cho: " + sql);
            }
        }
    }
}
