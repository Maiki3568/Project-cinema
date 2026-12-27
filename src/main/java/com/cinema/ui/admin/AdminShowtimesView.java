package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Cinema;
import com.cinema.model.Movie;
import com.cinema.model.Showtime;
import com.cinema.model.Theater;
import com.cinema.model.User;
import com.cinema.service.ShowtimeService;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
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
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Admin CRUD screen for Showtimes with cleaning-buffer conflict checks and auto seat generation. */
public class AdminShowtimesView {
    private final VBox root;
    private final User actor;

    private final DatePicker dateFilter = new DatePicker();
    private final ComboBox<Cinema> cinemaFilter = new ComboBox<>();
    private final ComboBox<Theater> theaterFilter = new ComboBox<>();
    private final ComboBox<Movie> movieFilter = new ComboBox<>();
    private final CheckBox includeInactive = new CheckBox("Hiện đã ngừng");
    private final TableView<Showtime> table = new TableView<>();

    private List<Movie> allMovies = new ArrayList<>();
    private List<Cinema> allCinemas = new ArrayList<>();
    private List<Theater> allTheaters = new ArrayList<>();

    public AdminShowtimesView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        dateFilter.setPromptText("Lọc ngày");
        dateFilter.setPrefWidth(135);
        dateFilter.setOnAction(e -> loadShowtimes());

        cinemaFilter.setPromptText("Tất cả rạp");
        cinemaFilter.setPrefWidth(155);
        cinemaFilter.setOnAction(e -> {
            updateTheaterFilter();
            loadShowtimes();
        });

        theaterFilter.setPromptText("Tất cả phòng");
        theaterFilter.setPrefWidth(155);
        theaterFilter.setOnAction(e -> loadShowtimes());

        movieFilter.setPromptText("Tất cả phim");
        movieFilter.setPrefWidth(185);
        movieFilter.setOnAction(e -> loadShowtimes());

        includeInactive.setSelected(true);
        includeInactive.setOnAction(e -> loadShowtimes());

        Button clearBtn = UiHelper.secondaryBtn("Xóa lọc", FontAwesomeSolid.TIMES);
        clearBtn.getStyleClass().add("btn-sm");
        clearBtn.setOnAction(e -> {
            dateFilter.setValue(null);
            cinemaFilter.setValue(null);
            theaterFilter.setValue(null);
            movieFilter.setValue(null);
            loadShowtimes();
        });

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button addBtn = UiHelper.primaryBtn("Thêm suất chiếu", FontAwesomeSolid.PLUS);
        addBtn.setId("adminAddShowtimeBtn");
        addBtn.setOnAction(e -> openDialog(null));

        bar.getChildren().addAll(dateFilter, cinemaFilter, theaterFilter, movieFilter, includeInactive, clearBtn, sp, addBtn);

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
        AsyncTask.run(() -> new Object[]{
                AppServices.MOVIE.searchMovies(null, null, null, null, true),
                AppServices.CATALOG.listCinemas(true),
                AppServices.CATALOG.listTheaters(null, true)
        }, arr -> {
            allMovies = (List<Movie>) arr[0];
            allCinemas = (List<Cinema>) arr[1];
            allTheaters = (List<Theater>) arr[2];

            movieFilter.getItems().setAll((Movie) null);
            movieFilter.getItems().addAll(allMovies);
            cinemaFilter.getItems().setAll((Cinema) null);
            cinemaFilter.getItems().addAll(allCinemas);
            updateTheaterFilter();
            loadShowtimes();
        }, ex -> UiHelper.showError("Lỗi tải dữ liệu suất chiếu", ex));
    }

    private void updateTheaterFilter() {
        Cinema selected = cinemaFilter.getValue();
        theaterFilter.getItems().setAll((Theater) null);
        theaterFilter.getItems().addAll(allTheaters.stream()
                .filter(t -> selected == null || (t.getCinemaId() != null && t.getCinemaId() == selected.getId()))
                .toList());
    }

    private void setupTable() {
        table.setId("adminShowtimesTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Showtime, String> cDate = new TableColumn<>("Ngày");
        cDate.setMaxWidth(105);
        cDate.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateFromDateTime(d.getValue().getStartTime())));

        TableColumn<Showtime, String> cTime = new TableColumn<>("Giờ chiếu");
        cTime.setMaxWidth(120);
        cTime.setCellValueFactory(d -> new SimpleStringProperty(
                FormatUtil.time(d.getValue().getStartTime()) + " – " + FormatUtil.time(d.getValue().getEndTime())));

        TableColumn<Showtime, String> cMovie = new TableColumn<>("Phim");
        cMovie.setMinWidth(180);
        cMovie.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMovieTitle()));

        TableColumn<Showtime, String> cCinema = new TableColumn<>("Rạp");
        cCinema.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCinemaName()));

        TableColumn<Showtime, String> cRoom = new TableColumn<>("Phòng");
        cRoom.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getTheaterName() + " (" + d.getValue().getScreenType().getLabel() + ")"));

        TableColumn<Showtime, String> cPrice = new TableColumn<>("Giá cơ bản");
        cPrice.setMaxWidth(115);
        cPrice.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().getBasePrice())));

        TableColumn<Showtime, String> cSeats = new TableColumn<>("Ghế trống");
        cSeats.setMaxWidth(95);
        cSeats.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getAvailableSeats() + " / " + d.getValue().getTotalSeats()));

        TableColumn<Showtime, Boolean> cStatus = new TableColumn<>("Trạng thái");
        cStatus.setMaxWidth(115);
        cStatus.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean act, boolean empty) {
                super.updateItem(act, empty);
                setGraphic(empty || act == null ? null : UiHelper.activeBadge(act, "Mở bán", "Đã ngừng"));
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Showtime, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(185);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button editBtn = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button delBtn = UiHelper.dangerBtn("Xóa/Ngừng", FontAwesomeSolid.TRASH_ALT);
            final HBox box = new HBox(6, editBtn, delBtn);
            {
                editBtn.getStyleClass().add("btn-sm");
                delBtn.getStyleClass().add("btn-sm");
                editBtn.setOnAction(e -> openDialog(getTableView().getItems().get(getIndex())));
                delBtn.setOnAction(e -> {
                    Showtime s = getTableView().getItems().get(getIndex());
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận xóa / ngừng suất chiếu",
                            "Suất '" + s.getMovieTitle() + "' lúc " + FormatUtil.dateTime(s.getStartTime())
                                    + " sẽ bị xóa (hoặc ngừng bán nếu đã có vé).",
                            "Đồng ý", true)) return;
                    AsyncTask.runVoid(() -> AppServices.SHOWTIME.deleteOrDeactivate(actor, s.getId()),
                            () -> {
                                UiHelper.toastSuccess("Đã xóa / ngừng suất chiếu.");
                                loadShowtimes();
                            }, ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Showtime s = getTableView().getItems().get(getIndex());
                editBtn.setId("editShowtimeBtn-" + s.getId());
                delBtn.setId("delShowtimeBtn-" + s.getId());
                setGraphic(box);
            }
        });

        table.getColumns().addAll(cDate, cTime, cMovie, cCinema, cRoom, cPrice, cSeats, cStatus, cAct);
        table.setPlaceholder(new Label("Không có suất chiếu phù hợp."));
    }

    private void loadShowtimes() {
        Integer mId = movieFilter.getValue() != null ? movieFilter.getValue().getId() : null;
        Integer cId = cinemaFilter.getValue() != null ? cinemaFilter.getValue().getId() : null;
        Integer tId = theaterFilter.getValue() != null ? theaterFilter.getValue().getId() : null;
        AsyncTask.run(() -> AppServices.SHOWTIME.findShowtimes(mId, cId, tId, dateFilter.getValue(), false, includeInactive.isSelected()),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải suất chiếu", ex));
    }

    private void openDialog(Showtime existing) {
        Stage dialog = new Stage();
        dialog.initOwner(root.getScene().getWindow());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(existing == null ? "Thêm suất chiếu mới" : "Sửa suất chiếu");

        VBox box = new VBox(10);
        box.setPadding(new Insets(20));

        ComboBox<Movie> movieBox = new ComboBox<>();
        movieBox.getItems().addAll(allMovies);
        movieBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<Theater> theaterBox = new ComboBox<>();
        theaterBox.getItems().addAll(allTheaters);
        theaterBox.setMaxWidth(Double.MAX_VALUE);
        theaterBox.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(Theater t, boolean empty) {
                super.updateItem(t, empty);
                setText(empty || t == null ? null : t.getCinemaName() + " — " + t.getName() + " (" + t.getScreenType().getLabel() + ")");
            }
        });
        theaterBox.setButtonCell(theaterBox.getCellFactory().call(null));

        DatePicker dp = new DatePicker(existing != null ? existing.getStartTime().toLocalDate() : LocalDate.now().plusDays(1));
        dp.setId("showtimeDatePicker");
        dp.setMaxWidth(Double.MAX_VALUE);
        Spinner<Integer> hourSp = new Spinner<>(0, 23, existing != null ? existing.getStartTime().getHour() : 19);
        hourSp.setId("showtimeHourSpinner");
        hourSp.setEditable(true);
        hourSp.setPrefWidth(80);
        Spinner<Integer> minSp = new Spinner<>(0, 59, existing != null ? existing.getStartTime().getMinute() : 0, 5);
        minSp.setId("showtimeMinSpinner");
        minSp.setEditable(true);
        minSp.setPrefWidth(80);
        HBox timeRow = new HBox(8, hourSp, new Label(":"), minSp);
        timeRow.setAlignment(Pos.CENTER_LEFT);

        TextField priceField = new TextField(existing != null ? FormatUtil.plainMoney(existing.getBasePrice()) : "95000");
        priceField.setId("showtimePriceField");
        CheckBox activeChk = new CheckBox("Mở bán suất chiếu");
        activeChk.setSelected(existing == null || existing.isActive());

        Label previewLbl = new Label();
        previewLbl.getStyleClass().add("muted-text");
        Label errLbl = new Label();
        errLbl.getStyleClass().add("field-error");
        errLbl.setWrapText(true);

        if (existing != null) {
            allMovies.stream().filter(m -> m.getId() == existing.getMovieId()).findFirst().ifPresent(movieBox::setValue);
            allTheaters.stream().filter(t -> t.getId() == existing.getTheaterId()).findFirst().ifPresent(theaterBox::setValue);
        } else {
            if (!allMovies.isEmpty()) movieBox.setValue(allMovies.get(0));
            if (!allTheaters.isEmpty()) theaterBox.setValue(allTheaters.get(0));
        }

        Runnable updatePreview = () -> {
            Movie m = movieBox.getValue();
            LocalDate d = dp.getValue();
            if (m != null && d != null) {
                LocalDateTime st = d.atTime(hourSp.getValue(), minSp.getValue());
                LocalDateTime end = st.plusMinutes(m.getDurationMinutes());
                LocalDateTime clean = end.plusMinutes(ShowtimeService.CLEANING_BUFFER_MINUTES);
                previewLbl.setText(String.format("Dự kiến: %s – %s (dọn phòng đến %s)",
                        FormatUtil.time(st), FormatUtil.time(end), FormatUtil.time(clean)));
            }
        };
        movieBox.valueProperty().addListener((o, a, b) -> updatePreview.run());
        dp.valueProperty().addListener((o, a, b) -> updatePreview.run());
        hourSp.valueProperty().addListener((o, a, b) -> updatePreview.run());
        minSp.valueProperty().addListener((o, a, b) -> updatePreview.run());
        updatePreview.run();

        Button saveBtn = UiHelper.primaryBtn("Lưu suất chiếu", FontAwesomeSolid.SAVE);
        saveBtn.setId("showtimeSaveBtn");
        Button cancelBtn = UiHelper.secondaryBtn("Hủy", null);
        cancelBtn.setOnAction(e -> dialog.close());
        saveBtn.setOnAction(e -> {
            errLbl.setText("");
            Movie m = movieBox.getValue();
            Theater t = theaterBox.getValue();
            LocalDate d = dp.getValue();
            if (m == null || t == null || d == null) {
                errLbl.setText("Vui lòng chọn đầy đủ phim, phòng chiếu và ngày.");
                return;
            }
            BigDecimal price;
            try {
                price = FormatUtil.parseMoney(priceField.getText());
                if (price.compareTo(BigDecimal.ZERO) <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                errLbl.setText("Giá cơ bản phải là số dương.");
                return;
            }
            LocalDateTime start = d.atTime(hourSp.getValue(), minSp.getValue());
            saveBtn.setDisable(true);
            AsyncTask.runVoid(() -> {
                if (existing == null) {
                    AppServices.SHOWTIME.createShowtime(actor, m.getId(), t.getId(), start, price);
                } else {
                    AppServices.SHOWTIME.updateShowtime(actor, existing.getId(), m.getId(), t.getId(), start, price, activeChk.isSelected());
                }
            }, () -> {
                UiHelper.toastSuccess(existing == null ? "Đã tạo suất chiếu và tự sinh ghế!" : "Đã cập nhật suất chiếu!");
                dialog.close();
                loadShowtimes();
            }, ex -> {
                saveBtn.setDisable(false);
                errLbl.setText(ex.getMessage());
            });
        });

        HBox actions = new HBox(10, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(
                new Label("Phim *"), movieBox,
                new Label("Rạp & phòng chiếu *"), theaterBox,
                new Label("Ngày chiếu *"), dp,
                new Label("Giờ bắt đầu *"), timeRow,
                previewLbl,
                new Label("Giá cơ bản (VNĐ) *"), priceField,
                activeChk, errLbl, actions);

        Scene scene = new Scene(box, 470, 520);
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
