package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Cinema;
import com.cinema.model.City;
import com.cinema.model.ScreenType;
import com.cinema.model.Seat;
import com.cinema.model.SeatType;
import com.cinema.model.Theater;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Admin management for Cities, Cinemas, Theaters, and interactive Seat Layout Designer. */
public class AdminCinemasView {
    private final VBox root;
    private final User actor;

    // Cities
    private final TextField citySearch = new TextField();
    private final TableView<City> cityTable = new TableView<>();
    private List<City> cachedCities = new ArrayList<>();

    // Cinemas
    private final TextField cinemaSearch = new TextField();
    private final ComboBox<City> cinemaCityFilter = new ComboBox<>();
    private final TableView<Cinema> cinemaTable = new TableView<>();
    private List<Cinema> cachedCinemas = new ArrayList<>();

    // Theaters
    private final TextField theaterSearch = new TextField();
    private final ComboBox<Cinema> theaterCinemaFilter = new ComboBox<>();
    private final TableView<Theater> theaterTable = new TableView<>();
    private List<Theater> cachedTheaters = new ArrayList<>();

    // Seat Designer
    private final ComboBox<Theater> designerTheaterBox = new ComboBox<>();
    private final Spinner<Integer> rowsSpinner = new Spinner<>(1, 20, 8);
    private final Spinner<Integer> colsSpinner = new Spinner<>(1, 20, 10);
    private final TextField vipRowsField = new TextField("D,E,F");
    private final RadioButton modeBroken = new RadioButton("Đánh dấu ghế hỏng / sửa xong");
    private final RadioButton modeVip = new RadioButton("Đổi loại ghế Thường ↔ VIP");
    private final GridPane seatGrid = new GridPane();
    private List<Seat> currentSeats = new ArrayList<>();

    public AdminCinemasView(User actor) {
        this.actor = actor;
        this.root = new VBox(12);
        root.setPadding(new Insets(18));

        TabPane tabs = new TabPane();
        tabs.setId("adminCinemasTabPane");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        tabs.getTabs().addAll(
                new Tab("Thành phố", buildCitiesTab()),
                new Tab("Rạp chiếu", buildCinemasTab()),
                new Tab("Phòng chiếu", buildTheatersTab()),
                new Tab("Thiết kế sơ đồ ghế", buildSeatDesignerTab())
        );

        root.getChildren().add(tabs);
        refreshAll();
    }

    private Parent buildCitiesTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        citySearch.setPromptText("Tìm thành phố...");
        citySearch.setPrefWidth(260);
        citySearch.textProperty().addListener((o, a, b) -> applyCityFilter());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm thành phố", FontAwesomeSolid.PLUS);
        addBtn.setId("adminAddCityBtn");
        addBtn.setOnAction(e -> openCityDialog(null));
        bar.getChildren().addAll(citySearch, sp, addBtn);

        cityTable.setId("adminCitiesTable");
        cityTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<City, Number> cId = new TableColumn<>("ID");
        cId.setMaxWidth(70);
        cId.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getId()));
        TableColumn<City, String> cName = new TableColumn<>("Tên thành phố");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));
        TableColumn<City, Boolean> cSt = activeCol(City::isActive);
        TableColumn<City, Void> cAct = actionCol(
                "city", City::getId,
                this::openCityDialog,
                c -> {
                    boolean next = !c.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "kích hoạt" : "ngừng hoạt động") + " '" + c.getName() + "'?",
                            next ? "Kích hoạt" : "Ngừng", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setCityActive(actor, c.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật thành phố."); refreshAll(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                }, City::isActive);
        cityTable.getColumns().addAll(cId, cName, cSt, cAct);
        cityTable.setPlaceholder(new Label("Chưa có thành phố nào."));

        VBox card = new VBox(cityTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(cityTable, Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().addAll(bar, card);
        return box;
    }

    private Parent buildCinemasTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        cinemaSearch.setPromptText("Tìm tên hoặc địa chỉ rạp...");
        cinemaSearch.setPrefWidth(260);
        cinemaSearch.textProperty().addListener((o, a, b) -> applyCinemaFilter());
        cinemaCityFilter.setPromptText("Tất cả thành phố");
        cinemaCityFilter.setOnAction(e -> applyCinemaFilter());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm rạp", FontAwesomeSolid.PLUS);
        addBtn.setOnAction(e -> openCinemaDialog(null));
        bar.getChildren().addAll(cinemaSearch, cinemaCityFilter, sp, addBtn);

        cinemaTable.setId("adminCinemasTable");
        cinemaTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Cinema, String> cName = new TableColumn<>("Tên rạp");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));
        TableColumn<Cinema, String> cAddr = new TableColumn<>("Địa chỉ");
        cAddr.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getAddress()));
        TableColumn<Cinema, String> cCity = new TableColumn<>("Thành phố");
        cCity.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCityName()));
        TableColumn<Cinema, Boolean> cSt = activeCol(Cinema::isActive);
        TableColumn<Cinema, Void> cAct = actionCol(
                "cinema", Cinema::getId,
                this::openCinemaDialog,
                c -> {
                    boolean next = !c.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "kích hoạt" : "ngừng hoạt động") + " rạp '" + c.getName() + "'?",
                            next ? "Kích hoạt" : "Ngừng", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setCinemaActive(actor, c.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật rạp."); refreshAll(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                }, Cinema::isActive);
        cinemaTable.getColumns().addAll(cName, cAddr, cCity, cSt, cAct);
        cinemaTable.setPlaceholder(new Label("Chưa có rạp chiếu nào."));

        VBox card = new VBox(cinemaTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(cinemaTable, Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().addAll(bar, card);
        return box;
    }

    private Parent buildTheatersTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        theaterSearch.setPromptText("Tìm tên phòng chiếu...");
        theaterSearch.setPrefWidth(240);
        theaterSearch.textProperty().addListener((o, a, b) -> applyTheaterFilter());
        theaterCinemaFilter.setPromptText("Tất cả rạp");
        theaterCinemaFilter.setOnAction(e -> applyTheaterFilter());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm phòng chiếu", FontAwesomeSolid.PLUS);
        addBtn.setOnAction(e -> openTheaterDialog(null));
        bar.getChildren().addAll(theaterSearch, theaterCinemaFilter, sp, addBtn);

        theaterTable.setId("adminTheatersTable");
        theaterTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Theater, String> cName = new TableColumn<>("Phòng chiếu");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));
        TableColumn<Theater, String> cCin = new TableColumn<>("Rạp");
        cCin.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCinemaName()));
        TableColumn<Theater, String> cType = new TableColumn<>("Loại màn hình");
        cType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getScreenType().getLabel()));
        TableColumn<Theater, Number> cSeats = new TableColumn<>("Số ghế");
        cSeats.setMaxWidth(95);
        cSeats.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getTotalSeats()));
        TableColumn<Theater, Boolean> cSt = activeCol(Theater::isActive);
        TableColumn<Theater, Void> cAct = actionCol(
                "theater", Theater::getId,
                this::openTheaterDialog,
                t -> {
                    boolean next = !t.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "kích hoạt" : "ngừng hoạt động") + " phòng '" + t.getName() + "'?",
                            next ? "Kích hoạt" : "Ngừng", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setTheaterActive(actor, t.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật phòng chiếu."); refreshAll(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                }, Theater::isActive);
        theaterTable.getColumns().addAll(cName, cCin, cType, cSeats, cSt, cAct);
        theaterTable.setPlaceholder(new Label("Chưa có phòng chiếu nào."));

        VBox card = new VBox(theaterTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(theaterTable, Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().addAll(bar, card);
        return box;
    }

    private Parent buildSeatDesignerTab() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(14, 0, 0, 0));

        // Controls
        VBox controlCard = new VBox(10);
        controlCard.getStyleClass().add("card-compact");

        HBox row1 = new HBox(12);
        row1.setAlignment(Pos.CENTER_LEFT);
        designerTheaterBox.setId("designerTheaterBox");
        designerTheaterBox.setPromptText("Chọn phòng chiếu...");
        designerTheaterBox.setPrefWidth(260);
        designerTheaterBox.setOnAction(e -> loadDesignerSeats());
        rowsSpinner.setPrefWidth(80);
        colsSpinner.setPrefWidth(80);
        vipRowsField.setId("designerVipRowsField");
        vipRowsField.setPrefWidth(110);
        vipRowsField.setPromptText("VD: D,E,F");

        Button applyGridBtn = UiHelper.primaryBtn("Áp dụng lưới ghế", FontAwesomeSolid.TH);
        applyGridBtn.setId("designerApplyGridBtn");
        applyGridBtn.setOnAction(e -> applySeatLayout());

        row1.getChildren().addAll(
                new Label("Phòng:"), designerTheaterBox,
                new Label("Số hàng:"), rowsSpinner,
                new Label("Ghế/hàng:"), colsSpinner,
                new Label("Hàng VIP:"), vipRowsField,
                applyGridBtn
        );

        ToggleGroup tg = new ToggleGroup();
        modeBroken.setToggleGroup(tg);
        modeVip.setId("designerModeVipRadio");
        modeVip.setToggleGroup(tg);
        modeBroken.setSelected(true);
        HBox row2 = new HBox(18, new Label("Khi nhấn vào ghế:"), modeBroken, modeVip);
        row2.setAlignment(Pos.CENTER_LEFT);
        controlCard.getChildren().addAll(row1, row2);

        // Seat map area
        VBox mapCard = new VBox(14);
        mapCard.getStyleClass().add("card");
        mapCard.setAlignment(Pos.TOP_CENTER);
        Label screen = new Label("MÀN HÌNH");
        screen.getStyleClass().add("screen-bar");
        screen.setMaxWidth(540);
        screen.setPrefWidth(520);

        seatGrid.setHgap(7);
        seatGrid.setVgap(7);
        seatGrid.setAlignment(Pos.CENTER);

        HBox legend = new HBox(18);
        legend.setAlignment(Pos.CENTER);
        legend.getChildren().addAll(
                legendChip("seat-available", "Ghế thường"),
                legendChip("seat-vip", "Ghế VIP (+25.000 ₫)"),
                legendChip("seat-broken", "Ghế hỏng / Bảo trì")
        );

        mapCard.getChildren().addAll(screen, seatGrid, legend);
        ScrollPane sp = new ScrollPane(mapCard);
        sp.setFitToWidth(true);
        VBox.setVgrow(sp, Priority.ALWAYS);

        box.getChildren().addAll(controlCard, sp);
        return box;
    }

    private HBox legendChip(String cls, String text) {
        Region b = new Region();
        b.getStyleClass().addAll("seat-legend-swatch", cls);
        Label t = new Label(text);
        t.getStyleClass().add("muted-text");
        HBox h = new HBox(6, b, t);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private void loadDesignerSeats() {
        Theater t = designerTheaterBox.getValue();
        if (t == null) {
            seatGrid.getChildren().clear();
            return;
        }
        AsyncTask.run(() -> AppServices.CATALOG.getSeatsByTheater(t.getId()),
                seats -> {
                    currentSeats = seats;
                    renderDesignerGrid(seats);
                },
                ex -> UiHelper.showError("Lỗi tải sơ đồ ghế", ex));
    }

    private void renderDesignerGrid(List<Seat> seats) {
        seatGrid.getChildren().clear();
        if (seats == null || seats.isEmpty()) {
            seatGrid.add(new Label("Phòng này chưa có ghế. Nhấn 'Áp dụng lưới ghế' để tạo."), 0, 0);
            return;
        }
        Map<String, List<Seat>> byRow = new TreeMap<>();
        int maxCol = 0;
        for (Seat s : seats) {
            byRow.computeIfAbsent(s.getRowLabel(), k -> new ArrayList<>()).add(s);
            if (s.getSeatNumber() > maxCol) maxCol = s.getSeatNumber();
        }
        Set<String> vipRows = new LinkedHashSet<>();
        for (Map.Entry<String, List<Seat>> en : byRow.entrySet()) {
            boolean allVip = !en.getValue().isEmpty()
                    && en.getValue().stream().allMatch(s -> s.getSeatType() == SeatType.VIP);
            if (allVip) vipRows.add(en.getKey());
        }
        rowsSpinner.getValueFactory().setValue(Math.min(20, byRow.size()));
        colsSpinner.getValueFactory().setValue(Math.min(20, maxCol));
        vipRowsField.setText(String.join(",", vipRows));

        for (int c = 1; c <= maxCol; c++) {
            Label col = new Label(String.valueOf(c));
            col.getStyleClass().add("muted-text");
            col.setMinWidth(44);
            col.setAlignment(Pos.CENTER);
            seatGrid.add(col, c, 0);
        }

        int rIdx = 1;
        for (Map.Entry<String, List<Seat>> en : byRow.entrySet()) {
            Label rl = new Label(en.getKey());
            rl.setStyle("-fx-font-weight: 800;");
            rl.setMinWidth(24);
            rl.setAlignment(Pos.CENTER);
            seatGrid.add(rl, 0, rIdx);

            for (Seat s : en.getValue()) {
                Button btn = new Button(s.isBroken() ? "✕" : s.getSeatLabel());
                btn.setId("designerSeat-" + s.getSeatLabel());
                btn.getStyleClass().add("seat-btn");
                if (s.isBroken()) {
                    btn.getStyleClass().add("seat-broken");
                } else if (s.getSeatType() == SeatType.VIP) {
                    btn.getStyleClass().add("seat-vip");
                } else {
                    btn.getStyleClass().add("seat-available");
                }
                btn.setTooltip(new Tooltip(s.getSeatLabel() + " • " + s.getSeatType().getLabel()
                        + (s.isBroken() ? " • Hỏng" : " • Bình thường")));
                btn.setOnAction(e -> onDesignerSeatClick(s));
                seatGrid.add(btn, s.getSeatNumber(), rIdx);
            }
            rIdx++;
        }
    }

    private void onDesignerSeatClick(Seat s) {
        if (modeBroken.isSelected()) {
            boolean nextBroken = !s.isBroken();
            AsyncTask.runVoid(() -> AppServices.CATALOG.toggleSeatBroken(actor, s.getId(), nextBroken),
                    () -> {
                        UiHelper.toastSuccess("Ghế " + s.getSeatLabel() + (nextBroken ? " đã đánh dấu hỏng." : " đã hoạt động lại."));
                        loadDesignerSeats();
                    }, ex -> UiHelper.showError("Lỗi cập nhật ghế", ex));
        } else {
            SeatType nextType = s.getSeatType() == SeatType.VIP ? SeatType.REGULAR : SeatType.VIP;
            AsyncTask.runVoid(() -> AppServices.CATALOG.updateSeatType(actor, s.getId(), nextType),
                    () -> {
                        UiHelper.toastSuccess("Ghế " + s.getSeatLabel() + " chuyển thành " + nextType.getLabel());
                        loadDesignerSeats();
                    }, ex -> UiHelper.showError("Lỗi cập nhật loại ghế", ex));
        }
    }

    private void applySeatLayout() {
        Theater t = designerTheaterBox.getValue();
        if (t == null) {
            UiHelper.toastWarning("Vui lòng chọn phòng chiếu trước.");
            return;
        }
        int rows = rowsSpinner.getValue();
        int cols = colsSpinner.getValue();
        Set<String> vipRows = Arrays.stream(vipRowsField.getText().split(","))
                .map(s -> s.trim().toUpperCase())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<String> brokenLabels = currentSeats.stream()
                .filter(Seat::isBroken)
                .map(Seat::getSeatLabel)
                .collect(Collectors.toSet());
        Set<String> extraVipSeatLabels = currentSeats.stream()
                .filter(s -> s.getSeatType() == SeatType.VIP && !vipRows.contains(s.getRowLabel()))
                .map(Seat::getSeatLabel)
                .collect(Collectors.toSet());

        if (!UiHelper.confirm(root.getScene().getWindow(), "Cập nhật sơ đồ ghế",
                "Áp dụng lưới " + rows + " hàng × " + cols + " ghế (" + (rows * cols) + " ghế) cho phòng '" + t.getName() + "'?",
                "Áp dụng", false)) return;

        AsyncTask.runVoid(() -> AppServices.CATALOG.saveSeatLayout(actor, t.getId(), rows, cols, vipRows, brokenLabels, extraVipSeatLabels),
                () -> {
                    UiHelper.toastSuccess("Đã lưu sơ đồ ghế thành công!");
                    refreshAll();
                    loadDesignerSeats();
                }, ex -> UiHelper.showError("Lỗi lưu sơ đồ ghế", ex));
    }

    private void refreshAll() {
        AsyncTask.run(() -> new Object[]{
                AppServices.CATALOG.listCities(true),
                AppServices.CATALOG.listCinemas(true),
                AppServices.CATALOG.listTheaters(null, true)
        }, arr -> {
            cachedCities = (List<City>) arr[0];
            cachedCinemas = (List<Cinema>) arr[1];
            cachedTheaters = (List<Theater>) arr[2];

            City prevCity = cinemaCityFilter.getValue();
            cinemaCityFilter.getItems().setAll((City) null);
            cinemaCityFilter.getItems().addAll(cachedCities);
            cinemaCityFilter.setValue(prevCity);

            Cinema prevCin = theaterCinemaFilter.getValue();
            theaterCinemaFilter.getItems().setAll((Cinema) null);
            theaterCinemaFilter.getItems().addAll(cachedCinemas);
            theaterCinemaFilter.setValue(prevCin);

            Theater prevTh = designerTheaterBox.getValue();
            designerTheaterBox.getItems().setAll(cachedTheaters);
            if (prevTh != null) {
                cachedTheaters.stream().filter(t -> t.getId() == prevTh.getId()).findFirst()
                        .ifPresent(designerTheaterBox::setValue);
            } else if (!cachedTheaters.isEmpty()) {
                designerTheaterBox.setValue(cachedTheaters.get(0));
            }

            applyCityFilter();
            applyCinemaFilter();
            applyTheaterFilter();
        }, ex -> UiHelper.showError("Lỗi tải dữ liệu rạp & phòng", ex));
    }

    private void applyCityFilter() {
        String kw = citySearch.getText().trim().toLowerCase();
        cityTable.getItems().setAll(cachedCities.stream()
                .filter(c -> kw.isEmpty() || c.getName().toLowerCase().contains(kw))
                .toList());
    }

    private void applyCinemaFilter() {
        String kw = cinemaSearch.getText().trim().toLowerCase();
        City city = cinemaCityFilter.getValue();
        cinemaTable.getItems().setAll(cachedCinemas.stream()
                .filter(c -> (city == null || (c.getCityId() != null && c.getCityId() == city.getId()))
                        && (kw.isEmpty() || c.getName().toLowerCase().contains(kw) || c.getAddress().toLowerCase().contains(kw)))
                .toList());
    }

    private void applyTheaterFilter() {
        String kw = theaterSearch.getText().trim().toLowerCase();
        Cinema cin = theaterCinemaFilter.getValue();
        theaterTable.getItems().setAll(cachedTheaters.stream()
                .filter(t -> (cin == null || (t.getCinemaId() != null && t.getCinemaId() == cin.getId()))
                        && (kw.isEmpty() || t.getName().toLowerCase().contains(kw)))
                .toList());
    }

    private void openCityDialog(City existing) {
        Stage d = modalStage(existing == null ? "Thêm thành phố" : "Sửa thành phố", 380, 220);
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        TextField name = new TextField(existing != null ? existing.getName() : "");
        name.setId("cityNameField");
        Label err = new Label();
        err.getStyleClass().add("field-error");
        CheckBox active = new CheckBox("Hoạt động");
        active.setSelected(existing == null || existing.isActive());
        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("citySaveBtn");
        save.setOnAction(e -> {
            if (name.getText().trim().isEmpty()) { err.setText("Vui lòng nhập tên thành phố."); return; }
            City c = existing != null ? existing : new City();
            c.setName(name.getText().trim());
            c.setActive(active.isSelected());
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveCity(actor, c),
                    () -> { UiHelper.toastSuccess("Đã lưu thành phố!"); d.close(); refreshAll(); },
                    ex -> UiHelper.showError("Lỗi", ex));
        });
        box.getChildren().addAll(new Label("Tên thành phố *"), name, err, active,
                rightActions(d, save));
        showModal(d, box);
    }

    private void openCinemaDialog(Cinema existing) {
        Stage d = modalStage(existing == null ? "Thêm rạp chiếu" : "Sửa rạp chiếu", 440, 320);
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        TextField name = new TextField(existing != null ? existing.getName() : "");
        name.setId("cinemaNameField");
        TextField addr = new TextField(existing != null ? existing.getAddress() : "");
        addr.setId("cinemaAddrField");
        ComboBox<City> cityBox = new ComboBox<>();
        cityBox.getItems().addAll(cachedCities);
        cityBox.setMaxWidth(Double.MAX_VALUE);
        if (existing != null && existing.getCityId() != null) {
            cachedCities.stream().filter(c -> c.getId() == existing.getCityId()).findFirst().ifPresent(cityBox::setValue);
        } else if (!cachedCities.isEmpty()) {
            cityBox.setValue(cachedCities.get(0));
        }
        Label err = new Label();
        err.getStyleClass().add("field-error");
        CheckBox active = new CheckBox("Hoạt động");
        active.setSelected(existing == null || existing.isActive());

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("cinemaSaveBtn");
        save.setOnAction(e -> {
            if (name.getText().trim().isEmpty() || addr.getText().trim().isEmpty()) {
                err.setText("Vui lòng nhập đầy đủ tên rạp và địa chỉ.");
                return;
            }
            Cinema c = existing != null ? existing : new Cinema();
            c.setName(name.getText().trim());
            c.setAddress(addr.getText().trim());
            c.setCityId(cityBox.getValue() != null ? cityBox.getValue().getId() : null);
            c.setActive(active.isSelected());
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveCinema(actor, c),
                    () -> { UiHelper.toastSuccess("Đã lưu rạp chiếu!"); d.close(); refreshAll(); },
                    ex -> UiHelper.showError("Lỗi", ex));
        });
        box.getChildren().addAll(new Label("Tên rạp *"), name, new Label("Địa chỉ *"), addr,
                new Label("Thành phố"), cityBox, err, active, rightActions(d, save));
        showModal(d, box);
    }

    private void openTheaterDialog(Theater existing) {
        Stage d = modalStage(existing == null ? "Thêm phòng chiếu" : "Sửa phòng chiếu", 420, 320);
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        TextField name = new TextField(existing != null ? existing.getName() : "");
        name.setId("theaterNameField");
        ComboBox<Cinema> cinBox = new ComboBox<>();
        cinBox.getItems().addAll(cachedCinemas);
        cinBox.setMaxWidth(Double.MAX_VALUE);
        if (existing != null && existing.getCinemaId() != null) {
            cachedCinemas.stream().filter(c -> c.getId() == existing.getCinemaId()).findFirst().ifPresent(cinBox::setValue);
        } else if (!cachedCinemas.isEmpty()) {
            cinBox.setValue(cachedCinemas.get(0));
        }
        ComboBox<ScreenType> typeBox = new ComboBox<>();
        typeBox.getItems().addAll(ScreenType.values());
        typeBox.setValue(existing != null ? existing.getScreenType() : ScreenType.STANDARD);
        typeBox.setMaxWidth(Double.MAX_VALUE);
        Label err = new Label();
        err.getStyleClass().add("field-error");
        CheckBox active = new CheckBox("Hoạt động");
        active.setSelected(existing == null || existing.isActive());

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("theaterSaveBtn");
        save.setOnAction(e -> {
            if (name.getText().trim().isEmpty() || cinBox.getValue() == null) {
                err.setText("Vui lòng nhập tên phòng và chọn rạp.");
                return;
            }
            Theater t = existing != null ? existing : new Theater();
            t.setName(name.getText().trim());
            t.setCinemaId(cinBox.getValue().getId());
            t.setScreenType(typeBox.getValue());
            t.setActive(active.isSelected());
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveTheater(actor, t),
                    () -> { UiHelper.toastSuccess("Đã lưu phòng chiếu!"); d.close(); refreshAll(); },
                    ex -> UiHelper.showError("Lỗi", ex));
        });
        box.getChildren().addAll(new Label("Tên phòng chiếu *"), name, new Label("Rạp chiếu *"), cinBox,
                new Label("Loại màn hình"), typeBox, err, active, rightActions(d, save));
        showModal(d, box);
    }

    private <T> TableColumn<T, Boolean> activeCol(java.util.function.Predicate<T> isActiveFn) {
        TableColumn<T, Boolean> col = new TableColumn<>("Trạng thái");
        col.setMaxWidth(130);
        col.setCellValueFactory(d -> new SimpleObjectProperty<>(isActiveFn.test(d.getValue())));
        col.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                setGraphic(empty || active == null ? null : UiHelper.activeBadge(active, "Hoạt động", "Ngừng"));
                setAlignment(Pos.CENTER);
            }
        });
        return col;
    }

    private <T> TableColumn<T, Void> actionCol(String idPrefix,
                                               java.util.function.ToIntFunction<T> idFn,
                                               java.util.function.Consumer<T> onEdit,
                                               java.util.function.Consumer<T> onToggle,
                                               java.util.function.Predicate<T> isActiveFn) {
        TableColumn<T, Void> col = new TableColumn<>("Thao tác");
        col.setMinWidth(185);
        col.setCellFactory(c -> new TableCell<>() {
            final Button editBtn = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggleBtn = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox box = new HBox(6, editBtn, toggleBtn);
            {
                editBtn.getStyleClass().add("btn-sm");
                toggleBtn.getStyleClass().add("btn-sm");
                editBtn.setOnAction(e -> onEdit.accept(getTableView().getItems().get(getIndex())));
                toggleBtn.setOnAction(e -> onToggle.accept(getTableView().getItems().get(getIndex())));
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                T row = getTableView().getItems().get(getIndex());
                int id = idFn.applyAsInt(row);
                editBtn.setId(idPrefix + "EditBtn-" + id);
                toggleBtn.setId(idPrefix + "ToggleBtn-" + id);
                boolean act = isActiveFn.test(row);
                toggleBtn.setText(act ? "Ngừng" : "Mở lại");
                toggleBtn.getStyleClass().removeAll("btn-danger", "btn-success");
                toggleBtn.getStyleClass().add(act ? "btn-danger" : "btn-success");
                setGraphic(box);
            }
        });
        return col;
    }

    private Stage modalStage(String title, double w, double h) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle(title);
        d.setWidth(w);
        d.setMinHeight(h);
        return d;
    }

    private HBox rightActions(Stage d, Button save) {
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        HBox h = new HBox(10, cancel, save);
        h.setAlignment(Pos.CENTER_RIGHT);
        return h;
    }

    private void showModal(Stage d, VBox box) {
        Scene sc = new Scene(box);
        if (root.getScene() != null) {
            sc.getStylesheets().addAll(root.getScene().getStylesheets());
            sc.getRoot().getStyleClass().addAll(root.getScene().getRoot().getStyleClass());
        }
        d.setScene(sc);
        d.showAndWait();
    }

    public Parent getRoot() {
        return root;
    }
}
