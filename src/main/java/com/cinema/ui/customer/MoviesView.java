package com.cinema.ui.customer;

import com.cinema.app.AppServices;
import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.MovieRating;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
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
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;

/** Customer movie catalog with poster grid, search, genre/rating/date filters. */
public class MoviesView {
    private final BorderPane root;
    private final User user;
    private final BiConsumer<String, Node> navigateSubView;

    private final TextField searchField = new TextField();
    private final ComboBox<Genre> genreFilter = new ComboBox<>();
    private final ComboBox<MovieRating> ratingFilter = new ComboBox<>();
    private final DatePicker dateFilter = new DatePicker();
    private final StackPane listHost = new StackPane();

    public MoviesView(User user, BiConsumer<String, Node> navigateSubView) {
        this.user = user;
        this.navigateSubView = navigateSubView;
        this.root = new BorderPane();

        // Filter bar
        HBox filters = new HBox(10);
        filters.setAlignment(Pos.CENTER_LEFT);
        filters.setPadding(new Insets(16, 22, 12, 22));

        searchField.setId("moviesSearchField");
        searchField.setPromptText("Tìm theo tên phim...");
        searchField.setPrefWidth(260);
        searchField.setOnAction(e -> loadMovies());

        genreFilter.setPromptText("Thể loại");
        genreFilter.setPrefWidth(160);
        genreFilter.setOnAction(e -> loadMovies());

        ratingFilter.setPromptText("Phân loại");
        ratingFilter.setPrefWidth(120);
        ratingFilter.getItems().add(null);
        ratingFilter.getItems().addAll(MovieRating.values());
        ratingFilter.setOnAction(e -> loadMovies());

        dateFilter.setPromptText("Ngày chiếu");
        dateFilter.setPrefWidth(150);
        dateFilter.setOnAction(e -> loadMovies());

        Button searchBtn = UiHelper.primaryBtn("Tìm", FontAwesomeSolid.SEARCH);
        searchBtn.setId("moviesSearchBtn");
        searchBtn.setOnAction(e -> loadMovies());
        Button clearBtn = UiHelper.secondaryBtn("Xóa lọc", FontAwesomeSolid.TIMES);
        clearBtn.setOnAction(e -> {
            searchField.clear();
            genreFilter.setValue(null);
            ratingFilter.setValue(null);
            dateFilter.setValue(null);
            loadMovies();
        });

        filters.getChildren().addAll(searchField, genreFilter, ratingFilter, dateFilter, searchBtn, clearBtn);
        root.setTop(filters);

        ScrollPane scroll = new ScrollPane(listHost);
        scroll.setFitToWidth(true);
        root.setCenter(scroll);

        loadGenres();
        loadMovies();
    }

    private void loadGenres() {
        AsyncTask.run(AppServices.MOVIE::listActiveGenres, genres -> {
            genreFilter.getItems().clear();
            genreFilter.getItems().add(null);
            genreFilter.getItems().addAll(genres);
        }, ex -> UiHelper.showError("Lỗi tải thể loại", ex));
    }

    private void loadMovies() {
        listHost.getChildren().setAll(UiHelper.loadingState("Đang tải danh sách phim..."));
        String q = searchField.getText();
        Genre g = genreFilter.getValue();
        MovieRating r = ratingFilter.getValue();
        LocalDate d = dateFilter.getValue();

        AsyncTask.run(() -> AppServices.MOVIE.searchMovies(
                q, g != null ? g.getId() : null, r, d, false),
                this::renderGrid,
                ex -> {
                    listHost.getChildren().setAll(UiHelper.emptyState(
                            FontAwesomeSolid.EXCLAMATION_TRIANGLE, "Không tải được danh sách phim", ex.getMessage()));
                    UiHelper.showError("Lỗi tải phim", ex);
                });
    }

    private void renderGrid(List<Movie> movies) {
        if (movies == null || movies.isEmpty()) {
            listHost.getChildren().setAll(UiHelper.emptyState(
                    FontAwesomeSolid.FILM, "Không tìm thấy phim phù hợp", "Hãy thử đổi từ khóa hoặc bộ lọc tìm kiếm."));
            return;
        }
        FlowPane grid = new FlowPane();
        grid.setHgap(20);
        grid.setVgap(22);
        grid.setPadding(new Insets(10, 22, 28, 22));
        for (Movie m : movies) {
            grid.getChildren().add(createMovieCard(m));
        }
        listHost.getChildren().setAll(grid);
    }

    private VBox createMovieCard(Movie m) {
        VBox card = new VBox(8);
        card.getStyleClass().add("movie-card");
        card.setPrefWidth(220);
        card.setMaxWidth(220);
        card.setPadding(new Insets(10));

        // Poster with rounded clip & rating overlay
        StackPane posterWrap = new StackPane();
        ImageView iv = new ImageView(PosterLoader.load(m.getPosterUrl(), 200, 295));
        iv.setFitWidth(200);
        iv.setFitHeight(295);
        iv.setPreserveRatio(false);
        Rectangle clip = new Rectangle(200, 295);
        clip.setArcWidth(14);
        clip.setArcHeight(14);
        iv.setClip(clip);

        Label badge = UiHelper.ratingBadge(m.getRating());
        StackPane.setAlignment(badge, Pos.TOP_LEFT);
        StackPane.setMargin(badge, new Insets(8));
        posterWrap.getChildren().addAll(iv, badge);

        Label title = new Label(m.getTitle());
        title.setStyle("-fx-font-weight: 800; -fx-font-size: 14.5px;");
        title.setWrapText(false);
        title.setMaxWidth(200);

        Label genres = new Label(m.getGenresDisplay().isBlank() ? "Đang cập nhật" : m.getGenresDisplay());
        genres.getStyleClass().add("muted-text");
        genres.setMaxWidth(200);

        HBox meta = new HBox(8);
        meta.setAlignment(Pos.CENTER_LEFT);
        Label dur = new Label(m.getDurationMinutes() + " phút");
        dur.getStyleClass().add("muted-text");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox star = new HBox(4);
        star.setAlignment(Pos.CENTER_RIGHT);
        star.getChildren().add(UiHelper.icon(FontAwesomeSolid.STAR, 11, Color.web("#f5b342")));
        star.getChildren().add(new Label(m.getReviewCount() > 0 ? String.format("%.1f", m.getAverageRating()) : "Mới"));
        meta.getChildren().addAll(dur, sp, star);

        Button bookBtn = UiHelper.primaryBtn("Xem chi tiết & Đặt vé", FontAwesomeSolid.TICKET_ALT);
        bookBtn.setId("movieCardBtn-" + m.getId());
        bookBtn.setMaxWidth(Double.MAX_VALUE);
        bookBtn.getStyleClass().add("btn-sm");
        Runnable openDetail = () -> navigateSubView.accept(
                m.getTitle(),
                new MovieDetailView(user, m.getId(), navigateSubView,
                        () -> navigateSubView.accept("Phim", new MoviesView(user, navigateSubView).getRoot())).getRoot()
        );
        bookBtn.setOnAction(e -> openDetail.run());
        card.setOnMouseClicked(e -> openDetail.run());

        card.getChildren().addAll(posterWrap, title, genres, meta, bookBtn);
        return card;
    }

    public Parent getRoot() {
        return root;
    }
}
