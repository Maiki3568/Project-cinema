package com.cinema.ui;

import atlantafx.base.theme.PrimerDark;
import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.FoodItem;
import com.cinema.model.Movie;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.Theater;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.security.SessionContext;
import com.cinema.service.BookingService;
import com.cinema.util.AppConfig;
import com.cinema.util.DatabaseManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Full end-to-end TestFX GUI coverage for Phase 5 Step 5:
 * - Auth (wrong login, register) & Account (edit profile, change password)
 * - Customer (search movie, detail, demo sample 225.500đ, pay, refund, review)
 * - Staff (check-in DEMO-CHECKIN valid + already-used, order lookup + Q01 isolation)
 * - Admin CRUD (movies, showtimes, cities, food, promotions, staff + account, lock/unlock user)
 * - Admin Dashboard, Reports (Q02 headings), and Reset Demo Data (on cinema_desktop_test ONLY)
 */
@ExtendWith(ApplicationExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CinemaFullGuiUiTest {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    private static final Path REPORT_ROOT = Path.of("ui-reports");

    private Stage primaryStage;
    private StackPane rootContainer;

    private User admin;
    private User staff1;
    private User customer1;
    private Movie cyberMovie;
    private Showtime demoShowtime;
    private FoodItem popcornM;
    private Theater screen3;

    @BeforeAll
    static void initTestDatabase() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(TEST_DB_URL, user, password);
        String url = cfg.getDbUrl();
        System.out.println("UI-TEST JDBC URL: " + url);
        if (url == null || !url.contains("/cinema_desktop_test")) {
            throw new IllegalStateException("SAFETY ABORT: JDBC URL does not target cinema_desktop_test: " + url);
        }
        DatabaseManager.initialize(cfg);
        String activeUrl = DatabaseManager.getActiveConfig() != null
                ? DatabaseManager.getActiveConfig().getDbUrl() : "";
        if (!activeUrl.contains("/cinema_desktop_test")) {
            throw new IllegalStateException("SAFETY ABORT: active config does not target cinema_desktop_test: " + activeUrl);
        }
    }

    @AfterAll
    static void tearDownDatabase() {
        SessionContext.clear();
        DatabaseManager.shutdown();
    }

    @Start
    public void start(Stage stage) {
        String activeUrl = DatabaseManager.getActiveConfig() != null
                ? DatabaseManager.getActiveConfig().getDbUrl() : "";
        if (!activeUrl.contains("/cinema_desktop_test")) {
            throw new IllegalStateException("SAFETY ABORT before opening window: " + activeUrl);
        }
        this.primaryStage = stage;
        this.rootContainer = new StackPane();
        Scene scene = new Scene(rootContainer, 1340, 820);
        String css = Objects.requireNonNull(getClass().getResource("/css/cinema.css")).toExternalForm();
        scene.getStylesheets().add(css);
        Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());
        rootContainer.getStyleClass().add("cinema-dark");
        UiHelper.setToastSink(msg -> Platform.runLater(() -> UiHelper.attachToast(rootContainer, msg)));
        stage.setTitle("CINEMA FULL UI-TEST (cinema_desktop_test)");
        stage.setScene(scene);
        stage.show();
        stage.toFront();
    }

    @BeforeEach
    void resetDemoData() throws Exception {
        String activeUrl = DatabaseManager.getActiveConfig() != null
                ? DatabaseManager.getActiveConfig().getDbUrl() : "";
        assertTrue(activeUrl.contains("/cinema_desktop_test"), "Refusing to reset non-test DB: " + activeUrl);
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement()) {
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
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        AppServices.SEED.seedDemoData();

        admin = AppServices.AUTH.login("admin", "admin1234");
        staff1 = AppServices.AUTH.login("staff1", "staff1234");
        customer1 = AppServices.AUTH.login("customer1", "user1234");
        cyberMovie = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false).get(0);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        demoShowtime = AppServices.SHOWTIME.findShowtimes(cyberMovie.getId(), null, null, tomorrow, true, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19 && "Cinema Central".equals(s.getCinemaName()))
                .findFirst().orElseThrow();
        popcornM = AppServices.CATALOG.listFoodItems(true).stream()
                .filter(fi -> fi.getFoodName() != null && fi.getFoodName().contains("Bắp rang") && "M".equalsIgnoreCase(fi.getSize()))
                .findFirst().orElseThrow();
        screen3 = AppServices.CATALOG.listTheaters(null, false).stream()
                .filter(t -> "Screen 03 (3D)".equals(t.getName()) && "Cinema Westlake".equals(t.getCinemaName()))
                .findFirst().orElseThrow();
    }

    @Test
    @Order(1)
    void testAuthAndAccountFlow() throws Exception {
        AtomicReference<User> loggedIn = new AtomicReference<>();
        Platform.runLater(() -> {
            AuthView av = new AuthView(u -> {
                loggedIn.set(u);
                SessionContext.setCurrentUser(u);
                MainShellView shell = new MainShellView(u, () -> {
                    SessionContext.clear();
                    rootContainer.getChildren().setAll(new Label("Logged out"));
                });
                rootContainer.getChildren().setAll(shell.getRoot());
            });
            rootContainer.getChildren().setAll(av.getRoot());
        });
        waitUntil(() -> lookup("#authLoginUser") != null, 8_000, "AuthView loaded");

        // 1. Wrong password login
        setTextOnFx(lookup("#authLoginUser"), "customer1");
        setTextOnFx(lookup("#authLoginPass"), "wrongpass");
        clickById("#authLoginBtn");
        waitUntil(() -> !labelText("#authLoginErr").isBlank(), 8_000, "Wrong password error shown");
        saveShot("AUTH_ACCOUNT", "01-wrong-login", primaryStage);

        // 2. Register new user
        selectTab("#authTabs", "Đăng ký tài khoản");
        setTextOnFx(lookup("#authRegUser"), "guiuser1");
        setTextOnFx(lookup("#authRegFullName"), "Người Dùng GUI");
        setTextOnFx(lookup("#authRegEmail"), "guiuser1@cinema.local");
        setTextOnFx(lookup("#authRegPhone"), "0912345678");
        setTextOnFx(lookup("#authRegPass"), "Pass@1234");
        setTextOnFx(lookup("#authRegConfirm"), "Pass@1234");
        saveShot("AUTH_ACCOUNT", "02-register-form", primaryStage);
        clickById("#authRegBtn");
        waitUntil(() -> loggedIn.get() != null && "guiuser1".equals(loggedIn.get().getUsername()),
                10_000, "Registered and entered shell");

        // 3. Edit profile & change password
        clickById("#nav-Tài khoản");
        waitUntil(() -> lookup("#accFullName") != null, 8_000, "AccountView loaded");
        setTextOnFx(lookup("#accFullName"), "Nguyễn GUI Mới");
        setTextOnFx(lookup("#accPhone"), "0988777666");
        clickById("#accSaveProfileBtn");
        waitUntil(() -> "Nguyễn GUI Mới".equals(queryStringSafe("SELECT full_name FROM users WHERE username = 'guiuser1'")),
                8_000, "Profile updated in DB");

        setTextOnFx(lookup("#accCurPw"), "Pass@1234");
        setTextOnFx(lookup("#accNewPw"), "NewPass@567");
        setTextOnFx(lookup("#accCfmPw"), "NewPass@567");
        clickById("#accChangePwBtn");
        waitUntil(() -> "".equals(((PasswordField) lookup("#accCurPw")).getText()),
                8_000, "Password changed and cleared");
        saveShot("AUTH_ACCOUNT", "03-account-updated", primaryStage);

        // Verify new password works at service/DB level
        assertEquals("Nguyễn GUI Mới", AppServices.AUTH.login("guiuser1", "NewPass@567").getFullName());
    }

    @Test
    @Order(2)
    void testCustomerBookPayRefundReview() throws Exception {
        openShell(customer1);
        waitUntil(() -> lookup("#moviesSearchField") != null, 8_000, "MoviesView loaded");
        setTextOnFx(lookup("#moviesSearchField"), "Cyber Horizon 2099");
        clickById("#moviesSearchBtn");
        waitUntil(() -> lookup("#movieCardBtn-" + cyberMovie.getId()) != null, 8_000, "Cyber movie card shown");
        saveShot("CUSTOMER_FLOW", "01-movies-search", primaryStage);

        clickById("#movieCardBtn-" + cyberMovie.getId());
        waitUntil(() -> lookup("#detailTomorrowBtn") != null, 8_000, "MovieDetail loaded");
        clickById("#detailTomorrowBtn");
        waitUntil(() -> lookup("#showtimeChip-" + demoShowtime.getId()) != null, 8_000, "Demo showtime chip visible");
        saveShot("CUSTOMER_FLOW", "02-movie-detail", primaryStage);

        // Open BookingFlowView via clicking showtime chip
        Platform.runLater(() -> {
            Node chip = lookup("#showtimeChip-" + demoShowtime.getId());
            if (chip != null && chip.getOnMouseClicked() != null) {
                chip.getOnMouseClicked().handle(null);
            }
        });
        waitUntil(() -> lookup("#seat-A1") != null && lookup("#seat-D1") != null
                && lookup("#bookingFoodSpinner-" + popcornM.getId()) != null, 10_000, "BookingFlow loaded");

        // Sample total verification: A1 ADULT (100k) + D1 VIP CHILD (95k) + GIAM10 + 1 Popcorn M (50k) = 225.500 ₫
        ShowtimeSeat d1 = AppServices.SHOWTIME.getShowtimeSeats(demoShowtime.getId()).stream()
                .filter(s -> "D1".equals(s.getSeatLabel())).findFirst().orElseThrow();
        clickById("#seat-A1");
        clickById("#seat-D1");
        waitUntil(() -> lookup("#bookingTicketType-" + d1.getSeatId()) != null, 5_000, "D1 ticket type box shown");
        Platform.runLater(() -> {
            ComboBox<TicketType> cb = lookup("#bookingTicketType-" + d1.getSeatId());
            cb.setValue(TicketType.CHILD);
            cb.fireEvent(new ActionEvent());
        });
        setSpinnerValue("#bookingFoodSpinner-" + popcornM.getId(), 1);
        setTextOnFx(lookup("#bookingPromoField"), "GIAM10");
        clickById("#bookingApplyPromoBtn");
        waitUntil(() -> "225.500 ₫".equals(labelText("#bookingTotalLbl")), 8_000, "Total matches 225.500 ₫");
        saveShot("CUSTOMER_FLOW", "03-sample-225500", primaryStage);

        // Hold & Pay
        clickById("#bookingHoldBtn");
        waitUntil(() -> {
            Button hb = lookup("#bookingHoldBtn");
            return hb != null && hb.getText().startsWith("Đang giữ ghế:");
        }, 10_000, "Booking held");
        clickById("#bookingPayBtn");

        // Close receipt modal opened after payment
        Stage receipt = waitForAnyModalStartingWith("Chi tiết vé — ", 10_000);
        saveShot("CUSTOMER_FLOW", "04-paid-receipt", receipt);
        clickButtonInWindow(receipt, "#ticketCloseBtn");
        waitUntil(() -> !receipt.isShowing(), 6_000, "Receipt closed");

        // Go to My Bookings -> refund new booking + review yesterday's The Grand Adventure
        int paidId = queryInt("SELECT id FROM bookings WHERE user_id = ? AND total_amount = 225500 AND payment_status = 'PAID' ORDER BY id DESC LIMIT 1",
                customer1.getId());
        int revBookingId = queryInt("SELECT id FROM bookings WHERE booking_code = 'BK-DEMO-REV1'");

        clickById("#nav-Vé của tôi");
        waitUntil(() -> lookup("#bookingRefundBtn-" + paidId) != null
                && lookup("#bookingReviewBtn-" + revBookingId) != null, 10_000, "MyBookings buttons loaded");

        clickById("#bookingRefundBtn-" + paidId);
        clickAlertButton("Đồng ý", 8_000);
        waitUntil(() -> "REFUNDED".equals(queryStringSafe("SELECT payment_status FROM bookings WHERE id = " + paidId)),
                8_000, "Booking refunded in DB");

        // Submit review for The Grand Adventure
        clickById("#bookingReviewBtn-" + revBookingId);
        Stage revDlg = waitForAnyModalStartingWith("Đánh giá phim:", 8_000);
        setTextOnFx(lookupInWindow(revDlg, "#reviewCommentArea"), "Phim rất hay, kiểm thử GUI thành công!");
        saveShot("CUSTOMER_FLOW", "05-review-dialog", revDlg);
        clickButtonInWindow(revDlg, "#reviewSubmitBtn");
        waitUntil(() -> !revDlg.isShowing(), 8_000, "Review dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM reviews WHERE user_id = ? AND comment LIKE '%kiểm thử GUI%'", customer1.getId()));
    }

    @Test
    @Order(3)
    void testStaffCheckInAndOrderLookup() throws Exception {
        // Also create a booking at Cinema Westlake (rạp B) to confirm Q01 hides it from staff1 in UI
        int stBId = AppServices.SHOWTIME.createShowtime(admin, cyberMovie.getId(), screen3.getId(),
                LocalDate.now().plusDays(11).atTime(16, 0), new BigDecimal("100000"));
        ShowtimeSeat bA1 = AppServices.SHOWTIME.getShowtimeSeats(stBId).stream()
                .filter(s -> "A1".equals(s.getSeatLabel())).findFirst().orElseThrow();
        Booking bWestlake = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, stBId,
                List.of(new BookingService.SeatSelection(bA1.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        AppServices.BOOKING.payBooking(customer1, bWestlake.getId(), PaymentMethod.VNPAY, null);

        openShell(staff1);
        // Check-in screen
        clickById("#nav-Soát vé");
        waitUntil(() -> lookup("#checkInCodeField") != null, 8_000, "CheckInView loaded");
        setTextOnFx(lookup("#checkInCodeField"), "DEMO-CHECKIN");
        clickById("#checkInSubmitBtn");
        waitUntil(() -> {
            Node banner = lookup("#checkInResultBanner");
            return banner != null && banner.getStyleClass().contains("checkin-banner-valid");
        }, 8_000, "DEMO-CHECKIN valid");
        saveShot("STAFF_FLOW", "01-checkin-valid", primaryStage);

        // Scan again -> ALREADY_USED
        setTextOnFx(lookup("#checkInCodeField"), "DEMO-CHECKIN");
        clickById("#checkInSubmitBtn");
        waitUntil(() -> {
            Node banner = lookup("#checkInResultBanner");
            return banner != null && banner.getStyleClass().contains("checkin-banner-warn");
        }, 8_000, "DEMO-CHECKIN already used");
        saveShot("STAFF_FLOW", "02-checkin-duplicate", primaryStage);

        // Order lookup: Cinema Central booking visible, Cinema Westlake booking hidden (Q01)
        clickById("#nav-Tra cứu đơn");
        waitUntil(() -> lookup("#orderLookupKeyword") != null, 8_000, "OrderLookupView loaded");
        setTextOnFx(lookup("#orderLookupKeyword"), "BK-DEMO-CHECKIN");
        clickById("#orderLookupSearchBtn");
        waitUntil(() -> {
            TableView<Booking> tv = lookup("#orderLookupTable");
            return tv != null && tv.getItems().size() == 1
                    && "BK-DEMO-CHECKIN".equals(tv.getItems().get(0).getBookingCode());
        }, 8_000, "Found BK-DEMO-CHECKIN");
        saveShot("STAFF_FLOW", "03-order-lookup-central", primaryStage);

        setTextOnFx(lookup("#orderLookupKeyword"), bWestlake.getBookingCode());
        clickById("#orderLookupSearchBtn");
        Thread.sleep(450);
        WaitForAsyncUtils.waitForFxEvents();
        TableView<Booking> westTbl = lookup("#orderLookupTable");
        assertTrue(westTbl.getItems().isEmpty(), "Q01: staff1 không được thấy đơn Cinema Westlake trên UI Tra cứu đơn");
    }

    @Test
    @Order(4)
    void testAdminCrudScreens() throws Exception {
        openShell(admin);

        // 1. Add Movie
        clickById("#nav-Phim");
        waitUntil(() -> lookup("#adminAddMovieBtn") != null, 8_000, "AdminMovies loaded");
        clickById("#adminAddMovieBtn");
        Stage mDlg = waitForModalStage("Thêm phim mới", 8_000);
        setTextOnFx(lookupInWindow(mDlg, "#movieTitleField"), "GUI Test Movie");
        setTextOnFx(lookupInWindow(mDlg, "#movieDurField"), "115");
        clickButtonInWindow(mDlg, "#movieSaveBtn");
        waitUntil(() -> !mDlg.isShowing(), 8_000, "Movie dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM movies WHERE title = 'GUI Test Movie'"));
        saveShot("ADMIN_CRUD", "01-movies", primaryStage);

        // 2. Add Showtime (non-conflicting slot at +12 days)
        clickById("#nav-Suất chiếu");
        waitUntil(() -> lookup("#adminAddShowtimeBtn") != null, 8_000, "AdminShowtimes loaded");
        clickById("#adminAddShowtimeBtn");
        Stage stDlg = waitForModalStage("Thêm suất chiếu mới", 8_000);
        Platform.runLater(() -> {
            DatePicker dp = lookupInWindow(stDlg, "#showtimeDatePicker");
            dp.setValue(LocalDate.now().plusDays(12));
            TextField pf = lookupInWindow(stDlg, "#showtimePriceField");
            pf.setText("88000");
        });
        WaitForAsyncUtils.waitForFxEvents();
        clickButtonInWindow(stDlg, "#showtimeSaveBtn");
        waitUntil(() -> !stDlg.isShowing(), 8_000, "Showtime dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM showtimes WHERE base_price = 88000 AND DATE(start_time) = ?", LocalDate.now().plusDays(12)));

        // 3. Add City
        clickById("#nav-Rạp & phòng");
        waitUntil(() -> lookup("#adminAddCityBtn") != null, 8_000, "AdminCinemas loaded");
        clickById("#adminAddCityBtn");
        Stage cDlg = waitForModalStage("Thêm thành phố", 8_000);
        setTextOnFx(lookupInWindow(cDlg, "#cityNameField"), "Đà Nẵng GUI");
        clickButtonInWindow(cDlg, "#citySaveBtn");
        waitUntil(() -> !cDlg.isShowing(), 8_000, "City dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM cities WHERE name = 'Đà Nẵng GUI'"));

        // 4. Add Food
        clickById("#nav-Bắp nước");
        waitUntil(() -> lookup("#adminFoodTabs") != null, 8_000, "AdminFood loaded");
        selectTab("#adminFoodTabs", "Danh mục món");
        waitUntil(() -> lookup("#adminAddFoodBtn") != null, 8_000, "AdminFood add btn ready");
        clickById("#adminAddFoodBtn");
        Stage fDlg = waitForModalStage("Thêm món mới", 8_000);
        setTextOnFx(lookupInWindow(fDlg, "#foodNameField"), "Khoai Tây GUI");
        clickButtonInWindow(fDlg, "#foodSaveBtn");
        waitUntil(() -> !fDlg.isShowing(), 8_000, "Food dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM food WHERE name = 'Khoai Tây GUI'"));

        // 5. Add Promotion
        clickById("#nav-Khuyến mãi");
        waitUntil(() -> lookup("#adminAddPromoBtn") != null, 8_000, "AdminPromotions loaded");
        clickById("#adminAddPromoBtn");
        Stage pDlg = waitForModalStage("Thêm mã khuyến mãi", 8_000);
        setTextOnFx(lookupInWindow(pDlg, "#promoCodeField"), "GUI20");
        setTextOnFx(lookupInWindow(pDlg, "#promoPctField"), "20");
        clickButtonInWindow(pDlg, "#promoSaveBtn");
        waitUntil(() -> !pDlg.isShowing(), 8_000, "Promo dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM promotions WHERE code = 'GUI20'"));

        // 6. Add Staff + STAFF account
        clickById("#nav-Nhân viên");
        waitUntil(() -> lookup("#adminAddStaffBtn") != null, 8_000, "AdminStaff loaded");
        clickById("#adminAddStaffBtn");
        Stage sDlg = waitForModalStage("Thêm nhân viên", 8_000);
        setTextOnFx(lookupInWindow(sDlg, "#staffNameField"), "Trần Nhân Viên GUI");
        setTextOnFx(lookupInWindow(sDlg, "#staffEmailField"), "staffgui@cinema.local");
        setTextOnFx(lookupInWindow(sDlg, "#staffUserField"), "staffgui1");
        setTextOnFx(lookupInWindow(sDlg, "#staffPassField"), "StaffPass1");
        clickButtonInWindow(sDlg, "#staffSaveBtn");
        waitUntil(() -> !sDlg.isShowing(), 8_000, "Staff dialog closed");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM staff WHERE email = 'staffgui@cinema.local'"));
        assertEquals(1, queryInt("SELECT COUNT(*) FROM users WHERE username = 'staffgui1' AND role = 'STAFF'"));
        saveShot("ADMIN_CRUD", "02-staff", primaryStage);

        // 7. Lock / Unlock user customer2
        clickById("#nav-Người dùng");
        waitUntil(() -> lookup("#userLockBtn-customer2") != null, 8_000, "AdminUsers loaded");
        clickById("#userLockBtn-customer2");
        clickAlertButton("Khóa", 8_000);
        waitUntil(() -> "0".equals(queryStringSafe("SELECT is_active FROM users WHERE username = 'customer2'")),
                8_000, "customer2 locked in DB");
        clickById("#userLockBtn-customer2");
        clickAlertButton("Mở khóa", 8_000);
        waitUntil(() -> "1".equals(queryStringSafe("SELECT is_active FROM users WHERE username = 'customer2'")),
                8_000, "customer2 unlocked in DB");
        saveShot("ADMIN_CRUD", "03-users", primaryStage);
    }

    @Test
    @Order(5)
    void testAdminDashboardReportsAndResetDemo() throws Exception {
        openShell(admin);
        // 1. Dashboard
        waitUntil(() -> {
            BarChart<?, ?> chart = lookup("#dashRevenueChart");
            TableView<?> top = lookup("#dashTopTable");
            return chart != null && !chart.getData().isEmpty() && top != null && !top.getItems().isEmpty();
        }, 10_000, "Dashboard loaded with chart and top movies");
        assertNotEquals("0 ₫", labelText("#dashRevValue"));
        saveShot("ADMIN_DASH_REPORT_RESET", "01-dashboard", primaryStage);

        // 2. Reports + Q02 headings
        clickById("#nav-Báo cáo");
        waitUntil(() -> {
            TableView<?> dt = lookup("#reportsDateTable");
            return dt != null && !dt.getItems().isEmpty();
        }, 10_000, "Reports loaded");
        selectTab("#reportsTabPane", "Theo phim — Doanh thu vé");
        assertEquals("Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", labelText("#reportsMovieTitleLbl"));
        saveShot("ADMIN_DASH_REPORT_RESET", "02-reports-movie-q02", primaryStage);

        selectTab("#reportsTabPane", "Theo rạp — Doanh thu vé");
        assertEquals("Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", labelText("#reportsCinemaTitleLbl"));
        saveShot("ADMIN_DASH_REPORT_RESET", "03-reports-cinema-q02", primaryStage);

        // 3. Reset demo data (strictly on cinema_desktop_test)
        execUpdate("INSERT INTO cities (name, is_active) VALUES ('TempGarbageCity', TRUE)");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM cities WHERE name = 'TempGarbageCity'"));
        clickById("#nav-Cài đặt");
        waitUntil(() -> lookup("#resetDemoBtn") != null, 8_000, "AdminSettings loaded");
        saveShot("ADMIN_DASH_REPORT_RESET", "04-settings", primaryStage);
        clickById("#resetDemoBtn");
        clickAlertButton("Xóa & nạp lại demo", 8_000);
        waitUntil(() -> queryIntSafe("SELECT COUNT(*) FROM cities WHERE name = 'TempGarbageCity'") == 0
                && queryIntSafe("SELECT COUNT(*) FROM users WHERE username = 'admin'") == 1,
                15_000, "Demo data reset completed");
    }

    private void openShell(User user) {
        SessionContext.setCurrentUser(user);
        Platform.runLater(() -> {
            MainShellView shell = new MainShellView(user, () -> {
                SessionContext.clear();
                rootContainer.getChildren().setAll(new Label("Logged out"));
            });
            rootContainer.getChildren().setAll(shell.getRoot());
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void clickById(String selector) {
        WaitForAsyncUtils.waitForFxEvents();
        Node n = lookup(selector);
        assertNotNull(n, "Không tìm thấy control: " + selector);
        Platform.runLater(() -> {
            if (n instanceof Button b) b.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void clickButtonInWindow(Window win, String selector) {
        Platform.runLater(() -> {
            Node n = lookupInWindow(win, selector);
            if (n instanceof Button b) b.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void selectTab(String tabPaneSelector, String tabTitle) {
        Platform.runLater(() -> {
            TabPane tp = lookup(tabPaneSelector);
            if (tp != null) {
                for (Tab tab : tp.getTabs()) {
                    if (tabTitle.equals(tab.getText())) {
                        tp.getSelectionModel().select(tab);
                        break;
                    }
                }
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void clickAlertButton(String text, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean clicked = new AtomicBoolean(false);
            Platform.runLater(() -> {
                for (Window w : Window.getWindows()) {
                    if (w != primaryStage && w.isShowing() && w.getScene() != null && w.getScene().getRoot() != null) {
                        for (Node n : w.getScene().getRoot().lookupAll(".button")) {
                            if (n instanceof Button b && text.equals(b.getText())) {
                                b.fire();
                                clicked.set(true);
                                return;
                            }
                        }
                    }
                }
            });
            WaitForAsyncUtils.waitForFxEvents();
            if (clicked.get()) return;
            Thread.sleep(80);
        }
        fail("Không tìm thấy nút hộp thoại xác nhận: " + text);
    }

    private Stage waitForModalStage(String title, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (Window w : Window.getWindows()) {
                if (w instanceof Stage s && s != primaryStage && s.isShowing() && title.equals(s.getTitle())) {
                    WaitForAsyncUtils.waitForFxEvents();
                    return s;
                }
            }
            Thread.sleep(80);
        }
        fail("Không thấy cửa sổ modal: " + title);
        return null;
    }

    private Stage waitForAnyModalStartingWith(String prefix, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            for (Window w : Window.getWindows()) {
                if (w instanceof Stage s && s != primaryStage && s.isShowing() && s.getTitle() != null && s.getTitle().startsWith(prefix)) {
                    WaitForAsyncUtils.waitForFxEvents();
                    return s;
                }
            }
            Thread.sleep(80);
        }
        fail("Không thấy cửa sổ modal bắt đầu bằng: " + prefix);
        return null;
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T lookup(String selector) {
        if (primaryStage == null || primaryStage.getScene() == null || primaryStage.getScene().getRoot() == null) return null;
        String id = selector.startsWith("#") ? selector.substring(1) : selector;
        return (T) findById(primaryStage.getScene().getRoot(), id);
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T lookupInWindow(Window win, String selector) {
        if (win == null || win.getScene() == null || win.getScene().getRoot() == null) return null;
        String id = selector.startsWith("#") ? selector.substring(1) : selector;
        return (T) findById(win.getScene().getRoot(), id);
    }

    private Node findById(Node node, String id) {
        if (node == null || id == null) return null;
        if (id.equals(node.getId())) return node;
        if (node instanceof javafx.scene.control.ScrollPane sp && sp.getContent() != null) {
            Node found = findById(sp.getContent(), id);
            if (found != null) return found;
        }
        if (node instanceof TabPane tp) {
            for (Tab tab : tp.getTabs()) {
                if (tab.getContent() != null) {
                    Node found = findById(tab.getContent(), id);
                    if (found != null) return found;
                }
            }
        }
        if (node instanceof javafx.scene.Parent p) {
            for (Node child : p.getChildrenUnmodifiable()) {
                Node found = findById(child, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private String labelText(String selector) {
        Label l = lookup(selector);
        return l != null && l.getText() != null ? l.getText() : "";
    }

    private void setTextOnFx(Node node, String value) {
        assertNotNull(node);
        Platform.runLater(() -> {
            if (node instanceof TextField tf) tf.setText(value);
            else if (node instanceof TextArea ta) ta.setText(value);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void setSpinnerValue(String selector, int value) {
        Spinner<Integer> sp = lookup(selector);
        assertNotNull(sp);
        Platform.runLater(() -> sp.getValueFactory().setValue(value));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void waitUntil(BooleanSupplier cond, long timeoutMs, String desc) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            WaitForAsyncUtils.waitForFxEvents();
            if (cond.getAsBoolean()) return;
            Thread.sleep(90);
        }
        fail("Timeout chờ điều kiện: " + desc);
    }

    private void saveShot(String folder, String stepName, Window window) throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        Thread.sleep(150);
        Path dir = REPORT_ROOT.resolve(folder);
        Files.createDirectories(dir);
        File out = dir.resolve(stepName + ".png").toFile();
        AtomicReference<WritableImage> snapRef = new AtomicReference<>();
        Platform.runLater(() -> snapRef.set(window.getScene().snapshot(null)));
        WaitForAsyncUtils.waitForFxEvents();
        if (snapRef.get() != null) {
            ImageIO.write(SwingFXUtils.fromFXImage(snapRef.get(), null), "png", out);
        }
    }

    private int queryInt(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned no row: " + sql);
                return rs.getInt(1);
            }
        }
    }

    private int queryIntSafe(String sql) {
        try {
            return queryInt(sql);
        } catch (Exception e) {
            return -1;
        }
    }

    private String queryStringSafe(String sql) {
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : "";
        } catch (Exception e) {
            return "";
        }
    }

    private void execUpdate(String sql) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement()) {
            st.executeUpdate(sql);
        }
    }
}
