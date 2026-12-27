package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Genre;
import com.cinema.model.Movie;
import com.cinema.model.MovieRating;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import com.cinema.util.PosterLoader;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Admin CRUD screen for Movies including local poster image picker and multi-genre selection. */
public class AdminMoviesView {
    private static final Map<String, String> BUNDLED_POSTERS = new LinkedHashMap<>();
    static {
        BUNDLED_POSTERS.put("The Grand Adventure", "classpath:/images/posters/grand-adventure.png");
        BUNDLED_POSTERS.put("Midnight in the City", "classpath:/images/posters/midnight-city.png");
        BUNDLED_POSTERS.put("Cyber Horizon 2099", "classpath:/images/posters/cyber-horizon.png");
        BUNDLED_POSTERS.put("Echoes of Silence", "classpath:/images/posters/echoes-silence.png");
        BUNDLED_POSTERS.put("Starlight Melody", "classpath:/images/posters/starlight-melody.png");
        BUNDLED_POSTERS.put("Saigon Drift", "classpath:/images/posters/saigon-drift.png");
        BUNDLED_POSTERS.put("The Last Chef", "classpath:/images/posters/last-chef.png");
        BUNDLED_POSTERS.put("Shadow Protocol", "classpath:/images/posters/shadow-protocol.png");
    }

    private final VBox root;
    private final User actor;
    private final TextField searchField = new TextField();
    private final ComboBox<MovieRating> ratingFilter = new ComboBox<>();
    private final CheckBox showInactiveChk = new CheckBox("Hiện phim đã ngừng");
    private final TableView<Movie> table = new TableView<>();
    private List<Genre> allGenres = new ArrayList<>();

    public AdminMoviesView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Tìm theo tên phim...");
        searchField.setPrefWidth(260);
        searchField.setOnAction(e -> loadMovies());

        ratingFilter.setPromptText("Phân loại");
        ratingFilter.getItems().add(null);
        ratingFilter.getItems().addAll(MovieRating.values());
        ratingFilter.setOnAction(e -> loadMovies());

        showInactiveChk.setSelected(true);
        showInactiveChk.setOnAction(e -> loadMovies());

        Button searchBtn = UiHelper.secondaryBtn("Tìm kiếm", FontAwesomeSolid.SEARCH);
        searchBtn.setOnAction(e -> loadMovies());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button addBtn = UiHelper.primaryBtn("Thêm phim", FontAwesomeSolid.PLUS);
        addBtn.setId("adminAddMovieBtn");
        addBtn.setOnAction(e -> openMovieDialog(null));

        bar.getChildren().addAll(searchField, ratingFilter, showInactiveChk, searchBtn, sp, addBtn);

        VBox tableCard = new VBox(10);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        setupTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        tableCard.getChildren().add(table);

        root.getChildren().addAll(bar, tableCard);
        loadInitial();
    }

    private void loadInitial() {
        AsyncTask.run(() -> AppServices.CATALOG.listGenres(false),
                genres -> {
                    allGenres = genres;
                    loadMovies();
                },
                ex -> loadMovies());
    }

    private void setupTable() {
        table.setId("adminMoviesTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Movie, String> cPoster = new TableColumn<>("Poster");
        cPoster.setMinWidth(60);
        cPoster.setMaxWidth(68);
        cPoster.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPosterUrl()));
        cPoster.setCellFactory(col -> new TableCell<>() {
            private final ImageView iv = new ImageView();
            {
                iv.setFitWidth(38);
                iv.setFitHeight(52);
                iv.setPreserveRatio(true);
            }
            @Override protected void updateItem(String url, boolean empty) {
                super.updateItem(url, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    iv.setImage(PosterLoader.load(url, 80, 112));
                    setGraphic(iv);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<Movie, String> cTitle = new TableColumn<>("Tên phim");
        cTitle.setMinWidth(180);
        cTitle.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTitle()));

        TableColumn<Movie, MovieRating> cRating = new TableColumn<>("Phân loại");
        cRating.setMaxWidth(95);
        cRating.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().getRating()));
        cRating.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(MovieRating r, boolean empty) {
                super.updateItem(r, empty);
                setGraphic(empty || r == null ? null : UiHelper.ratingBadge(r));
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Movie, String> cDur = new TableColumn<>("Thời lượng");
        cDur.setMaxWidth(105);
        cDur.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDurationMinutes() + " phút"));

        TableColumn<Movie, String> cGenres = new TableColumn<>("Thể loại");
        cGenres.setMinWidth(150);
        cGenres.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getGenresDisplay()));

        TableColumn<Movie, String> cRelease = new TableColumn<>("Khởi chiếu");
        cRelease.setMaxWidth(115);
        cRelease.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.date(d.getValue().getReleaseDate())));

        TableColumn<Movie, String> cAvg = new TableColumn<>("Đánh giá");
        cAvg.setMaxWidth(100);
        cAvg.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getReviewCount() > 0
                        ? String.format("%.1f ★ (%d)", d.getValue().getAverageRating(), d.getValue().getReviewCount())
                        : "Chưa có"));

        TableColumn<Movie, Boolean> cStatus = new TableColumn<>("Trạng thái");
        cStatus.setMaxWidth(120);
        cStatus.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                setGraphic(empty || active == null ? null : UiHelper.activeBadge(active, "Đang chiếu", "Ngừng chiếu"));
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Movie, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(190);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button editBtn = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggleBtn = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox box = new HBox(6, editBtn, toggleBtn);
            {
                editBtn.getStyleClass().add("btn-sm");
                toggleBtn.getStyleClass().add("btn-sm");
                box.setAlignment(Pos.CENTER_LEFT);
                editBtn.setOnAction(e -> openMovieDialog(getTableView().getItems().get(getIndex())));
                toggleBtn.setOnAction(e -> {
                    Movie m = getTableView().getItems().get(getIndex());
                    boolean next = !m.isActive();
                    String actionText = next ? "kích hoạt lại" : "ngừng chiếu";
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn có chắc muốn " + actionText + " phim '" + m.getTitle() + "'?",
                            next ? "Kích hoạt" : "Ngừng chiếu", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.MOVIE.setMovieActive(actor, m.getId(), next),
                            () -> {
                                UiHelper.toastSuccess("Đã cập nhật trạng thái phim.");
                                loadMovies();
                            }, ex -> UiHelper.showError("Lỗi cập nhật phim", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Movie m = getTableView().getItems().get(getIndex());
                editBtn.setId("editMovieBtn-" + m.getId());
                toggleBtn.setId("toggleMovieBtn-" + m.getId());
                toggleBtn.setText(m.isActive() ? "Ngừng" : "Mở lại");
                toggleBtn.getStyleClass().removeAll("btn-danger", "btn-success");
                toggleBtn.getStyleClass().add(m.isActive() ? "btn-danger" : "btn-success");
                setGraphic(box);
            }
        });

        table.getColumns().addAll(cPoster, cTitle, cRating, cDur, cGenres, cRelease, cAvg, cStatus, cAct);
        table.setPlaceholder(new Label("Chưa có phim phù hợp."));
    }

    private void loadMovies() {
        AsyncTask.run(() -> AppServices.MOVIE.searchMovies(
                searchField.getText(), null, ratingFilter.getValue(), null, showInactiveChk.isSelected()),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải danh sách phim", ex));
    }

    private void openMovieDialog(Movie existing) {
        Stage dialog = new Stage();
        dialog.initOwner(root.getScene().getWindow());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(existing == null ? "Thêm phim mới" : "Sửa thông tin phim");

        VBox content = new VBox(14);
        content.setPadding(new Insets(20));

        TextField titleField = new TextField(existing != null ? existing.getTitle() : "");
        titleField.setId("movieTitleField");
        titleField.setPromptText("Nhập tên phim...");
        Label titleErr = new Label();
        titleErr.getStyleClass().add("field-error");

        TextField durField = new TextField(existing != null ? String.valueOf(existing.getDurationMinutes()) : "120");
        durField.setId("movieDurField");
        durField.setPromptText("Phút");
        Label durErr = new Label();
        durErr.getStyleClass().add("field-error");

        ComboBox<MovieRating> ratingBox = new ComboBox<>();
        ratingBox.getItems().addAll(MovieRating.values());
        ratingBox.setValue(existing != null ? existing.getRating() : MovieRating.P);
        ratingBox.setMaxWidth(Double.MAX_VALUE);

        DatePicker releasePicker = new DatePicker(existing != null && existing.getReleaseDate() != null
                ? existing.getReleaseDate() : LocalDate.now());
        releasePicker.setMaxWidth(Double.MAX_VALUE);

        TextArea descArea = new TextArea(existing != null && existing.getDescription() != null ? existing.getDescription() : "");
        descArea.setPromptText("Mô tả nội dung phim...");
        descArea.setPrefRowCount(3);
        descArea.setWrapText(true);

        CheckBox activeChk = new CheckBox("Đang chiếu (hiển thị cho khách hàng)");
        activeChk.setSelected(existing == null || existing.isActive());

        // Genres checkboxes
        FlowPane genrePane = new FlowPane(12, 8);
        Set<Integer> selectedGenreIds = existing != null
                ? existing.getGenres().stream().map(Genre::getId).collect(Collectors.toSet())
                : Set.of();
        List<Map.Entry<Genre, CheckBox>> genreChecks = new ArrayList<>();
        for (Genre g : allGenres) {
            CheckBox cb = new CheckBox(g.getName());
            cb.setSelected(selectedGenreIds.contains(g.getId()));
            genreChecks.add(Map.entry(g, cb));
            genrePane.getChildren().add(cb);
        }

        // Poster picker + preview
        TextField posterField = new TextField(existing != null && existing.getPosterUrl() != null
                ? existing.getPosterUrl() : "classpath:/images/posters/grand-adventure.png");
        ImageView preview = new ImageView(PosterLoader.load(posterField.getText(), 160, 224));
        preview.setFitWidth(120);
        preview.setFitHeight(168);
        preview.setPreserveRatio(true);

        posterField.textProperty().addListener((obs, o, n) -> preview.setImage(PosterLoader.load(n, 160, 224)));

        Button browseBtn = UiHelper.secondaryBtn("Chọn ảnh từ máy...", FontAwesomeSolid.IMAGE);
        browseBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Chọn ảnh poster phim");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Ảnh (*.png, *.jpg, *.jpeg, *.webp)", "*.png", "*.jpg", "*.jpeg", "*.webp"));
            File file = fc.showOpenDialog(dialog);
            if (file != null) {
                posterField.setText(file.getAbsolutePath());
            }
        });

        ComboBox<String> presetPoster = new ComboBox<>();
        presetPoster.setPromptText("Chọn nhanh poster có sẵn");
        presetPoster.getItems().addAll(BUNDLED_POSTERS.keySet());
        presetPoster.setOnAction(e -> {
            String key = presetPoster.getValue();
            if (key != null) posterField.setText(BUNDLED_POSTERS.get(key));
        });

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        grid.add(new Label("Tên phim *"), 0, 0);
        grid.add(new VBox(2, titleField, titleErr), 1, 0);
        grid.add(new Label("Thời lượng (phút) *"), 0, 1);
        grid.add(new VBox(2, durField, durErr), 1, 1);
        grid.add(new Label("Phân loại tuổi"), 0, 2);
        grid.add(ratingBox, 1, 2);
        grid.add(new Label("Ngày khởi chiếu"), 0, 3);
        grid.add(releasePicker, 1, 3);
        grid.add(new Label("Thể loại"), 0, 4);
        grid.add(genrePane, 1, 4);
        grid.add(new Label("Mô tả"), 0, 5);
        grid.add(descArea, 1, 5);

        HBox posterBox = new HBox(14, preview, new VBox(8, new Label("Đường dẫn ảnh poster:"), posterField, browseBtn, presetPoster));
        HBox.setHgrow(posterBox.getChildren().get(1), Priority.ALWAYS);
        posterBox.getStyleClass().add("card-compact");

        Button saveBtn = UiHelper.primaryBtn(existing == null ? "Thêm phim" : "Lưu thay đổi", FontAwesomeSolid.SAVE);
        saveBtn.setId("movieSaveBtn");
        Button cancelBtn = UiHelper.secondaryBtn("Hủy", null);
        cancelBtn.setOnAction(e -> dialog.close());
        saveBtn.setOnAction(e -> {
            titleErr.setText("");
            durErr.setText("");
            boolean ok = true;
            String title = titleField.getText().trim();
            if (title.isEmpty()) {
                titleErr.setText("Vui lòng nhập tên phim.");
                ok = false;
            }
            int duration = 0;
            try {
                duration = Integer.parseInt(durField.getText().trim());
                if (duration <= 0 || duration > 600) {
                    durErr.setText("Thời lượng phải từ 1 đến 600 phút.");
                    ok = false;
                }
            } catch (NumberFormatException ex) {
                durErr.setText("Thời lượng phải là số nguyên.");
                ok = false;
            }
            if (!ok) return;

            Movie m = existing != null ? existing : new Movie();
            m.setTitle(title);
            m.setDurationMinutes(duration);
            m.setRating(ratingBox.getValue());
            m.setReleaseDate(releasePicker.getValue());
            m.setDescription(descArea.getText().trim());
            m.setPosterUrl(posterField.getText().trim());
            m.setActive(activeChk.isSelected());

            List<Integer> chosenGenres = genreChecks.stream()
                    .filter(en -> en.getValue().isSelected())
                    .map(en -> en.getKey().getId())
                    .toList();

            saveBtn.setDisable(true);
            AsyncTask.runVoid(() -> {
                if (existing == null) {
                    AppServices.MOVIE.createMovie(actor, m, chosenGenres);
                } else {
                    AppServices.MOVIE.updateMovie(actor, m, chosenGenres);
                }
            }, () -> {
                UiHelper.toastSuccess(existing == null ? "Đã thêm phim mới!" : "Đã cập nhật phim!");
                dialog.close();
                loadMovies();
            }, ex -> {
                saveBtn.setDisable(false);
                UiHelper.showError("Lỗi lưu phim", ex);
            });
        });

        HBox actions = new HBox(10, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        content.getChildren().addAll(grid, posterBox, activeChk, actions);
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        Scene scene = new Scene(sp, 640, 650);
        if (root.getScene() != null) {
            scene.getStylesheets().addAll(root.getScene().getStylesheets());
            scene.getRoot().getStyleClass().addAll(root.getScene().getRoot().getStyleClass());
        }
        dialog.setScene(scene);
        dialog.showAndWait();
    }

    public Parent getRoot() {
        return root;
    }
}
