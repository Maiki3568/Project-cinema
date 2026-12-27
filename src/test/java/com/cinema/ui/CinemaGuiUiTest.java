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
import com.cinema.ui.customer.BookingFlowView;
import com.cinema.util.AppConfig;
import com.cinema.util.DatabaseManager;
import javafx.animation.Animation;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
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
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.util.WaitForAsyncUtils;

import javax.imageio.ImageIO;
import java.io.File;
import java.lang.reflect.Field;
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
 * Real-window (non-headless) TestFX GUI test suite verifying Phase 3 checklist items:
 * L01, L02, L03, L12, L17, L22 (3 sub-items), L24.
 * Runs ONLY under `mvn clean test -Pui-test` and strictly against `cinema_desktop_test`.
 */
@ExtendWith(ApplicationExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CinemaGuiUiTest {
    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    private static final Path REPORT_ROOT = Path.of("ui-reports");

    private Stage primaryStage;
    private StackPane rootContainer;

    private User admin;
    private User staff1;
    private User customer1;
    private Showtime demoShowtime;
    private FoodItem popcornM;
    private Theater screen1;

    @BeforeAll
    static void initTestDatabase() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(TEST_DB_URL, user, password);

        // Mandatory safety guard BEFORE opening app window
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

        stage.setTitle("CINEMA UI-TEST (cinema_desktop_test)");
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

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<Movie> cyberList = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false);
        assertFalse(cyberList.isEmpty(), "Demo movie Cyber Horizon 2099 must exist");
        int cyberId = cyberList.get(0).getId();

        demoShowtime = AppServices.SHOWTIME.findShowtimes(cyberId, null, null, tomorrow, true, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19 && s.getStartTime().getMinute() == 0
                        && "Cinema Central".equals(s.getCinemaName())
                        && "Screen 01".equals(s.getTheaterName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Demo showtime not found"));

        popcornM = AppServices.CATALOG.listFoodItems(true).stream()
                .filter(fi -> fi.getFoodName() != null && fi.getFoodName().contains("Bắp rang")
                        && "M".equalsIgnoreCase(fi.getSize()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Bắp rang (M) not found"));

        screen1 = AppServices.CATALOG.listTheaters(null, false).stream()
                .filter(t -> "Screen 01".equals(t.getName()) && "Cinema Central".equals(t.getCinemaName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Screen 01 not found"));
    }

    @Test
    @Order(1)
    void testL01_editShowtimePriceWithoutChanging(FxRobot robot) throws Exception {
        openShell(admin);
        clickNode(robot, "#nav-Suất chiếu");

        waitUntil(() -> {
            TableView<Showtime> tv = lookup(robot, "#adminShowtimesTable");
            return tv != null && tv.getItems().stream().anyMatch(s -> s.getId() == demoShowtime.getId());
        }, 10_000, "AdminShowtimes table loaded demoShowtime");

        scrollTableToItem(robot, "#adminShowtimesTable", s -> ((Showtime) s).getId() == demoShowtime.getId());
        waitUntil(() -> lookup(robot, "#editShowtimeBtn-" + demoShowtime.getId()) != null, 5_000, "Edit showtime button visible");
        saveShot("L01", "01-showtimes-table", primaryStage);

        clickNode(robot, "#editShowtimeBtn-" + demoShowtime.getId());
        Stage dialog = waitForModalStage("Sửa suất chiếu", 8_000);
        TextField priceField = lookupInWindow(dialog, "#showtimePriceField");
        assertNotNull(priceField);
        assertEquals("100000", priceField.getText(), "Giá hiển thị trên form sửa phải là '100000', không kèm .00");
        saveShot("L01", "02-edit-dialog", dialog);

        clickButtonInWindow(dialog, "#showtimeSaveBtn");
        waitUntil(() -> !dialog.isShowing(), 8_000, "Edit showtime dialog closed");
        waitUntil(() -> {
            TableView<Showtime> tv = lookup(robot, "#adminShowtimesTable");
            return tv != null && tv.getItems().stream()
                    .filter(s -> s.getId() == demoShowtime.getId())
                    .anyMatch(s -> s.getBasePrice().compareTo(new BigDecimal("100000")) == 0);
        }, 8_000, "Table reloaded with preserved price");

        saveShot("L01", "03-after-save", primaryStage);

        BigDecimal dbPrice = queryBigDecimal("SELECT base_price FROM showtimes WHERE id = ?", demoShowtime.getId());
        assertEquals(0, new BigDecimal("100000").compareTo(dbPrice),
                "DB base_price phải vẫn là 100000 sau khi mở và lưu không sửa, thực tế: " + dbPrice);
    }

    @Test
    @Order(2)
    void testL02_editFoodItemPriceAndStockDelta(FxRobot robot) throws Exception {
        openShell(admin);
        clickNode(robot, "#nav-Bắp nước");

        waitUntil(() -> {
            TableView<FoodItem> tv = lookup(robot, "#adminFoodItemTable");
            return tv != null && tv.getItems().stream().anyMatch(f -> f.getId() == popcornM.getId());
        }, 10_000, "AdminFood item table loaded popcornM");

        scrollTableToItem(robot, "#adminFoodItemTable", f -> ((FoodItem) f).getId() == popcornM.getId());
        waitUntil(() -> lookup(robot, "#editFoodItemBtn-" + popcornM.getId()) != null, 5_000, "Edit food button visible");
        saveShot("L02", "01-food-table", primaryStage);

        // 1. Open and save without changing anything
        clickNode(robot, "#editFoodItemBtn-" + popcornM.getId());
        Stage dialog1 = waitForModalStage("Sửa size / giá & tồn kho", 8_000);
        TextField price1 = lookupInWindow(dialog1, "#foodItemPriceField");
        TextField stock1 = lookupInWindow(dialog1, "#foodItemStockField");
        assertEquals("50000", price1.getText(), "Giá bắp M trên form phải là '50000'");
        assertEquals("0", stock1.getText(), "Ô điều chỉnh tồn kho (+/-) mặc định phải là '0'");
        saveShot("L02", "02-edit-dialog", dialog1);

        clickButtonInWindow(dialog1, "#foodItemSaveBtn");
        waitUntil(() -> !dialog1.isShowing(), 8_000, "Food edit dialog 1 closed");

        assertEquals(0, new BigDecimal("50000").compareTo(
                queryBigDecimal("SELECT price FROM food_items WHERE id = ?", popcornM.getId())));
        assertEquals(150, queryInt("SELECT stock_quantity FROM food_items WHERE id = ?", popcornM.getId()));

        // 2. Open dialog, simulate concurrent sale (-5 in DB), then submit delta (+2)
        clickNode(robot, "#editFoodItemBtn-" + popcornM.getId());
        Stage dialog2 = waitForModalStage("Sửa size / giá & tồn kho", 8_000);
        execUpdate("UPDATE food_items SET stock_quantity = stock_quantity - 5 WHERE id = ?", popcornM.getId());
        setTextOnFx(lookupInWindow(dialog2, "#foodItemStockField"), "2");
        clickButtonInWindow(dialog2, "#foodItemSaveBtn");
        waitUntil(() -> !dialog2.isShowing(), 8_000, "Food edit dialog 2 closed");

        waitUntil(() -> {
            TableView<FoodItem> tv = lookup(robot, "#adminFoodItemTable");
            return tv != null && tv.getItems().stream()
                    .anyMatch(f -> f.getId() == popcornM.getId() && f.getStockQuantity() == 147);
        }, 8_000, "Food table updated to stock 147");
        saveShot("L02", "03-after-delta-save", primaryStage);

        assertEquals(0, new BigDecimal("50000").compareTo(
                queryBigDecimal("SELECT price FROM food_items WHERE id = ?", popcornM.getId())));
        assertEquals(147, queryInt("SELECT stock_quantity FROM food_items WHERE id = ?", popcornM.getId()),
                "Tồn kho phải là 145 + 2 = 147 (không bị ghi đè bởi số cũ 150 trên form)");
    }

    @Test
    @Order(3)
    void testL03_cancelHoldClearsOldFoodQuantities(FxRobot robot) throws Exception {
        openBookingFlow(customer1, demoShowtime);
        waitUntil(() -> lookup(robot, "#seat-A1") != null
                && lookup(robot, "#bookingFoodSpinner-" + popcornM.getId()) != null,
                10_000, "Booking flow seats and food loaded");

        clickNode(robot, "#seat-A1");
        setSpinnerValue(robot, "#bookingFoodSpinner-" + popcornM.getId(), 2);

        waitUntil(() -> "100.000 ₫".equals(labelText(robot, "#bookingFoodSubLbl"))
                && "200.000 ₫".equals(labelText(robot, "#bookingTotalLbl")),
                5_000, "Totals updated with 2 popcorn M");
        saveShot("L03", "01-selected-with-food", primaryStage);

        clickNode(robot, "#bookingHoldBtn");
        waitUntil(() -> {
            Button hb = lookup(robot, "#bookingHoldBtn");
            return hb != null && hb.getText() != null && hb.getText().startsWith("Đang giữ ghế:");
        }, 10_000, "Hold created and payment card visible");
        saveShot("L03", "02-held-with-food", primaryStage);

        // Cancel hold + confirm dialog
        clickNode(robot, "#bookingCancelHoldBtn");
        clickAlertButton("Hủy đơn", 8_000);

        waitUntil(() -> {
            Spinner<Integer> sp = lookup(robot, "#bookingFoodSpinner-" + popcornM.getId());
            Button reload = lookup(robot, "#bookingReloadSeatsBtn");
            Button hb = lookup(robot, "#bookingHoldBtn");
            return sp != null && sp.getValue() == 0 && reload != null && !reload.isDisabled()
                    && hb != null && "Giữ ghế (5 phút)".equals(hb.getText())
                    && "0 ₫".equals(labelText(robot, "#bookingFoodSubLbl"));
        }, 10_000, "After cancel hold, food quantities cleared");
        saveShot("L03", "03-after-cancel-reset", primaryStage);

        // Re-hold A1 WITHOUT food (wait until seat map finishes reloading; A1 stays selected if still available)
        waitUntil(() -> {
            Button a1 = lookup(robot, "#seat-A1");
            return a1 != null && !a1.isDisabled();
        }, 10_000, "Seat A1 reloaded and selectable");
        Button a1AfterCancel = lookup(robot, "#seat-A1");
        if (!a1AfterCancel.getStyleClass().contains("seat-selected")) {
            clickNode(robot, "#seat-A1");
        }
        waitUntil(() -> "100.000 ₫".equals(labelText(robot, "#bookingTotalLbl")),
                5_000, "Re-hold total shows 100.000 before holding");
        clickNode(robot, "#bookingHoldBtn");
        waitUntil(() -> {
            Button hb = lookup(robot, "#bookingHoldBtn");
            return hb != null && hb.getText() != null && hb.getText().startsWith("Đang giữ ghế:");
        }, 10_000, "Second hold created");
        saveShot("L03", "04-rehold-no-food", primaryStage);

        // Assert DB for the active PENDING booking
        int pendingId = queryInt(
                "SELECT id FROM bookings WHERE user_id = ? AND payment_status = 'PENDING' ORDER BY id DESC LIMIT 1",
                customer1.getId());
        int foodOrderRows = queryInt("SELECT COUNT(*) FROM food_orders WHERE booking_id = ?", pendingId);
        BigDecimal foodSub = queryBigDecimal("SELECT food_subtotal FROM bookings WHERE id = ?", pendingId);
        BigDecimal total = queryBigDecimal("SELECT total_amount FROM bookings WHERE id = ?", pendingId);

        assertEquals(0, foodOrderRows, "Đơn giữ lại không được dính dòng food_orders cũ!");
        assertEquals(0, BigDecimal.ZERO.compareTo(foodSub), "food_subtotal phải là 0");
        assertEquals(0, new BigDecimal("100000").compareTo(total), "total_amount phải là 100000");
    }

    @Test
    @Order(4)
    void testL12_posInsufficientCashKeepsSeatAndStock(FxRobot robot) throws Exception {
        openShell(staff1);
        waitUntil(() -> lookup(robot, "#posDatePicker") != null && lookup(robot, "#posShowtimePicker") != null,
                8_000, "POS loaded");

        int bookingsBefore = queryInt(
                "SELECT COUNT(DISTINCT b.id) FROM bookings b JOIN tickets t ON t.booking_id = b.id JOIN showtime_seats ss ON ss.id = t.showtime_seat_id WHERE ss.showtime_id = ?",
                demoShowtime.getId());

        setDatePickerValue(robot, "#posDatePicker", LocalDate.now().plusDays(1));
        waitUntil(() -> {
            ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
            return cb != null && cb.getItems().stream().anyMatch(s -> s.getId() == demoShowtime.getId());
        }, 10_000, "POS loaded tomorrow showtimes");

        Platform.runLater(() -> {
            ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
            cb.getItems().stream().filter(s -> s.getId() == demoShowtime.getId()).findFirst().ifPresent(cb::setValue);
            cb.fireEvent(new ActionEvent());
        });
        WaitForAsyncUtils.waitForFxEvents();

        waitUntil(() -> lookup(robot, "#seat-A1") != null
                && lookup(robot, "#posFoodSpinner-" + popcornM.getId()) != null,
                10_000, "POS seat map and food loaded");

        clickNode(robot, "#seat-A1");
        setSpinnerValue(robot, "#posFoodSpinner-" + popcornM.getId(), 1);
        setTextOnFx(lookup(robot, "#posCashField"), "50000");

        waitUntil(() -> labelText(robot, "#posChangeLbl").contains("Thiếu"), 5_000, "Change label shows Thiếu");
        saveShot("L12", "01-insufficient-cash", primaryStage);

        clickNode(robot, "#posSellBtn");
        WaitForAsyncUtils.waitForFxEvents();
        saveShot("L12", "02-after-blocked-sell", primaryStage);

        // Verify DB untouched
        int bookingsAfter = queryInt(
                "SELECT COUNT(DISTINCT b.id) FROM bookings b JOIN tickets t ON t.booking_id = b.id JOIN showtime_seats ss ON ss.id = t.showtime_seat_id WHERE ss.showtime_id = ?",
                demoShowtime.getId());
        assertEquals(bookingsBefore, bookingsAfter, "Không được tạo booking mới khi tiền khách đưa không đủ");
        assertEquals(ShowtimeSeat.Status.AVAILABLE, seatStatus(demoShowtime.getId(), "A1"), "Ghế A1 phải vẫn AVAILABLE");
        assertEquals(150, queryInt("SELECT stock_quantity FROM food_items WHERE id = ?", popcornM.getId()),
                "Tồn kho Bắp rang M phải vẫn là 150");
    }

    @Test
    @Order(5)
    void testL17_holdLocksControlsAndCancelUnlocks(FxRobot robot) throws Exception {
        openBookingFlow(customer1, demoShowtime);
        waitUntil(() -> lookup(robot, "#seat-A1") != null
                && lookup(robot, "#bookingFoodSpinner-" + popcornM.getId()) != null,
                10_000, "Booking flow loaded");

        clickNode(robot, "#seat-A1");
        clickNode(robot, "#bookingHoldBtn");
        waitUntil(() -> {
            Button hb = lookup(robot, "#bookingHoldBtn");
            return hb != null && hb.getText() != null && hb.getText().startsWith("Đang giữ ghế:");
        }, 10_000, "Hold active");

        Spinner<Integer> sp = lookup(robot, "#bookingFoodSpinner-" + popcornM.getId());
        TextField promo = lookup(robot, "#bookingPromoField");
        Button applyPromo = lookup(robot, "#bookingApplyPromoBtn");
        Button reload = lookup(robot, "#bookingReloadSeatsBtn");

        assertTrue(sp.isDisabled(), "Spinner bắp nước phải bị khóa khi đang giữ ghế");
        assertTrue(promo.isDisabled(), "Ô mã khuyến mãi phải bị khóa khi đang giữ ghế");
        assertTrue(applyPromo.isDisabled(), "Nút Áp dụng mã phải bị khóa khi đang giữ ghế");
        assertTrue(reload.isDisabled(), "Nút Tải lại sơ đồ phải bị khóa khi đang giữ ghế");
        saveShot("L17", "01-controls-locked-while-held", primaryStage);

        clickNode(robot, "#bookingCancelHoldBtn");
        clickAlertButton("Hủy đơn", 8_000);

        waitUntil(() -> {
            Button rl = lookup(robot, "#bookingReloadSeatsBtn");
            return rl != null && !rl.isDisabled();
        }, 10_000, "Controls unlocked after cancel");

        Spinner<Integer> spAfter = lookup(robot, "#bookingFoodSpinner-" + popcornM.getId());
        assertFalse(spAfter.isDisabled(), "Spinner bắp nước phải mở lại sau khi hủy giữ ghế");
        assertFalse(promo.isDisabled(), "Ô mã khuyến mãi phải mở lại sau khi hủy giữ ghế");
        assertFalse(applyPromo.isDisabled(), "Nút Áp dụng mã phải mở lại sau khi hủy giữ ghế");
        assertFalse(reload.isDisabled(), "Nút Tải lại sơ đồ phải mở lại sau khi hủy giữ ghế");
        saveShot("L17", "02-controls-unlocked-after-cancel", primaryStage);
    }

    @Test
    @Order(6)
    void testL22_seatDesignerSingleVip_timelineStop_andRequestSeq(FxRobot robot) throws Exception {
        // --- (a) Single VIP seat preserved on Apply Grid ---
        openShell(admin);
        clickNode(robot, "#nav-Rạp & phòng");
        waitUntil(() -> lookup(robot, "#adminCinemasTabPane") != null, 8_000, "AdminCinemas tabs loaded");

        Platform.runLater(() -> {
            TabPane tp = lookup(robot, "#adminCinemasTabPane");
            for (Tab tab : tp.getTabs()) {
                if ("Thiết kế sơ đồ ghế".equals(tab.getText())) {
                    tp.getSelectionModel().select(tab);
                    break;
                }
            }
        });
        WaitForAsyncUtils.waitForFxEvents();

        waitUntil(() -> {
            ComboBox<Theater> tb = lookup(robot, "#designerTheaterBox");
            return tb != null && tb.getItems().stream().anyMatch(t -> t.getId() == screen1.getId());
        }, 8_000, "Designer theaters loaded");

        Platform.runLater(() -> {
            ComboBox<Theater> tb = lookup(robot, "#designerTheaterBox");
            tb.getItems().stream().filter(t -> t.getId() == screen1.getId()).findFirst().ifPresent(tb::setValue);
            tb.fireEvent(new ActionEvent());
        });
        waitUntil(() -> lookup(robot, "#designerSeat-A1") != null, 8_000, "Designer seats loaded");

        clickNode(robot, "#designerModeVipRadio");
        clickNode(robot, "#designerSeat-A1");
        waitUntil(() -> {
            Button b = lookup(robot, "#designerSeat-A1");
            return b != null && b.getStyleClass().contains("seat-vip");
        }, 8_000, "A1 switched to VIP in designer");

        TextField vipRows = lookup(robot, "#designerVipRowsField");
        assertFalse(vipRows.getText().contains("A"), "Ô Hàng VIP không được tự thêm hàng A khi chỉ đổi ghế A1");
        assertEquals("VIP", queryString("SELECT seat_type FROM seats WHERE theater_id = ? AND row_label = 'A' AND seat_number = 1", screen1.getId()));
        assertEquals("REGULAR", queryString("SELECT seat_type FROM seats WHERE theater_id = ? AND row_label = 'A' AND seat_number = 2", screen1.getId()));
        saveShot("L22", "01-single-vip-a1", primaryStage);

        Button seatA1BeforeApply = lookup(robot, "#designerSeat-A1");
        clickNode(robot, "#designerApplyGridBtn");
        clickAlertButton("Áp dụng", 8_000);
        waitUntil(() -> {
            Button b = lookup(robot, "#designerSeat-A1");
            return b != null && b != seatA1BeforeApply && b.getStyleClass().contains("seat-vip");
        }, 10_000, "Grid re-applied and reloaded from DB");

        assertEquals("VIP", queryString("SELECT seat_type FROM seats WHERE theater_id = ? AND row_label = 'A' AND seat_number = 1", screen1.getId()),
                "Ghế A1 phải vẫn là VIP sau khi Áp dụng lưới ghế");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM seats WHERE theater_id = ? AND row_label = 'A' AND seat_type = 'VIP'", screen1.getId()),
                "Chỉ đúng 1 ghế (A1) trong hàng A được là VIP, không biến cả hàng thành VIP!");
        saveShot("L22", "02-after-apply-grid", primaryStage);

        // --- (b) Timeline stops on switching nav & on logout ---
        MainShellView customerShell = openShell(customer1);
        BookingFlowView flow1 = new BookingFlowView(customer1, demoShowtime, () -> customerShell.navigate("Phim"));
        Platform.runLater(() -> customerShell.showSubView("Đặt vé", flow1.getRoot()));
        waitUntil(() -> lookup(robot, "#seat-A1") != null, 10_000, "BookingFlow 1 loaded");

        clickNode(robot, "#seat-A1");
        clickNode(robot, "#bookingHoldBtn");
        waitUntil(() -> getTimelineStatus(flow1) == Animation.Status.RUNNING, 10_000, "Timeline 1 running");
        saveShot("L22", "03-timeline-running", primaryStage);

        clickNode(robot, "#nav-Vé của tôi");
        WaitForAsyncUtils.waitForFxEvents();
        waitUntil(() -> getTimelineStatus(flow1) != Animation.Status.RUNNING, 5_000, "Timeline 1 stopped on nav switch");

        BookingFlowView flow2 = new BookingFlowView(customer1, demoShowtime, () -> customerShell.navigate("Phim"));
        Platform.runLater(() -> customerShell.showSubView("Đặt vé", flow2.getRoot()));
        waitUntil(() -> lookup(robot, "#seat-A2") != null, 10_000, "BookingFlow 2 loaded");

        clickNode(robot, "#seat-A2");
        clickNode(robot, "#bookingHoldBtn");
        waitUntil(() -> getTimelineStatus(flow2) == Animation.Status.RUNNING, 10_000, "Timeline 2 running");

        clickNode(robot, "#sidebarLogoutBtn");
        WaitForAsyncUtils.waitForFxEvents();
        waitUntil(() -> getTimelineStatus(flow2) != Animation.Status.RUNNING, 5_000, "Timeline 2 stopped on logout");
        saveShot("L22", "04-after-nav-and-logout", primaryStage);

        // --- (c) Rapid date switching (requestSeq) in PosView ---
        openShell(staff1);
        waitUntil(() -> lookup(robot, "#posDatePicker") != null, 8_000, "POS opened");
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        LocalDate[] rapidDates = {
                LocalDate.now(),
                LocalDate.now().plusDays(2),
                LocalDate.now().plusDays(3),
                LocalDate.now().plusDays(4),
                tomorrow
        };
        Platform.runLater(() -> {
            DatePicker dp = lookup(robot, "#posDatePicker");
            for (LocalDate d : rapidDates) {
                dp.setValue(d);
                dp.fireEvent(new ActionEvent());
            }
        });
        waitUntil(() -> {
            ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
            return cb != null && !cb.getItems().isEmpty()
                    && cb.getItems().stream().allMatch(s -> s.getStartTime().toLocalDate().equals(tomorrow));
        }, 10_000, "POS settled on final date showtimes");
        Thread.sleep(600); // Ensure no late stale AsyncTask overwrites final date
        WaitForAsyncUtils.waitForFxEvents();
        ComboBox<Showtime> finalCb = lookup(robot, "#posShowtimePicker");
        assertTrue(finalCb.getItems().stream().allMatch(s -> s.getStartTime().toLocalDate().equals(tomorrow)),
                "Kết quả tải suất chiếu cũ về muộn không được ghi đè ngày chọn cuối cùng");
        saveShot("L22", "05-pos-rapid-date-settled", primaryStage);
    }

    @Test
    @Order(7)
    void testL24_onlyPaidBookingsShowQrAndPdf(FxRobot robot) throws Exception {
        Booking paid = createBooking("A1", BookingStatus.PAID);
        Booking pending = createBooking("A2", BookingStatus.PENDING);
        Booking cancelled = createBooking("A3", BookingStatus.CANCELLED);
        Booking refunded = createBooking("A4", BookingStatus.REFUNDED);

        openShell(customer1);
        clickNode(robot, "#nav-Vé của tôi");

        waitUntil(() -> lookup(robot, "#bookingViewBtn-" + paid.getId()) != null
                && lookup(robot, "#bookingViewBtn-" + pending.getId()) != null
                && lookup(robot, "#bookingViewBtn-" + cancelled.getId()) != null
                && lookup(robot, "#bookingViewBtn-" + refunded.getId()) != null,
                10_000, "MyBookings cards loaded");
        saveShot("L24", "01-my-bookings-list", primaryStage);

        // PAID: QR + PDF allowed
        assertEquals("Chi tiết / QR / PDF", ((Button) lookup(robot, "#bookingViewBtn-" + paid.getId())).getText());
        clickNode(robot, "#bookingViewBtn-" + paid.getId());
        Stage paidDlg = waitForModalStage("Chi tiết vé — " + paid.getBookingCode(), 8_000);
        String paidCode = paid.getTickets().get(0).getTicketCode();
        assertNotNull(lookupInWindow(paidDlg, "#ticketQr-" + paidCode), "Đơn PAID phải hiện mã QR");
        assertNotNull(lookupInWindow(paidDlg, "#ticketSavePdfBtn"), "Đơn PAID phải có nút Lưu vé PDF");
        saveShot("L24", "02-paid-dialog", paidDlg);
        clickButtonInWindow(paidDlg, "#ticketCloseBtn");
        waitUntil(() -> !paidDlg.isShowing(), 6_000, "PAID dialog closed");

        // PENDING, CANCELLED, REFUNDED: NO QR, NO PDF
        verifyNonPaidDialog(robot, pending, "03-pending-dialog");
        verifyNonPaidDialog(robot, cancelled, "04-cancelled-dialog");
        verifyNonPaidDialog(robot, refunded, "05-refunded-dialog");
    }

    @Test
    @Order(8)
    void testL22c_posSeatRequestSeqIgnoresLateResponse(FxRobot robot) throws Exception {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Showtime st1 = demoShowtime; // 19:00 Cinema Central Screen 01
        Showtime st2 = AppServices.SHOWTIME.findShowtimes(null, screen1.getCinemaId(), screen1.getId(), tomorrow, true, false).stream()
                .filter(s -> s.getId() != st1.getId())
                .findFirst().orElseThrow(() -> new AssertionError("Need second showtime at Screen 01 tomorrow"));

        // Sell DIFFERENT seats: A1 in st1, B2 in st2
        bookSeatPaid(st1.getId(), "A1");
        bookSeatPaid(st2.getId(), "B2");

        java.util.concurrent.CountDownLatch st1Entered = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseSt1 = new java.util.concurrent.CountDownLatch(1);

        com.cinema.ui.staff.PosView.testSeatLoadDelayHook = showtimeId -> {
            if (showtimeId == st1.getId()) {
                st1Entered.countDown();
                try {
                    releaseSt1.await(8, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        try {
            openShell(staff1);
            waitUntil(() -> lookup(robot, "#posDatePicker") != null && lookup(robot, "#posShowtimePicker") != null,
                    8_000, "POS loaded");

            setDatePickerValue(robot, "#posDatePicker", tomorrow);
            waitUntil(() -> {
                ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
                return cb != null && cb.getItems().stream().anyMatch(s -> s.getId() == st1.getId())
                        && cb.getItems().stream().anyMatch(s -> s.getId() == st2.getId());
            }, 10_000, "POS loaded st1 and st2");

            // Select st1 first -> its background fetch blocks after reading DB (A1 BOOKED)
            Platform.runLater(() -> {
                ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
                cb.getItems().stream().filter(s -> s.getId() == st1.getId()).findFirst().ifPresent(cb::setValue);
                cb.fireEvent(new ActionEvent());
            });
            assertTrue(st1Entered.await(8, java.util.concurrent.TimeUnit.SECONDS), "st1 background load did not enter hook");

            // Rapidly switch to st2 (B2 BOOKED, A1 AVAILABLE)
            Platform.runLater(() -> {
                ComboBox<Showtime> cb = lookup(robot, "#posShowtimePicker");
                cb.getItems().stream().filter(s -> s.getId() == st2.getId()).findFirst().ifPresent(cb::setValue);
                cb.fireEvent(new ActionEvent());
            });

            waitUntil(() -> {
                Button a1 = lookup(robot, "#seat-A1");
                Button b2 = lookup(robot, "#seat-B2");
                return a1 != null && b2 != null
                        && b2.getStyleClass().contains("seat-booked")
                        && a1.getStyleClass().contains("seat-available");
            }, 10_000, "POS rendered st2 (B2 BOOKED, A1 AVAILABLE)");

            // Now let stale st1 response finish and attempt to overwrite UI
            releaseSt1.countDown();
            Thread.sleep(600);
            WaitForAsyncUtils.waitForFxEvents();

            Button a1Final = lookup(robot, "#seat-A1");
            Button b2Final = lookup(robot, "#seat-B2");
            assertTrue(b2Final.getStyleClass().contains("seat-booked") && b2Final.isDisabled(),
                    "L22c PosView: Kết quả suất cũ (st1) về muộn đã ghi đè mất B2 BOOKED của st2!");
            assertTrue(a1Final.getStyleClass().contains("seat-available") && !a1Final.isDisabled(),
                    "L22c PosView: Kết quả suất cũ (st1) về muộn đã ghi đè A1 thành BOOKED!");
            saveShot("L22c", "01-pos-after-stale-st1", primaryStage);
        } finally {
            releaseSt1.countDown();
            com.cinema.ui.staff.PosView.testSeatLoadDelayHook = null;
        }
    }

    @Test
    @Order(9)
    void testL22c_bookingFlowSeatRequestSeqIgnoresLateResponse(FxRobot robot) throws Exception {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Showtime st1 = demoShowtime;
        Showtime st2 = AppServices.SHOWTIME.findShowtimes(null, screen1.getCinemaId(), screen1.getId(), tomorrow, true, false).stream()
                .filter(s -> s.getId() != st1.getId())
                .findFirst().orElseThrow(() -> new AssertionError("Need second showtime at Screen 01 tomorrow"));

        // Sell DIFFERENT seats: A1 in st1, B2 in st2
        bookSeatPaid(st1.getId(), "A1");
        bookSeatPaid(st2.getId(), "B2");

        java.util.concurrent.CountDownLatch st1Entered = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseSt1 = new java.util.concurrent.CountDownLatch(1);

        BookingFlowView.testSeatLoadDelayHook = (seq, showtimeId) -> {
            if (showtimeId == st1.getId()) {
                st1Entered.countDown();
                try {
                    releaseSt1.await(8, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        try {
            BookingFlowView flow = openBookingFlow(customer1, st1);
            assertTrue(st1Entered.await(8, java.util.concurrent.TimeUnit.SECONDS), "BookingFlow st1 load did not enter hook");

            // Rapidly switch to st2 before st1 finishes
            Platform.runLater(() -> flow.switchShowtimeForTest(st2));

            waitUntil(() -> {
                Button a1 = lookup(robot, "#seat-A1");
                Button b2 = lookup(robot, "#seat-B2");
                return a1 != null && b2 != null
                        && b2.getStyleClass().contains("seat-booked")
                        && a1.getStyleClass().contains("seat-available");
            }, 10_000, "BookingFlow rendered st2 (B2 BOOKED, A1 AVAILABLE)");

            // Release stale st1 response
            releaseSt1.countDown();
            Thread.sleep(600);
            WaitForAsyncUtils.waitForFxEvents();

            Button a1Final = lookup(robot, "#seat-A1");
            Button b2Final = lookup(robot, "#seat-B2");
            assertTrue(b2Final.getStyleClass().contains("seat-booked") && b2Final.isDisabled(),
                    "L22c BookingFlowView: Kết quả suất cũ (st1) về muộn đã ghi đè mất B2 BOOKED của st2!");
            assertTrue(a1Final.getStyleClass().contains("seat-available") && !a1Final.isDisabled(),
                    "L22c BookingFlowView: Kết quả suất cũ (st1) về muộn đã ghi đè A1 thành BOOKED!");
            saveShot("L22c", "02-booking-after-stale-st1", primaryStage);
        } finally {
            releaseSt1.countDown();
            BookingFlowView.testSeatLoadDelayHook = null;
        }
    }

    private void bookSeatPaid(int showtimeId, String seatLabel) {
        ShowtimeSeat ss = AppServices.SHOWTIME.getShowtimeSeats(showtimeId).stream()
                .filter(s -> seatLabel.equals(s.getSeatLabel()))
                .findFirst().orElseThrow();
        Booking b = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, showtimeId,
                List.of(new BookingService.SeatSelection(ss.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        AppServices.BOOKING.payBooking(customer1, b.getId(), PaymentMethod.VNPAY, null);
    }

    private void verifyNonPaidDialog(FxRobot robot, Booking b, String shotName) throws Exception {
        Button btn = lookup(robot, "#bookingViewBtn-" + b.getId());
        assertEquals("Xem chi tiết", btn.getText(), "Đơn " + b.getPaymentStatus() + " phải ghi 'Xem chi tiết'");
        clickNode(robot, "#bookingViewBtn-" + b.getId());
        Stage dlg = waitForModalStage("Chi tiết vé — " + b.getBookingCode(), 8_000);
        String tkCode = b.getTickets().get(0).getTicketCode();
        assertNull(lookupInWindow(dlg, "#ticketQr-" + tkCode), "Đơn " + b.getPaymentStatus() + " KHÔNG được hiện QR");
        assertNotNull(lookupInWindow(dlg, "#ticketNoQr-" + tkCode), "Đơn " + b.getPaymentStatus() + " phải hiện nhãn Không có mã QR");
        assertNull(lookupInWindow(dlg, "#ticketSavePdfBtn"), "Đơn " + b.getPaymentStatus() + " KHÔNG được hiện nút Lưu vé PDF");
        saveShot("L24", shotName, dlg);
        clickButtonInWindow(dlg, "#ticketCloseBtn");
        waitUntil(() -> !dlg.isShowing(), 6_000, b.getPaymentStatus() + " dialog closed");
    }

    private Booking createBooking(String seatLabel, BookingStatus target) {
        ShowtimeSeat ss = AppServices.SHOWTIME.getShowtimeSeats(demoShowtime.getId()).stream()
                .filter(s -> seatLabel.equals(s.getSeatLabel()))
                .findFirst()
                .orElseThrow();
        Booking b = AppServices.BOOKING.holdSeatsAndCreateBooking(
                customer1, demoShowtime.getId(),
                List.of(new BookingService.SeatSelection(ss.getSeatId(), TicketType.ADULT)),
                List.of(), null, false, null, null);
        if (target == BookingStatus.PAID) {
            return AppServices.BOOKING.payBooking(customer1, b.getId(), PaymentMethod.VNPAY, null);
        }
        if (target == BookingStatus.CANCELLED) {
            return AppServices.BOOKING.cancelOrRefundBooking(customer1, b.getId());
        }
        if (target == BookingStatus.REFUNDED) {
            Booking paid = AppServices.BOOKING.payBooking(customer1, b.getId(), PaymentMethod.VNPAY, null);
            return AppServices.BOOKING.cancelOrRefundBooking(customer1, paid.getId());
        }
        return b;
    }

    private MainShellView openShell(User user) {
        SessionContext.setCurrentUser(user);
        AtomicReference<MainShellView> ref = new AtomicReference<>();
        Platform.runLater(() -> {
            MainShellView shell = new MainShellView(user, () -> {
                SessionContext.clear();
                rootContainer.getChildren().setAll(new Label("Đã đăng xuất"));
            });
            ref.set(shell);
            rootContainer.getChildren().setAll(shell.getRoot());
        });
        WaitForAsyncUtils.waitForFxEvents();
        return ref.get();
    }

    private BookingFlowView openBookingFlow(User user, Showtime showtime) {
        MainShellView shell = openShell(user);
        AtomicReference<BookingFlowView> ref = new AtomicReference<>();
        Platform.runLater(() -> {
            BookingFlowView flow = new BookingFlowView(user, showtime, () -> shell.navigate("Phim"));
            ref.set(flow);
            shell.showSubView("Đặt vé", flow.getRoot());
        });
        WaitForAsyncUtils.waitForFxEvents();
        return ref.get();
    }

    private Animation.Status getTimelineStatus(BookingFlowView flow) {
        try {
            Field f = BookingFlowView.class.getDeclaredField("countdownTimeline");
            f.setAccessible(true);
            Timeline tl = (Timeline) f.get(flow);
            return tl != null ? tl.getStatus() : Animation.Status.STOPPED;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void clickNode(FxRobot robot, String selector) {
        WaitForAsyncUtils.waitForFxEvents();
        Node n = lookup(robot, selector);
        assertNotNull(n, "Không tìm thấy control: " + selector);
        Platform.runLater(() -> {
            if (n instanceof Button b) {
                b.fire();
            } else if (n instanceof javafx.scene.control.RadioButton rb) {
                rb.setSelected(true);
                rb.fire();
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void clickButtonInWindow(Window win, String selector) {
        Platform.runLater(() -> {
            Node n = win.getScene().lookup(selector);
            if (n instanceof Button b) b.fire();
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

    @SuppressWarnings("unchecked")
    private <T extends Node> T lookup(FxRobot robot, String selector) {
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

    private String labelText(FxRobot robot, String selector) {
        Label l = lookup(robot, selector);
        return l != null && l.getText() != null ? l.getText() : "";
    }

    private void setTextOnFx(TextField tf, String value) {
        assertNotNull(tf);
        Platform.runLater(() -> tf.setText(value));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void setSpinnerValue(FxRobot robot, String selector, int value) {
        Spinner<Integer> sp = lookup(robot, selector);
        assertNotNull(sp, "Không tìm thấy spinner: " + selector);
        Platform.runLater(() -> sp.getValueFactory().setValue(value));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void setDatePickerValue(FxRobot robot, String selector, LocalDate date) {
        DatePicker dp = lookup(robot, selector);
        assertNotNull(dp, "Không tìm thấy DatePicker: " + selector);
        Platform.runLater(() -> {
            dp.setValue(date);
            dp.fireEvent(new ActionEvent());
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @SuppressWarnings("unchecked")
    private <T> void scrollTableToItem(FxRobot robot, String tableSelector, java.util.function.Predicate<Object> pred) {
        Platform.runLater(() -> {
            TableView<T> tv = lookup(robot, tableSelector);
            if (tv != null) {
                for (int i = 0; i < tv.getItems().size(); i++) {
                    if (pred.test(tv.getItems().get(i))) {
                        tv.scrollTo(i);
                        tv.getSelectionModel().select(i);
                        break;
                    }
                }
            }
        });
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

    private void saveShot(String bugCode, String stepName, Window window) throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        Thread.sleep(150);
        Path dir = REPORT_ROOT.resolve(bugCode);
        Files.createDirectories(dir);
        File out = dir.resolve(stepName + ".png").toFile();
        AtomicReference<WritableImage> snapRef = new AtomicReference<>();
        AtomicReference<Throwable> errRef = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                snapRef.set(window.getScene().snapshot(null));
            } catch (Throwable t) {
                errRef.set(t);
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
        if (errRef.get() != null) throw new RuntimeException(errRef.get());
        if (snapRef.get() != null) {
            ImageIO.write(SwingFXUtils.fromFXImage(snapRef.get(), null), "png", out);
        }
    }

    private BigDecimal queryBigDecimal(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned no row: " + sql);
                return rs.getBigDecimal(1);
            }
        }
    }

    private int queryInt(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned no row: " + sql);
                return rs.getInt(1);
            }
        }
    }

    private String queryString(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned no row: " + sql);
                return rs.getString(1);
            }
        }
    }

    private void execUpdate(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        }
    }

    private ShowtimeSeat.Status seatStatus(int showtimeId, String label) {
        return AppServices.SHOWTIME.getShowtimeSeats(showtimeId).stream()
                .filter(s -> label.equals(s.getSeatLabel()))
                .findFirst()
                .orElseThrow()
                .getStatus();
    }

    private void bind(PreparedStatement ps, Object... params) throws Exception {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }
}
