package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Movie;
import com.cinema.model.Review;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.List;

/** Admin review moderation screen: filter by movie/status and hide/show reviews. */
public class AdminReviewsView {
    private final VBox root;
    private final User actor;
    private final ComboBox<Movie> movieFilter = new ComboBox<>();
    private final ComboBox<String> visibleFilter = new ComboBox<>();
    private final TextField searchField = new TextField();
    private final TableView<Review> table = new TableView<>();
    private List<Review> loadedReviews = List.of();

    public AdminReviewsView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        movieFilter.setPromptText("Tất cả phim");
        movieFilter.setPrefWidth(210);
        movieFilter.setOnAction(e -> load());

        visibleFilter.getItems().addAll("Tất cả", "Đang hiện", "Đã ẩn");
        visibleFilter.setValue("Tất cả");
        visibleFilter.setOnAction(e -> load());

        searchField.setPromptText("Tìm nội dung hoặc người dùng...");
        searchField.setPrefWidth(240);
        searchField.textProperty().addListener((o, a, b) -> applyTextFilter());

        Button refreshBtn = UiHelper.secondaryBtn("Làm mới", FontAwesomeSolid.SYNC_ALT);
        refreshBtn.setOnAction(e -> load());

        bar.getChildren().addAll(movieFilter, visibleFilter, searchField, refreshBtn);

        VBox card = new VBox(10);
        card.getStyleClass().add("card");
        VBox.setVgrow(card, Priority.ALWAYS);
        setupTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        card.getChildren().add(table);

        root.getChildren().addAll(bar, card);
        loadMeta();
    }

    private void loadMeta() {
        AsyncTask.run(() -> AppServices.MOVIE.searchMovies(null, null, null, null, true),
                movies -> {
                    movieFilter.getItems().setAll((Movie) null);
                    movieFilter.getItems().addAll(movies);
                    load();
                }, ex -> load());
    }

    private void setupTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Review, String> cMovie = new TableColumn<>("Phim");
        cMovie.setMinWidth(160);
        cMovie.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMovieTitle()));

        TableColumn<Review, String> cUser = new TableColumn<>("Người đánh giá");
        cUser.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getUserDisplayName() + " (" + d.getValue().getUsername() + ")"));

        TableColumn<Review, String> cRating = new TableColumn<>("Số sao");
        cRating.setMaxWidth(105);
        cRating.setCellValueFactory(d -> new SimpleStringProperty("★".repeat(Math.max(0, d.getValue().getRating())) + " (" + d.getValue().getRating() + ")"));

        TableColumn<Review, String> cComment = new TableColumn<>("Nhận xét");
        cComment.setMinWidth(240);
        cComment.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getComment()));

        TableColumn<Review, String> cDate = new TableColumn<>("Ngày");
        cDate.setMaxWidth(130);
        cDate.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateTime(d.getValue().getCreatedAt())));

        TableColumn<Review, Boolean> cVis = new TableColumn<>("Trạng thái");
        cVis.setMaxWidth(115);
        cVis.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isVisible()));
        cVis.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty || v == null ? null : UiHelper.activeBadge(v, "Đang hiện", "Đã ẩn"));
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Review, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(120);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button btn = UiHelper.secondaryBtn("Ẩn", FontAwesomeSolid.EYE_SLASH);
            {
                btn.getStyleClass().add("btn-sm");
                btn.setOnAction(e -> {
                    Review r = getTableView().getItems().get(getIndex());
                    boolean next = !r.isVisible();
                    AsyncTask.runVoid(() -> AppServices.REVIEW.setReviewVisible(actor, r.getId(), next),
                            () -> { UiHelper.toastSuccess(next ? "Đã hiện đánh giá." : "Đã ẩn đánh giá."); load(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Review r = getTableView().getItems().get(getIndex());
                btn.setText(r.isVisible() ? "Ẩn" : "Hiện");
                btn.setGraphic(UiHelper.icon(r.isVisible() ? FontAwesomeSolid.EYE_SLASH : FontAwesomeSolid.EYE, 12));
                setGraphic(btn);
            }
        });

        table.getColumns().addAll(cMovie, cUser, cRating, cComment, cDate, cVis, cAct);
        table.setPlaceholder(new Label("Chưa có đánh giá nào."));
    }

    private void load() {
        Integer mId = movieFilter.getValue() != null ? movieFilter.getValue().getId() : null;
        Boolean vis = switch (visibleFilter.getValue()) {
            case "Đang hiện" -> Boolean.TRUE;
            case "Đã ẩn" -> Boolean.FALSE;
            default -> null;
        };
        AsyncTask.run(() -> AppServices.REVIEW.listAllReviews(actor, mId, vis),
                list -> {
                    loadedReviews = list;
                    applyTextFilter();
                }, ex -> UiHelper.showError("Lỗi tải đánh giá", ex));
    }

    private void applyTextFilter() {
        String kw = searchField.getText().trim().toLowerCase();
        table.getItems().setAll(loadedReviews.stream()
                .filter(r -> kw.isEmpty()
                        || (r.getComment() != null && r.getComment().toLowerCase().contains(kw))
                        || (r.getUsername() != null && r.getUsername().toLowerCase().contains(kw))
                        || (r.getUserDisplayName() != null && r.getUserDisplayName().toLowerCase().contains(kw))
                        || (r.getMovieTitle() != null && r.getMovieTitle().toLowerCase().contains(kw)))
                .toList());
    }

    public Parent getRoot() {
        return root;
    }
}
