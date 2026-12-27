package com.cinema.ui;

import atlantafx.base.theme.PrimerDark;
import com.cinema.app.AppServices;
import com.cinema.model.Cinema;
import com.cinema.model.City;
import com.cinema.model.Food;
import com.cinema.model.FoodItem;
import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.Promotion;
import com.cinema.model.Showtime;
import com.cinema.model.Staff;
import com.cinema.model.Theater;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.security.SessionContext;
import com.cinema.util.AppConfig;
import com.cinema.util.DatabaseManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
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
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Exhaustive TestFX GUI verification for ALL 10 Admin Edit forms:
 * Movies, Genres, Promotions (incl. decimal 12.50), Staff, Cities, Cinemas, Theaters,
 * Showtimes, Food (both tabs), and Users (role + reset password + lock/unlock).
 * For each form:
 *   (a) Open Edit -> Save without changing -> ALL DB columns unchanged.
 *   (b) Change 1 single field -> ONLY that field changes in DB.
 *   (c) Toggle active / deactivate / hard-delete where applicable.
 */
@ExtendWith(ApplicationExtension.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AdminEditFormsGuiUiTest {
    private static final String DEFAULT_TEST_DB_URL =
            "jdbc:mysql://localhost:3306/cinema_desktop_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8";
    private static final Path REPORT_DIR = Path.of("ui-reports", "EDIT_FORMS");

    private Stage primaryStage;
    private StackPane rootContainer;
    private User admin;

    @BeforeAll
    static void initDb() throws Exception {
        String user = System.getenv().getOrDefault("CINEMA_DB_USER", "root");
        String password = System.getenv().getOrDefault("CINEMA_DB_PASSWORD", "");
        AppConfig cfg = AppConfig.forTest(DEFAULT_TEST_DB_URL, user, password);
        String url = cfg.getDbUrl();
        System.out.println("UI-TEST JDBC URL: " + url);
        if (url == null || !url.contains("/cinema_desktop_test")) {
            throw new IllegalStateException("SAFETY ABORT: URL does not target cinema_desktop_test: " + url);
        }
        DatabaseManager.initialize(cfg);
    }

    @AfterAll
    static void shutdownDb() {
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
        stage.setTitle("CINEMA EDIT-FORMS UI-TEST (cinema_desktop_test)");
        stage.setScene(scene);
        stage.show();
        stage.toFront();
    }

    @BeforeEach
    void resetDemo() throws Exception {
        String activeUrl = DatabaseManager.getActiveConfig() != null
                ? DatabaseManager.getActiveConfig().getDbUrl() : "";
        assertTrue(activeUrl.contains("/cinema_desktop_test"));
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            String[] tables = {
                    "food_orders", "payments", "tickets", "bookings", "reviews",
                    "showtime_seats", "showtimes", "movie_genres", "movies", "genres",
                    "seats", "theaters", "staff", "cinemas", "cities",
                    "food_items", "food", "promotions", "users"
            };
            for (String t : tables) st.executeUpdate("DELETE FROM " + t);
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        AppServices.SEED.seedDemoData();
        admin = AppServices.AUTH.login("admin", "admin1234");
        openShell(admin);
    }

    @Test
    @Order(1)
    void testEditMovieForm() throws Exception {
        Movie cyber = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, true).get(0);
        Map<String, Object> before = queryRow("SELECT * FROM movies WHERE id = ?", cyber.getId());
        List<Integer> genresBefore = queryIntList("SELECT genre_id FROM movie_genres WHERE movie_id = ? ORDER BY genre_id", cyber.getId());

        clickById("#nav-Phim");
        waitUntil(() -> lookup("#adminMoviesTable") != null && ((TableView<?>) lookup("#adminMoviesTable")).getItems().size() > 0,
                8_000, "AdminMovies loaded");
        scrollTableTo("#adminMoviesTable", m -> ((Movie) m).getId() == cyber.getId());
        waitUntil(() -> lookup("#editMovieBtn-" + cyber.getId()) != null, 6_000, "editMovieBtn visible");

        // (a) Save unchanged
        clickById("#editMovieBtn-" + cyber.getId());
        Stage d1 = waitForModal("Sửa thông tin phim", 8_000);
        saveShot("01-movie-edit-dialog", d1);
        clickInWin(d1, "#movieSaveBtn");
        waitUntil(() -> !d1.isShowing(), 8_000, "Movie dialog closed");
        waitForReload(300);
        assertEquals(before, queryRow("SELECT * FROM movies WHERE id = ?", cyber.getId()), "Movie unchanged after Save");
        assertEquals(genresBefore, queryIntList("SELECT genre_id FROM movie_genres WHERE movie_id = ? ORDER BY genre_id", cyber.getId()));

        // (b) Change ONLY title
        scrollTableTo("#adminMoviesTable", m -> ((Movie) m).getId() == cyber.getId());
        waitUntil(() -> lookup("#editMovieBtn-" + cyber.getId()) != null, 6_000, "editMovieBtn visible again");
        clickById("#editMovieBtn-" + cyber.getId());
        Stage d2 = waitForModal("Sửa thông tin phim", 8_000);
        setText(lookupInWin(d2, "#movieTitleField"), "Cyber Horizon 2099 Remastered");
        clickInWin(d2, "#movieSaveBtn");
        waitUntil(() -> !d2.isShowing(), 8_000, "Movie dialog 2 closed");
        waitUntil(() -> "Cyber Horizon 2099 Remastered".equals(queryRow("SELECT title FROM movies WHERE id = ?", cyber.getId()).get("title")),
                8_000, "Movie title updated");
        Map<String, Object> afterEdit = queryRow("SELECT * FROM movies WHERE id = ?", cyber.getId());
        assertOnlyChanged(before, afterEdit, "title", "Cyber Horizon 2099 Remastered");
        assertEquals(genresBefore, queryIntList("SELECT genre_id FROM movie_genres WHERE movie_id = ? ORDER BY genre_id", cyber.getId()));

        // (c) Toggle deactivate / reactivate
        scrollTableTo("#adminMoviesTable", m -> ((Movie) m).getId() == cyber.getId());
        waitUntil(() -> lookup("#toggleMovieBtn-" + cyber.getId()) != null, 6_000, "toggleMovieBtn visible");
        clickById("#toggleMovieBtn-" + cyber.getId());
        clickAlertButton("Ngừng chiếu", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM movies WHERE id = ?", cyber.getId()).get("is_active"))),
                8_000, "Movie deactivated");
        scrollTableTo("#adminMoviesTable", m -> ((Movie) m).getId() == cyber.getId());
        waitUntil(() -> lookup("#toggleMovieBtn-" + cyber.getId()) != null, 6_000, "toggleMovieBtn reactivate visible");
        clickById("#toggleMovieBtn-" + cyber.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM movies WHERE id = ?", cyber.getId()).get("is_active"))),
                8_000, "Movie reactivated");
    }

    @Test
    @Order(2)
    void testEditGenreForm() throws Exception {
        Genre genre = AppServices.CATALOG.listGenres(true).get(0);
        Map<String, Object> before = queryRow("SELECT * FROM genres WHERE id = ?", genre.getId());

        clickById("#nav-Thể loại");
        waitUntil(() -> lookup("#adminGenresTable") != null && !((TableView<?>) lookup("#adminGenresTable")).getItems().isEmpty(),
                8_000, "AdminGenres loaded");
        scrollTableTo("#adminGenresTable", g -> ((Genre) g).getId() == genre.getId());
        waitUntil(() -> lookup("#editGenreBtn-" + genre.getId()) != null, 6_000, "editGenreBtn visible");

        // (a) Save unchanged
        clickById("#editGenreBtn-" + genre.getId());
        Stage d1 = waitForModal("Sửa thể loại", 8_000);
        saveShot("02-genre-edit-dialog", d1);
        clickInWin(d1, "#genreSaveBtn");
        waitUntil(() -> !d1.isShowing(), 8_000, "Genre dialog closed");
        waitForReload(250);
        assertEquals(before, queryRow("SELECT * FROM genres WHERE id = ?", genre.getId()), "Genre unchanged after Save");

        // (b) Change ONLY description
        scrollTableTo("#adminGenresTable", g -> ((Genre) g).getId() == genre.getId());
        waitUntil(() -> lookup("#editGenreBtn-" + genre.getId()) != null, 6_000, "editGenreBtn visible again");
        clickById("#editGenreBtn-" + genre.getId());
        Stage d2 = waitForModal("Sửa thể loại", 8_000);
        setText(lookupInWin(d2, "#genreDescArea"), "Mô tả thể loại đã sửa");
        clickInWin(d2, "#genreSaveBtn");
        waitUntil(() -> !d2.isShowing(), 8_000, "Genre dialog 2 closed");
        waitUntil(() -> "Mô tả thể loại đã sửa".equals(queryRow("SELECT description FROM genres WHERE id = ?", genre.getId()).get("description")),
                8_000, "Genre desc updated");
        assertOnlyChanged(before, queryRow("SELECT * FROM genres WHERE id = ?", genre.getId()), "description", "Mô tả thể loại đã sửa");

        // (c) Toggle deactivate / reactivate
        scrollTableTo("#adminGenresTable", g -> ((Genre) g).getId() == genre.getId());
        clickById("#toggleGenreBtn-" + genre.getId());
        clickAlertButton("Ngừng", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM genres WHERE id = ?", genre.getId()).get("is_active"))),
                8_000, "Genre deactivated");
        scrollTableTo("#adminGenresTable", g -> ((Genre) g).getId() == genre.getId());
        clickById("#toggleGenreBtn-" + genre.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM genres WHERE id = ?", genre.getId()).get("is_active"))),
                8_000, "Genre reactivated");
    }

    @Test
    @Order(3)
    void testEditPromotionFormIncludingDecimal() throws Exception {
        Promotion dec = new Promotion();
        dec.setCode("DEC125");
        dec.setDiscountPercentage(new BigDecimal("12.50"));
        dec.setExpiryDate(LocalDate.now().plusDays(15));
        dec.setActive(true);
        int decId = AppServices.CATALOG.savePromotion(admin, dec);
        Map<String, Object> beforeDec = queryRow("SELECT * FROM promotions WHERE id = ?", decId);

        int giam10Id = ((Number) queryRow("SELECT id FROM promotions WHERE code = 'GIAM10'").get("id")).intValue();
        Map<String, Object> beforeGiam10 = queryRow("SELECT * FROM promotions WHERE id = ?", giam10Id);

        clickById("#nav-Khuyến mãi");
        waitUntil(() -> lookup("#adminPromosTable") != null && !((TableView<?>) lookup("#adminPromosTable")).getItems().isEmpty(),
                8_000, "AdminPromotions loaded");

        // (a1) GIAM10 save unchanged -> stays 10.00 (not 1000)
        scrollTableTo("#adminPromosTable", p -> ((Promotion) p).getId() == giam10Id);
        waitUntil(() -> lookup("#editPromoBtn-" + giam10Id) != null, 6_000, "editPromoBtn GIAM10 visible");
        clickById("#editPromoBtn-" + giam10Id);
        Stage d0 = waitForModal("Sửa mã khuyến mãi", 8_000);
        assertEquals("10", ((TextField) lookupInWin(d0, "#promoPctField")).getText());
        clickInWin(d0, "#promoSaveBtn");
        waitUntil(() -> !d0.isShowing(), 8_000, "GIAM10 dialog closed");
        waitForReload(250);
        assertEquals(beforeGiam10, queryRow("SELECT * FROM promotions WHERE id = ?", giam10Id));

        // (a2) DEC125 save unchanged -> stays 12.50 (NOT 1250!)
        scrollTableTo("#adminPromosTable", p -> ((Promotion) p).getId() == decId);
        waitUntil(() -> lookup("#editPromoBtn-" + decId) != null, 6_000, "editPromoBtn DEC125 visible");
        clickById("#editPromoBtn-" + decId);
        Stage d1 = waitForModal("Sửa mã khuyến mãi", 8_000);
        assertEquals("12.5", ((TextField) lookupInWin(d1, "#promoPctField")).getText());
        saveShot("03-promo-decimal-dialog", d1);
        clickInWin(d1, "#promoSaveBtn");
        waitUntil(() -> !d1.isShowing(), 8_000, "DEC125 dialog closed");
        waitForReload(250);
        assertEquals(beforeDec, queryRow("SELECT * FROM promotions WHERE id = ?", decId),
                "Decimal discount 12.50 must NOT be multiplied by 100!");

        // (b) Change ONLY discount_percentage to 15.5
        scrollTableTo("#adminPromosTable", p -> ((Promotion) p).getId() == decId);
        clickById("#editPromoBtn-" + decId);
        Stage d2 = waitForModal("Sửa mã khuyến mãi", 8_000);
        setText(lookupInWin(d2, "#promoPctField"), "15.5");
        clickInWin(d2, "#promoSaveBtn");
        waitUntil(() -> !d2.isShowing(), 8_000, "DEC125 dialog 2 closed");
        waitUntil(() -> new BigDecimal("15.50").compareTo((BigDecimal) queryRow("SELECT discount_percentage FROM promotions WHERE id = ?", decId).get("discount_percentage")) == 0,
                8_000, "DEC125 updated to 15.50");
        assertOnlyChanged(beforeDec, queryRow("SELECT * FROM promotions WHERE id = ?", decId), "discount_percentage", new BigDecimal("15.50"));

        // (c) Toggle off / on
        scrollTableTo("#adminPromosTable", p -> ((Promotion) p).getId() == decId);
        clickById("#togglePromoBtn-" + decId);
        clickAlertButton("Tắt mã", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM promotions WHERE id = ?", decId).get("is_active"))),
                8_000, "Promo turned off");
        scrollTableTo("#adminPromosTable", p -> ((Promotion) p).getId() == decId);
        clickById("#togglePromoBtn-" + decId);
        clickAlertButton("Bật mã", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM promotions WHERE id = ?", decId).get("is_active"))),
                8_000, "Promo turned on");
    }

    @Test
    @Order(4)
    void testEditStaffForm() throws Exception {
        Staff s = AppServices.CATALOG.listStaff(admin, "staff1").get(0);
        Map<String, Object> before = queryRow("SELECT * FROM staff WHERE id = ?", s.getId());

        clickById("#nav-Nhân viên");
        waitUntil(() -> lookup("#adminStaffTable") != null && !((TableView<?>) lookup("#adminStaffTable")).getItems().isEmpty(),
                8_000, "AdminStaff loaded");
        scrollTableTo("#adminStaffTable", x -> ((Staff) x).getId() == s.getId());
        waitUntil(() -> lookup("#editStaffBtn-" + s.getId()) != null, 6_000, "editStaffBtn visible");

        // (a) Save unchanged
        clickById("#editStaffBtn-" + s.getId());
        Stage d1 = waitForModal("Sửa hồ sơ nhân viên", 8_000);
        saveShot("04-staff-edit-dialog", d1);
        clickInWin(d1, "#staffSaveBtn");
        waitUntil(() -> !d1.isShowing(), 8_000, "Staff dialog closed");
        waitForReload(250);
        assertEquals(before, queryRow("SELECT * FROM staff WHERE id = ?", s.getId()), "Staff unchanged after Save");

        // (b) Change ONLY phone
        scrollTableTo("#adminStaffTable", x -> ((Staff) x).getId() == s.getId());
        clickById("#editStaffBtn-" + s.getId());
        Stage d2 = waitForModal("Sửa hồ sơ nhân viên", 8_000);
        setText(lookupInWin(d2, "#staffPhoneField"), "0999888777");
        clickInWin(d2, "#staffSaveBtn");
        waitUntil(() -> !d2.isShowing(), 8_000, "Staff dialog 2 closed");
        waitUntil(() -> "0999888777".equals(queryRow("SELECT phone FROM staff WHERE id = ?", s.getId()).get("phone")),
                8_000, "Staff phone updated");
        assertOnlyChanged(before, queryRow("SELECT * FROM staff WHERE id = ?", s.getId()), "phone", "0999888777");

        // (c) Toggle deactivate/reactivate -> cascades to users.is_active
        scrollTableTo("#adminStaffTable", x -> ((Staff) x).getId() == s.getId());
        clickById("#toggleStaffBtn-" + s.getId());
        clickAlertButton("Ngừng", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM staff WHERE id = ?", s.getId()).get("is_active")))
                && Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM users WHERE id = ?", s.getUserId()).get("is_active"))),
                8_000, "Staff and linked user deactivated");
        scrollTableTo("#adminStaffTable", x -> ((Staff) x).getId() == s.getId());
        clickById("#toggleStaffBtn-" + s.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM staff WHERE id = ?", s.getId()).get("is_active")))
                && Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM users WHERE id = ?", s.getUserId()).get("is_active"))),
                8_000, "Staff and linked user reactivated");
    }

    @Test
    @Order(5)
    void testEditCityCinemaTheaterForms() throws Exception {
        clickById("#nav-Rạp & phòng");
        waitUntil(() -> lookup("#adminCinemasTabPane") != null, 8_000, "AdminCinemas loaded");

        // --- CITY ---
        City city = AppServices.CATALOG.listCities(true).stream().filter(c -> "Hà Nội".equals(c.getName())).findFirst().orElseThrow();
        Map<String, Object> cityBefore = queryRow("SELECT * FROM cities WHERE id = ?", city.getId());
        waitUntil(() -> lookup("#cityEditBtn-" + city.getId()) != null, 8_000, "cityEditBtn visible");
        clickById("#cityEditBtn-" + city.getId());
        Stage cd1 = waitForModal("Sửa thành phố", 8_000);
        clickInWin(cd1, "#citySaveBtn");
        waitUntil(() -> !cd1.isShowing(), 8_000, "City dialog closed");
        waitForReload(250);
        assertEquals(cityBefore, queryRow("SELECT * FROM cities WHERE id = ?", city.getId()));

        clickById("#cityEditBtn-" + city.getId());
        Stage cd2 = waitForModal("Sửa thành phố", 8_000);
        setText(lookupInWin(cd2, "#cityNameField"), "Hà Nội (Thủ đô)");
        clickInWin(cd2, "#citySaveBtn");
        waitUntil(() -> !cd2.isShowing(), 8_000, "City dialog 2 closed");
        waitUntil(() -> "Hà Nội (Thủ đô)".equals(queryRow("SELECT name FROM cities WHERE id = ?", city.getId()).get("name")),
                8_000, "City name updated");
        assertOnlyChanged(cityBefore, queryRow("SELECT * FROM cities WHERE id = ?", city.getId()), "name", "Hà Nội (Thủ đô)");

        clickById("#cityToggleBtn-" + city.getId());
        clickAlertButton("Ngừng", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM cities WHERE id = ?", city.getId()).get("is_active"))), 8_000, "City deactivated");
        clickById("#cityToggleBtn-" + city.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM cities WHERE id = ?", city.getId()).get("is_active"))), 8_000, "City reactivated");

        // --- CINEMA ---
        selectTab("#adminCinemasTabPane", "Rạp chiếu");
        Cinema cin = AppServices.CATALOG.listCinemas(true).stream().filter(c -> "Cinema Westlake".equals(c.getName())).findFirst().orElseThrow();
        Map<String, Object> cinBefore = queryRow("SELECT * FROM cinemas WHERE id = ?", cin.getId());
        waitUntil(() -> lookup("#cinemaEditBtn-" + cin.getId()) != null, 8_000, "cinemaEditBtn visible");
        clickById("#cinemaEditBtn-" + cin.getId());
        Stage cid1 = waitForModal("Sửa rạp chiếu", 8_000);
        saveShot("05-cinema-edit-dialog", cid1);
        clickInWin(cid1, "#cinemaSaveBtn");
        waitUntil(() -> !cid1.isShowing(), 8_000, "Cinema dialog closed");
        waitForReload(250);
        assertEquals(cinBefore, queryRow("SELECT * FROM cinemas WHERE id = ?", cin.getId()));

        clickById("#cinemaEditBtn-" + cin.getId());
        Stage cid2 = waitForModal("Sửa rạp chiếu", 8_000);
        setText(lookupInWin(cid2, "#cinemaAddrField"), "99 Xuân Diệu, Tây Hồ");
        clickInWin(cid2, "#cinemaSaveBtn");
        waitUntil(() -> !cid2.isShowing(), 8_000, "Cinema dialog 2 closed");
        waitUntil(() -> "99 Xuân Diệu, Tây Hồ".equals(queryRow("SELECT address FROM cinemas WHERE id = ?", cin.getId()).get("address")),
                8_000, "Cinema address updated");
        assertOnlyChanged(cinBefore, queryRow("SELECT * FROM cinemas WHERE id = ?", cin.getId()), "address", "99 Xuân Diệu, Tây Hồ");

        clickById("#cinemaToggleBtn-" + cin.getId());
        clickAlertButton("Ngừng", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM cinemas WHERE id = ?", cin.getId()).get("is_active"))), 8_000, "Cinema deactivated");
        clickById("#cinemaToggleBtn-" + cin.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM cinemas WHERE id = ?", cin.getId()).get("is_active"))), 8_000, "Cinema reactivated");

        // --- THEATER ---
        selectTab("#adminCinemasTabPane", "Phòng chiếu");
        Theater th = AppServices.CATALOG.listTheaters(null, true).stream().filter(t -> t.getName().contains("Screen 04")).findFirst().orElseThrow();
        Map<String, Object> thBefore = queryRow("SELECT * FROM theaters WHERE id = ?", th.getId());
        waitUntil(() -> lookup("#theaterEditBtn-" + th.getId()) != null, 8_000, "theaterEditBtn visible");
        clickById("#theaterEditBtn-" + th.getId());
        Stage td1 = waitForModal("Sửa phòng chiếu", 8_000);
        saveShot("06-theater-edit-dialog", td1);
        clickInWin(td1, "#theaterSaveBtn");
        waitUntil(() -> !td1.isShowing(), 8_000, "Theater dialog closed");
        waitForReload(250);
        assertEquals(thBefore, queryRow("SELECT * FROM theaters WHERE id = ?", th.getId()));
        // Confirm VIP seat surcharge still 25000.00 (not * 100)
        BigDecimal vipMod = (BigDecimal) queryRow("""
                SELECT ss.price_modifier FROM showtime_seats ss
                JOIN seats s ON s.id = ss.seat_id
                WHERE s.theater_id = ? AND s.seat_type = 'VIP' LIMIT 1
                """, th.getId()).get("price_modifier");
        assertEquals(0, new BigDecimal("25000.00").compareTo(vipMod));

        clickById("#theaterEditBtn-" + th.getId());
        Stage td2 = waitForModal("Sửa phòng chiếu", 8_000);
        setText(lookupInWin(td2, "#theaterNameField"), "Screen 04 Dolby Atmos");
        clickInWin(td2, "#theaterSaveBtn");
        waitUntil(() -> !td2.isShowing(), 8_000, "Theater dialog 2 closed");
        waitUntil(() -> "Screen 04 Dolby Atmos".equals(queryRow("SELECT name FROM theaters WHERE id = ?", th.getId()).get("name")),
                8_000, "Theater name updated");
        assertOnlyChanged(thBefore, queryRow("SELECT * FROM theaters WHERE id = ?", th.getId()), "name", "Screen 04 Dolby Atmos");

        clickById("#theaterToggleBtn-" + th.getId());
        clickAlertButton("Ngừng", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM theaters WHERE id = ?", th.getId()).get("is_active"))), 8_000, "Theater deactivated");
        clickById("#theaterToggleBtn-" + th.getId());
        clickAlertButton("Kích hoạt", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM theaters WHERE id = ?", th.getId()).get("is_active"))), 8_000, "Theater reactivated");
    }

    @Test
    @Order(6)
    void testEditShowtimeFormAndDeleteVsDeactivate() throws Exception {
        Movie cyber = AppServices.MOVIE.searchMovies("Cyber Horizon 2099", null, null, null, false).get(0);
        Showtime demo = AppServices.SHOWTIME.findShowtimes(cyber.getId(), null, null, LocalDate.now().plusDays(1), true, false).stream()
                .filter(s -> s.getStartTime().getHour() == 19 && "Cinema Central".equals(s.getCinemaName()))
                .findFirst().orElseThrow();
        Map<String, Object> before = queryRow("SELECT * FROM showtimes WHERE id = ?", demo.getId());
        int bookedShowtimeId = ((Number) queryRow("""
                SELECT ss.showtime_id FROM bookings b
                JOIN tickets t ON t.booking_id = b.id
                JOIN showtime_seats ss ON ss.id = t.showtime_seat_id
                WHERE b.booking_code = 'BK-DEMO-CHECKIN' LIMIT 1
                """).get("showtime_id")).intValue();

        clickById("#nav-Suất chiếu");
        waitUntil(() -> lookup("#adminShowtimesTable") != null && !((TableView<?>) lookup("#adminShowtimesTable")).getItems().isEmpty(),
                10_000, "AdminShowtimes loaded");

        // (a) Save unchanged -> base_price stays 100000.00 (not * 100)
        scrollTableTo("#adminShowtimesTable", s -> ((Showtime) s).getId() == demo.getId());
        waitUntil(() -> lookup("#editShowtimeBtn-" + demo.getId()) != null, 6_000, "editShowtimeBtn visible");
        clickById("#editShowtimeBtn-" + demo.getId());
        Stage d1 = waitForModal("Sửa suất chiếu", 8_000);
        assertEquals("100000", ((TextField) lookupInWin(d1, "#showtimePriceField")).getText());
        saveShot("07-showtime-edit-dialog", d1);
        clickInWin(d1, "#showtimeSaveBtn");
        waitUntil(() -> !d1.isShowing(), 8_000, "Showtime dialog closed");
        waitForReload(250);
        assertEquals(before, queryRow("SELECT * FROM showtimes WHERE id = ?", demo.getId()));

        // (b) Change ONLY base_price -> 105000.00
        scrollTableTo("#adminShowtimesTable", s -> ((Showtime) s).getId() == demo.getId());
        clickById("#editShowtimeBtn-" + demo.getId());
        Stage d2 = waitForModal("Sửa suất chiếu", 8_000);
        setText(lookupInWin(d2, "#showtimePriceField"), "105000");
        clickInWin(d2, "#showtimeSaveBtn");
        waitUntil(() -> !d2.isShowing(), 8_000, "Showtime dialog 2 closed");
        waitUntil(() -> new BigDecimal("105000.00").compareTo((BigDecimal) queryRow("SELECT base_price FROM showtimes WHERE id = ?", demo.getId()).get("base_price")) == 0,
                8_000, "Showtime price updated");
        assertOnlyChanged(before, queryRow("SELECT * FROM showtimes WHERE id = ?", demo.getId()), "base_price", new BigDecimal("105000.00"));

        // (c1) Hard delete unbooked showtime
        scrollTableTo("#adminShowtimesTable", s -> ((Showtime) s).getId() == demo.getId());
        clickById("#delShowtimeBtn-" + demo.getId());
        clickAlertButton("Đồng ý", 8_000);
        waitUntil(() -> queryInt("SELECT COUNT(*) FROM showtimes WHERE id = ?", demo.getId()) == 0,
                8_000, "Unbooked showtime hard-deleted");

        // (c2) Soft deactivate booked showtime
        scrollTableTo("#adminShowtimesTable", s -> ((Showtime) s).getId() == bookedShowtimeId);
        waitUntil(() -> lookup("#delShowtimeBtn-" + bookedShowtimeId) != null, 6_000, "booked delShowtimeBtn visible");
        clickById("#delShowtimeBtn-" + bookedShowtimeId);
        clickAlertButton("Đồng ý", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM showtimes WHERE id = ?", bookedShowtimeId).get("is_active"))),
                8_000, "Booked showtime deactivated");
        assertEquals(1, queryInt("SELECT COUNT(*) FROM showtimes WHERE id = ?", bookedShowtimeId));
    }

    @Test
    @Order(7)
    void testEditFoodAndFoodItemForms() throws Exception {
        FoodItem popM = AppServices.CATALOG.listFoodItems(false).stream()
                .filter(f -> f.getFoodName() != null && f.getFoodName().contains("Bắp rang") && "M".equals(f.getSize()))
                .findFirst().orElseThrow();
        Food popFood = AppServices.CATALOG.listFoods(true).stream()
                .filter(f -> "Bắp rang".equals(f.getName())).findFirst().orElseThrow();

        Map<String, Object> itemBefore = queryRow("SELECT * FROM food_items WHERE id = ?", popM.getId());
        Map<String, Object> foodBefore = queryRow("SELECT * FROM food WHERE id = ?", popFood.getId());

        clickById("#nav-Bắp nước");
        waitUntil(() -> lookup("#adminFoodItemTable") != null && !((TableView<?>) lookup("#adminFoodItemTable")).getItems().isEmpty(),
                8_000, "AdminFood loaded");

        // --- TAB 1: FoodItem ---
        scrollTableTo("#adminFoodItemTable", fi -> ((FoodItem) fi).getId() == popM.getId());
        waitUntil(() -> lookup("#editFoodItemBtn-" + popM.getId()) != null, 6_000, "editFoodItemBtn visible");
        clickById("#editFoodItemBtn-" + popM.getId());
        Stage id1 = waitForModal("Sửa size / giá & tồn kho", 8_000);
        assertEquals("50000", ((TextField) lookupInWin(id1, "#foodItemPriceField")).getText());
        saveShot("08-food-item-edit-dialog", id1);
        clickInWin(id1, "#foodItemSaveBtn");
        waitUntil(() -> !id1.isShowing(), 8_000, "FoodItem dialog closed");
        waitForReload(250);
        assertEquals(itemBefore, queryRow("SELECT * FROM food_items WHERE id = ?", popM.getId()));

        scrollTableTo("#adminFoodItemTable", fi -> ((FoodItem) fi).getId() == popM.getId());
        clickById("#editFoodItemBtn-" + popM.getId());
        Stage id2 = waitForModal("Sửa size / giá & tồn kho", 8_000);
        setText(lookupInWin(id2, "#foodItemPriceField"), "55000");
        clickInWin(id2, "#foodItemSaveBtn");
        waitUntil(() -> !id2.isShowing(), 8_000, "FoodItem dialog 2 closed");
        waitUntil(() -> new BigDecimal("55000.00").compareTo((BigDecimal) queryRow("SELECT price FROM food_items WHERE id = ?", popM.getId()).get("price")) == 0,
                8_000, "FoodItem price updated");
        assertOnlyChanged(itemBefore, queryRow("SELECT * FROM food_items WHERE id = ?", popM.getId()), "price", new BigDecimal("55000.00"));

        scrollTableTo("#adminFoodItemTable", fi -> ((FoodItem) fi).getId() == popM.getId());
        clickById("#toggleFoodItemBtn-" + popM.getId());
        clickAlertButton("Ngừng bán", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM food_items WHERE id = ?", popM.getId()).get("is_active"))), 8_000, "FoodItem deactivated");
        scrollTableTo("#adminFoodItemTable", fi -> ((FoodItem) fi).getId() == popM.getId());
        clickById("#toggleFoodItemBtn-" + popM.getId());
        clickAlertButton("Mở bán", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM food_items WHERE id = ?", popM.getId()).get("is_active"))), 8_000, "FoodItem reactivated");

        // --- TAB 2: Food ---
        selectTab("#adminFoodTabs", "Danh mục món");
        waitUntil(() -> lookup("#editFoodBtn-" + popFood.getId()) != null, 8_000, "editFoodBtn visible");
        clickById("#editFoodBtn-" + popFood.getId());
        Stage fd1 = waitForModal("Sửa thông tin món", 8_000);
        saveShot("09-food-edit-dialog", fd1);
        clickInWin(fd1, "#foodSaveBtn");
        waitUntil(() -> !fd1.isShowing(), 8_000, "Food dialog closed");
        waitForReload(250);
        assertEquals(foodBefore, queryRow("SELECT * FROM food WHERE id = ?", popFood.getId()));

        clickById("#editFoodBtn-" + popFood.getId());
        Stage fd2 = waitForModal("Sửa thông tin món", 8_000);
        setText(lookupInWin(fd2, "#foodDescArea"), "Bắp rang bơ kiểu mới");
        clickInWin(fd2, "#foodSaveBtn");
        waitUntil(() -> !fd2.isShowing(), 8_000, "Food dialog 2 closed");
        waitUntil(() -> "Bắp rang bơ kiểu mới".equals(queryRow("SELECT description FROM food WHERE id = ?", popFood.getId()).get("description")),
                8_000, "Food desc updated");
        assertOnlyChanged(foodBefore, queryRow("SELECT * FROM food WHERE id = ?", popFood.getId()), "description", "Bắp rang bơ kiểu mới");

        clickById("#toggleFoodBtn-" + popFood.getId());
        clickAlertButton("Ngừng bán", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_available FROM food WHERE id = ?", popFood.getId()).get("is_available"))), 8_000, "Food deactivated");
        clickById("#toggleFoodBtn-" + popFood.getId());
        clickAlertButton("Mở bán", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_available FROM food WHERE id = ?", popFood.getId()).get("is_available"))), 8_000, "Food reactivated");
    }

    @Test
    @Order(8)
    void testEditUserForms() throws Exception {
        Map<String, Object> before = queryRow("SELECT * FROM users WHERE username = 'customer2'");
        clickById("#nav-Người dùng");
        waitUntil(() -> lookup("#userRoleBtn-customer2") != null, 8_000, "AdminUsers loaded");

        // (a) Role dialog save unchanged
        clickById("#userRoleBtn-customer2");
        Stage rd1 = waitForModal("Đổi vai trò — customer2", 8_000);
        saveShot("10-user-role-dialog", rd1);
        clickInWin(rd1, "#userRoleSaveBtn");
        waitUntil(() -> !rd1.isShowing(), 8_000, "Role dialog closed");
        waitForReload(250);
        assertEquals(before, queryRow("SELECT * FROM users WHERE username = 'customer2'"));

        // (b1) Change ONLY role -> CUSTOMER
        clickById("#userRoleBtn-customer2");
        Stage rd2 = waitForModal("Đổi vai trò — customer2", 8_000);
        Platform.runLater(() -> {
            @SuppressWarnings("unchecked")
            ComboBox<UserRole> cb = lookupInWin(rd2, "#userRoleCombo");
            cb.setValue(UserRole.CUSTOMER);
            cb.fireEvent(new ActionEvent());
        });
        WaitForAsyncUtils.waitForFxEvents();
        clickInWin(rd2, "#userRoleSaveBtn");
        waitUntil(() -> !rd2.isShowing(), 8_000, "Role dialog 2 closed");
        waitUntil(() -> "CUSTOMER".equals(queryRow("SELECT role FROM users WHERE username = 'customer2'").get("role")),
                8_000, "customer2 role updated");
        assertOnlyChanged(before, queryRow("SELECT * FROM users WHERE username = 'customer2'"), "role", "CUSTOMER");

        // (b2) Reset password -> ONLY password_hash changes
        Map<String, Object> beforePw = queryRow("SELECT * FROM users WHERE username = 'customer2'");
        clickById("#userPwBtn-customer2");
        Stage pwd = waitForModal("Đặt lại mật khẩu — customer2", 8_000);
        setText(lookupInWin(pwd, "#userPw1Field"), "ResetPass99");
        setText(lookupInWin(pwd, "#userPw2Field"), "ResetPass99");
        clickInWin(pwd, "#userPwSaveBtn");
        waitUntil(() -> !pwd.isShowing(), 8_000, "Reset pw dialog closed");
        waitUntil(() -> !Objects.equals(beforePw.get("password_hash"),
                queryRow("SELECT password_hash FROM users WHERE username = 'customer2'").get("password_hash")),
                8_000, "customer2 password hash updated");
        Map<String, Object> afterPw = queryRow("SELECT * FROM users WHERE username = 'customer2'");
        assertEquals(beforePw.size(), afterPw.size());
        for (String col : beforePw.keySet()) {
            if (!"password_hash".equals(col)) {
                assertEquals(beforePw.get(col), afterPw.get(col), "Column " + col + " must not change on reset password");
            }
        }
        assertEquals("customer2", AppServices.AUTH.login("customer2", "ResetPass99").getUsername());

        // (c) Lock / Unlock
        clickById("#userLockBtn-customer2");
        clickAlertButton("Khóa", 8_000);
        waitUntil(() -> Boolean.FALSE.equals(asBool(queryRow("SELECT is_active FROM users WHERE username = 'customer2'").get("is_active"))), 8_000, "User locked");
        clickById("#userLockBtn-customer2");
        clickAlertButton("Mở khóa", 8_000);
        waitUntil(() -> Boolean.TRUE.equals(asBool(queryRow("SELECT is_active FROM users WHERE username = 'customer2'").get("is_active"))), 8_000, "User unlocked");
    }

    private void assertOnlyChanged(Map<String, Object> before, Map<String, Object> after, String changedCol, Object expectedVal) {
        assertEquals(before.keySet(), after.keySet());
        for (String col : before.keySet()) {
            if (changedCol.equals(col)) {
                Object actual = after.get(col);
                if (expectedVal instanceof BigDecimal eb && actual instanceof BigDecimal ab) {
                    assertEquals(0, eb.compareTo(ab), "Expected " + col + "=" + eb + " got " + ab);
                } else {
                    assertEquals(expectedVal, actual, "Unexpected value for " + col);
                }
            } else {
                assertEquals(before.get(col), after.get(col), "Column '" + col + "' changed unexpectedly!");
            }
        }
    }

    private Boolean asBool(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.intValue() != 0;
        return null;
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

    private void clickInWin(Window win, String selector) {
        Platform.runLater(() -> {
            Node n = lookupInWin(win, selector);
            if (n instanceof Button b) b.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void selectTab(String tpSel, String title) {
        Platform.runLater(() -> {
            TabPane tp = lookup(tpSel);
            for (Tab tab : tp.getTabs()) {
                if (title.equals(tab.getText())) {
                    tp.getSelectionModel().select(tab);
                    break;
                }
            }
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @SuppressWarnings("unchecked")
    private <T> void scrollTableTo(String tableSel, Predicate<Object> pred) {
        Platform.runLater(() -> {
            TableView<T> tv = lookup(tableSel);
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
        fail("Không tìm thấy nút xác nhận: " + text);
    }

    private Stage waitForModal(String title, long timeoutMs) throws Exception {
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
    private <T extends Node> T lookup(String selector) {
        if (primaryStage == null || primaryStage.getScene() == null || primaryStage.getScene().getRoot() == null) return null;
        return (T) findById(primaryStage.getScene().getRoot(), selector.startsWith("#") ? selector.substring(1) : selector);
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T lookupInWin(Window win, String selector) {
        if (win == null || win.getScene() == null || win.getScene().getRoot() == null) return null;
        return (T) findById(win.getScene().getRoot(), selector.startsWith("#") ? selector.substring(1) : selector);
    }

    private Node findById(Node node, String id) {
        if (node == null || id == null) return null;
        if (id.equals(node.getId())) return node;
        if (node instanceof ScrollPane sp && sp.getContent() != null) {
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

    private void setText(Node node, String value) {
        assertNotNull(node);
        Platform.runLater(() -> {
            if (node instanceof TextField tf) tf.setText(value);
            else if (node instanceof TextArea ta) ta.setText(value);
        });
        WaitForAsyncUtils.waitForFxEvents();
    }

    @FunctionalInterface
    private interface ThrowingBool {
        boolean getAsBoolean() throws Exception;
    }

    private void waitUntil(ThrowingBool cond, long timeoutMs, String desc) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            WaitForAsyncUtils.waitForFxEvents();
            if (cond.getAsBoolean()) return;
            Thread.sleep(90);
        }
        fail("Timeout chờ điều kiện: " + desc);
    }

    private void waitForReload(long ms) throws Exception {
        Thread.sleep(ms);
        WaitForAsyncUtils.waitForFxEvents();
    }

    private void saveShot(String name, Window win) throws Exception {
        WaitForAsyncUtils.waitForFxEvents();
        Thread.sleep(120);
        Files.createDirectories(REPORT_DIR);
        File out = REPORT_DIR.resolve(name + ".png").toFile();
        AtomicReference<WritableImage> snap = new AtomicReference<>();
        Platform.runLater(() -> snap.set(win.getScene().snapshot(null)));
        WaitForAsyncUtils.waitForFxEvents();
        if (snap.get() != null) ImageIO.write(SwingFXUtils.fromFXImage(snap.get(), null), "png", out);
    }

    private Map<String, Object> queryRow(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "Query returned no row: " + sql);
                ResultSetMetaData md = rs.getMetaData();
                Map<String, Object> map = new LinkedHashMap<>();
                for (int c = 1; c <= md.getColumnCount(); c++) {
                    map.put(md.getColumnLabel(c), rs.getObject(c));
                }
                return map;
            }
        }
    }

    private int queryInt(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private List<Integer> queryIntList(String sql, Object... params) throws Exception {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
                while (rs.next()) list.add(rs.getInt(1));
                return list;
            }
        }
    }
}
