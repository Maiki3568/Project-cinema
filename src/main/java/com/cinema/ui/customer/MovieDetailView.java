package com.cinema.ui.customer;

import com.cinema.app.AppServices;
import com.cinema.model.Cinema;
import com.cinema.model.Movie;
import com.cinema.model.Review;
import com.cinema.model.Showtime;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import com.cinema.util.PosterLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;

/** Movie detail view: info, ratings, visible reviews, and Date -> Cinema -> Showtimes selector. */
public class MovieDetailView {
    private final ScrollPane root;
    private final User user;
    private final int movieId;
    private final BiConsumer<String, Node> navigateSubView;
    private final Runnable onBack;

    private final VBox container = new VBox(20);
    private final DatePicker datePicker = new DatePicker(LocalDate.now());
    private final ComboBox<Cinema> cinemaPicker = new ComboBox<>();
    private final VBox showtimesHost = new VBox(10);
    private final VBox reviewsHost = new VBox(10);

    public MovieDetailView(User user, int movieId, BiConsumer<String, Node> navigateSubView, Runnable onBack) {
        this.user = user;
        this.movieId = movieId;
        this.navigateSubView = navigateSubView;
        this.onBack = onBack;

        container.setPadding(new Insets(20, 24, 32, 24));
        container.getChildren().setAll(UiHelper.loadingState("Đang tải thông tin phim..."));
        root = new ScrollPane(container);
        root.setFitToWidth(true);

        loadAll();
    }

    private void loadAll() {
        AsyncTask.run(() -> {
            Movie m = AppServices.MOVIE.getMovieDetail(movieId);
            List<Cinema> cinemas = AppServices.CATALOG.listCinemas(false);
            List<Review> reviews = AppServices.REVIEW.getVisibleReviewsForMovie(movieId);
            return new Object[]{m, cinemas, reviews};
        }, data -> {
            Movie m = (Movie) data[0];
            @SuppressWarnings("unchecked") List<Cinema> cinemas = (List<Cinema>) data[1];
            @SuppressWarnings("unchecked") List<Review> reviews = (List<Review>) data[2];
            if (m == null) {
                container.getChildren().setAll(UiHelper.emptyState(FontAwesomeSolid.FILM, "Không tìm thấy phim", ""));
                return;
            }
            render(m, cinemas, reviews);
        }, ex -> {
            container.getChildren().setAll(UiHelper.emptyState(FontAwesomeSolid.EXCLAMATION_TRIANGLE, "Lỗi tải phim", ex.getMessage()));
            UiHelper.showError("Lỗi", ex);
        });
    }

    private void render(Movie m, List<Cinema> cinemas, List<Review> reviews) {
        container.getChildren().clear();

        Button backBtn = UiHelper.secondaryBtn("Quay lại danh sách phim", FontAwesomeSolid.ARROW_LEFT);
        backBtn.setOnAction(e -> onBack.run());

        // Hero card
        HBox hero = new HBox(24);
        hero.getStyleClass().add("card");
        hero.setAlignment(Pos.TOP_LEFT);

        ImageView iv = new ImageView(PosterLoader.load(m.getPosterUrl(), 230, 340));
        iv.setFitWidth(230);
        iv.setFitHeight(340);
        Rectangle clip = new Rectangle(230, 340);
        clip.setArcWidth(14);
        clip.setArcHeight(14);
        iv.setClip(clip);

        VBox info = new VBox(10);
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox titleRow = new HBox(10);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label t = new Label(m.getTitle());
        t.setStyle("-fx-font-size: 28px; -fx-font-weight: 800;");
        titleRow.getChildren().addAll(t, UiHelper.ratingBadge(m.getRating()));

        Label meta = new Label("Thời lượng: " + m.getDurationMinutes() + " phút"
                + " • Khởi chiếu: " + FormatUtil.date(m.getReleaseDate())
                + " • Thể loại: " + (m.getGenresDisplay().isBlank() ? "-" : m.getGenresDisplay()));
        meta.getStyleClass().add("muted-text");

        HBox ratingLine = new HBox(6);
        ratingLine.setAlignment(Pos.CENTER_LEFT);
        ratingLine.getChildren().add(UiHelper.icon(FontAwesomeSolid.STAR, 15, Color.web("#f5b342")));
        ratingLine.getChildren().add(new Label(m.getReviewCount() > 0
                ? String.format("%.1f / 5 (%d đánh giá)", m.getAverageRating(), m.getReviewCount())
                : "Chưa có đánh giá"));

        Label desc = new Label(m.getDescription() != null ? m.getDescription() : "");
        desc.setWrapText(true);
        desc.setStyle("-fx-font-size: 14px; -fx-line-spacing: 3;");

        Label ratingDesc = new Label("Phân loại " + m.getRating().getCode() + ": " + m.getRating().getDescription());
        ratingDesc.getStyleClass().add("muted-text");

        info.getChildren().addAll(titleRow, meta, ratingLine, new Separator(), desc, ratingDesc);
        hero.getChildren().addAll(iv, info);

        // Showtime selector card: Date -> Cinema -> Showtimes
        VBox showCard = new VBox(14);
        showCard.getStyleClass().add("card");
        Label sTitle = new Label("Chọn suất chiếu");
        sTitle.getStyleClass().add("section-title");

        cinemaPicker.getItems().clear();
        cinemaPicker.getItems().add(null);
        cinemaPicker.getItems().addAll(cinemas);
        cinemaPicker.setPromptText("Tất cả rạp");
        cinemaPicker.setPrefWidth(230);

        Button todayBtn = UiHelper.secondaryBtn("Hôm nay", null);
        todayBtn.getStyleClass().add("btn-sm");
        todayBtn.setOnAction(e -> datePicker.setValue(LocalDate.now()));
        Button tomorrowBtn = UiHelper.secondaryBtn("Ngày mai", null);
        tomorrowBtn.setId("detailTomorrowBtn");
        tomorrowBtn.getStyleClass().add("btn-sm");
        tomorrowBtn.setOnAction(e -> datePicker.setValue(LocalDate.now().plusDays(1)));
        Button allDatesBtn = UiHelper.secondaryBtn("Tất cả ngày sắp tới", null);
        allDatesBtn.getStyleClass().add("btn-sm");
        allDatesBtn.setOnAction(e -> datePicker.setValue(null));

        datePicker.setOnAction(e -> loadShowtimes());
        cinemaPicker.setOnAction(e -> loadShowtimes());

        HBox filterBar = new HBox(10,
                new Label("Ngày:"), datePicker, todayBtn, tomorrowBtn, allDatesBtn,
                new Label("Rạp:"), cinemaPicker);
        filterBar.setAlignment(Pos.CENTER_LEFT);

        showCard.getChildren().addAll(sTitle, filterBar, showtimesHost);

        // Reviews card
        VBox revCard = new VBox(12);
        revCard.getStyleClass().add("card");
        Label rTitle = new Label("Đánh giá từ khán giả (" + reviews.size() + ")");
        rTitle.getStyleClass().add("section-title");
        renderReviews(reviews);
        revCard.getChildren().addAll(rTitle, reviewsHost);

        container.getChildren().addAll(backBtn, hero, showCard, revCard);
        loadShowtimes();
    }

    private void loadShowtimes() {
        showtimesHost.getChildren().setAll(UiHelper.loadingState("Đang tải suất chiếu..."));
        LocalDate d = datePicker.getValue();
        Cinema c = cinemaPicker.getValue();
        AsyncTask.run(() -> AppServices.SHOWTIME.findShowtimes(
                movieId, c != null ? c.getId() : null, null, d, true, false),
                showtimes -> {
                    showtimesHost.getChildren().clear();
                    if (showtimes.isEmpty()) {
                        showtimesHost.getChildren().add(UiHelper.emptyState(
                                FontAwesomeSolid.CLOCK, "Không có suất chiếu sắp tới",
                                "Vui lòng chọn ngày hoặc rạp khác."));
                        return;
                    }
                    FlowPane fp = new FlowPane(12, 12);
                    for (Showtime st : showtimes) {
                        fp.getChildren().add(createShowtimeChip(st));
                    }
                    showtimesHost.getChildren().add(fp);
                }, ex -> UiHelper.showError("Lỗi tải suất chiếu", ex));
    }

    private VBox createShowtimeChip(Showtime st) {
        VBox chip = new VBox(4);
        chip.setId("showtimeChip-" + st.getId());
        chip.getStyleClass().add("showtime-chip");
        chip.setMinWidth(230);

        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        Label timeLbl = new Label(FormatUtil.time(st.getStartTime()));
        timeLbl.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #e53946;");
        Label dateLbl = new Label(FormatUtil.dateFromDateTime(st.getStartTime()));
        dateLbl.getStyleClass().add("muted-text");
        top.getChildren().addAll(timeLbl, dateLbl);

        Label roomLbl = new Label(st.getCinemaName() + " — " + st.getTheaterName());
        roomLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 12.5px;");
        Label metaLbl = new Label(st.getScreenType().getLabel()
                + " • " + FormatUtil.money(st.getBasePrice())
                + " • Còn " + st.getAvailableSeats() + "/" + st.getTotalSeats() + " ghế");
        metaLbl.getStyleClass().add("muted-text");

        chip.getChildren().addAll(top, roomLbl, metaLbl);
        chip.setOnMouseClicked(e -> navigateSubView.accept(
                "Đặt vé — " + st.getMovieTitle(),
                new BookingFlowView(user, st, () -> navigateSubView.accept(
                        st.getMovieTitle(),
                        new MovieDetailView(user, movieId, navigateSubView, onBack).getRoot())).getRoot()
        ));
        return chip;
    }

    private void renderReviews(List<Review> reviews) {
        reviewsHost.getChildren().clear();
        if (reviews.isEmpty()) {
            Label none = new Label("Chưa có đánh giá nào cho phim này.");
            none.getStyleClass().add("muted-text");
            reviewsHost.getChildren().add(none);
            return;
        }
        for (Review r : reviews) {
            VBox box = new VBox(5);
            box.getStyleClass().add("card-compact");
            HBox head = new HBox(8);
            head.setAlignment(Pos.CENTER_LEFT);
            Label who = new Label(r.getUserDisplayName());
            who.setStyle("-fx-font-weight: 700;");
            Label stars = new Label("★".repeat(r.getRating()) + "☆".repeat(5 - r.getRating()));
            stars.setStyle("-fx-text-fill: #f5b342; -fx-font-size: 14px;");
            Label dt = new Label(FormatUtil.dateTime(r.getCreatedAt()));
            dt.getStyleClass().add("muted-text");
            head.getChildren().addAll(who, stars, dt);

            Label cmt = new Label(r.getComment());
            cmt.setWrapText(true);
            box.getChildren().addAll(head, cmt);
            reviewsHost.getChildren().add(box);
        }
    }

    public Parent getRoot() {
        return root;
    }
}
