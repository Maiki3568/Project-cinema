package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Food;
import com.cinema.model.FoodItem;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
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
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Admin CRUD screen for Food, Drinks, Combos, Sizes, Pricing, and Inventory Stock. */
public class AdminFoodView {
    private final VBox root;
    private final User actor;

    private final TextField itemSearch = new TextField();
    private final TableView<FoodItem> itemTable = new TableView<>();
    private final TextField foodSearch = new TextField();
    private final TableView<Food> foodTable = new TableView<>();

    private List<Food> allFoods = new ArrayList<>();
    private List<FoodItem> allItems = new ArrayList<>();

    public AdminFoodView(User actor) {
        this.actor = actor;
        this.root = new VBox(12);
        root.setPadding(new Insets(18));

        TabPane tabs = new TabPane();
        tabs.setId("adminFoodTabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        tabs.getTabs().addAll(
                new Tab("Size, giá & tồn kho", buildItemsTab()),
                new Tab("Danh mục món", buildFoodsTab())
        );

        root.getChildren().add(tabs);
        reload();
    }

    private Parent buildItemsTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        itemSearch.setPromptText("Tìm theo tên món, danh mục, size...");
        itemSearch.setPrefWidth(300);
        itemSearch.textProperty().addListener((o, a, b) -> applyItemFilter());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm size / giá", FontAwesomeSolid.PLUS);
        addBtn.setOnAction(e -> openItemDialog(null));
        bar.getChildren().addAll(itemSearch, sp, addBtn);

        itemTable.setId("adminFoodItemTable");
        itemTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<FoodItem, String> cName = new TableColumn<>("Tên món");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFoodName()));
        TableColumn<FoodItem, String> cCat = new TableColumn<>("Danh mục");
        cCat.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFoodCategory()));
        TableColumn<FoodItem, String> cSize = new TableColumn<>("Size");
        cSize.setMaxWidth(95);
        cSize.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSize()));
        TableColumn<FoodItem, String> cPrice = new TableColumn<>("Giá bán");
        cPrice.setMaxWidth(120);
        cPrice.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().getPrice())));
        TableColumn<FoodItem, Number> cStock = new TableColumn<>("Tồn kho");
        cStock.setMaxWidth(100);
        cStock.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getStockQuantity()));
        TableColumn<FoodItem, Boolean> cSt = new TableColumn<>("Trạng thái");
        cSt.setMaxWidth(120);
        cSt.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cSt.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean act, boolean empty) {
                super.updateItem(act, empty);
                setGraphic(empty || act == null ? null : UiHelper.activeBadge(act, "Đang bán", "Ngừng bán"));
                setAlignment(Pos.CENTER);
            }
        });
        TableColumn<FoodItem, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(185);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button edit = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggle = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox b = new HBox(6, edit, toggle);
            {
                edit.getStyleClass().add("btn-sm");
                toggle.getStyleClass().add("btn-sm");
                edit.setOnAction(e -> openItemDialog(getTableView().getItems().get(getIndex())));
                toggle.setOnAction(e -> {
                    FoodItem fi = getTableView().getItems().get(getIndex());
                    boolean next = !fi.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "mở bán lại" : "ngừng bán") + " '" + fi.getDisplayName() + "'?",
                            next ? "Mở bán" : "Ngừng bán", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setFoodItemActive(actor, fi.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật món."); reload(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                FoodItem fi = getTableView().getItems().get(getIndex());
                edit.setId("editFoodItemBtn-" + fi.getId());
                toggle.setId("toggleFoodItemBtn-" + fi.getId());
                toggle.setText(fi.isActive() ? "Ngừng" : "Mở bán");
                toggle.getStyleClass().removeAll("btn-danger", "btn-success");
                toggle.getStyleClass().add(fi.isActive() ? "btn-danger" : "btn-success");
                setGraphic(b);
            }
        });
        itemTable.getColumns().addAll(cName, cCat, cSize, cPrice, cStock, cSt, cAct);
        itemTable.setPlaceholder(new Label("Chưa có mặt hàng bắp nước."));

        VBox card = new VBox(itemTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(itemTable, Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().addAll(bar, card);
        return box;
    }

    private Parent buildFoodsTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(14, 0, 0, 0));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        foodSearch.setPromptText("Tìm tên món hoặc danh mục...");
        foodSearch.setPrefWidth(280);
        foodSearch.textProperty().addListener((o, a, b) -> applyFoodFilter());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm món mới", FontAwesomeSolid.PLUS);
        addBtn.setId("adminAddFoodBtn");
        addBtn.setOnAction(e -> openFoodDialog(null));
        bar.getChildren().addAll(foodSearch, sp, addBtn);

        foodTable.setId("adminFoodTable");
        foodTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Food, String> cName = new TableColumn<>("Tên món");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));
        TableColumn<Food, String> cCat = new TableColumn<>("Danh mục");
        cCat.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCategory()));
        TableColumn<Food, String> cDesc = new TableColumn<>("Mô tả");
        cDesc.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDescription()));
        TableColumn<Food, Boolean> cSt = new TableColumn<>("Trạng thái");
        cSt.setMaxWidth(120);
        cSt.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isAvailable()));
        cSt.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean act, boolean empty) {
                super.updateItem(act, empty);
                setGraphic(empty || act == null ? null : UiHelper.activeBadge(act, "Còn bán", "Ngừng"));
                setAlignment(Pos.CENTER);
            }
        });
        TableColumn<Food, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(170);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button edit = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggle = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox b = new HBox(6, edit, toggle);
            {
                edit.getStyleClass().add("btn-sm");
                toggle.getStyleClass().add("btn-sm");
                edit.setOnAction(e -> openFoodDialog(getTableView().getItems().get(getIndex())));
                toggle.setOnAction(e -> {
                    Food f = getTableView().getItems().get(getIndex());
                    boolean next = !f.isAvailable();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Cập nhật trạng thái bán cho món '" + f.getName() + "'?",
                            next ? "Mở bán" : "Ngừng bán", !next)) return;
                    f.setAvailable(next);
                    AsyncTask.runVoid(() -> AppServices.CATALOG.saveFood(actor, f),
                            () -> { UiHelper.toastSuccess("Đã cập nhật món."); reload(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Food f = getTableView().getItems().get(getIndex());
                edit.setId("editFoodBtn-" + f.getId());
                toggle.setId("toggleFoodBtn-" + f.getId());
                toggle.setText(f.isAvailable() ? "Ngừng" : "Mở lại");
                toggle.getStyleClass().removeAll("btn-danger", "btn-success");
                toggle.getStyleClass().add(f.isAvailable() ? "btn-danger" : "btn-success");
                setGraphic(b);
            }
        });
        foodTable.getColumns().addAll(cName, cCat, cDesc, cSt, cAct);
        foodTable.setPlaceholder(new Label("Chưa có danh mục món nào."));

        VBox card = new VBox(foodTable);
        card.getStyleClass().add("card");
        VBox.setVgrow(foodTable, Priority.ALWAYS);
        VBox.setVgrow(card, Priority.ALWAYS);
        box.getChildren().addAll(bar, card);
        return box;
    }

    private void reload() {
        AsyncTask.run(() -> new Object[]{
                AppServices.CATALOG.listFoods(true),
                AppServices.CATALOG.listFoodItems(false)
        }, arr -> {
            allFoods = (List<Food>) arr[0];
            allItems = (List<FoodItem>) arr[1];
            applyFoodFilter();
            applyItemFilter();
        }, ex -> UiHelper.showError("Lỗi tải bắp nước", ex));
    }

    private void applyItemFilter() {
        String kw = itemSearch.getText().trim().toLowerCase();
        itemTable.getItems().setAll(allItems.stream()
                .filter(i -> kw.isEmpty()
                        || (i.getFoodName() != null && i.getFoodName().toLowerCase().contains(kw))
                        || (i.getFoodCategory() != null && i.getFoodCategory().toLowerCase().contains(kw))
                        || (i.getSize() != null && i.getSize().toLowerCase().contains(kw)))
                .toList());
    }

    private void applyFoodFilter() {
        String kw = foodSearch.getText().trim().toLowerCase();
        foodTable.getItems().setAll(allFoods.stream()
                .filter(f -> kw.isEmpty()
                        || f.getName().toLowerCase().contains(kw)
                        || (f.getCategory() != null && f.getCategory().toLowerCase().contains(kw)))
                .toList());
    }

    private void openFoodDialog(Food existing) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle(existing == null ? "Thêm món mới" : "Sửa thông tin món");

        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        TextField name = new TextField(existing != null ? existing.getName() : "");
        name.setId("foodNameField");
        ComboBox<String> cat = new ComboBox<>();
        cat.setEditable(true);
        cat.getItems().addAll("Bắp rang", "Nước uống", "Combo", "Đồ ăn nhẹ");
        cat.setValue(existing != null ? existing.getCategory() : "Bắp rang");
        cat.setMaxWidth(Double.MAX_VALUE);
        TextArea desc = new TextArea(existing != null && existing.getDescription() != null ? existing.getDescription() : "");
        desc.setId("foodDescArea");
        desc.setPrefRowCount(3);
        desc.setWrapText(true);
        CheckBox avail = new CheckBox("Đang bán");
        avail.setSelected(existing == null || existing.isAvailable());
        Label err = new Label();
        err.getStyleClass().add("field-error");

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("foodSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> {
            if (name.getText().trim().isEmpty()) { err.setText("Tên món không được để trống."); return; }
            Food f = existing != null ? existing : new Food();
            f.setName(name.getText().trim());
            f.setCategory(cat.getEditor().getText().trim());
            f.setDescription(desc.getText().trim());
            f.setAvailable(avail.isSelected());
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveFood(actor, f),
                    () -> { UiHelper.toastSuccess("Đã lưu món!"); d.close(); reload(); },
                    ex -> UiHelper.showError("Lỗi", ex));
        });
        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(new Label("Tên món *"), name, new Label("Danh mục"), cat,
                new Label("Mô tả"), desc, avail, err, act);
        showModal(d, box, 430, 360);
    }

    private void openItemDialog(FoodItem existing) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle(existing == null ? "Thêm size / giá" : "Sửa size / giá & tồn kho");

        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        ComboBox<Food> foodBox = new ComboBox<>();
        foodBox.getItems().addAll(allFoods);
        foodBox.setMaxWidth(Double.MAX_VALUE);
        if (existing != null) {
            allFoods.stream().filter(f -> f.getId() == existing.getFoodId()).findFirst().ifPresent(foodBox::setValue);
        } else if (!allFoods.isEmpty()) {
            foodBox.setValue(allFoods.get(0));
        }

        TextField size = new TextField(existing != null ? existing.getSize() : "M");
        TextField price = new TextField(existing != null ? FormatUtil.plainMoney(existing.getPrice()) : "50000");
        price.setId("foodItemPriceField");
        TextField stock = new TextField(existing != null ? "0" : "100");
        stock.setId("foodItemStockField");
        Label stockLbl = new Label(existing != null
                ? "Điều chỉnh tồn kho (+/-) — hiện tại: " + existing.getStockQuantity()
                : "Tồn kho *");
        CheckBox active = new CheckBox("Đang bán");
        active.setSelected(existing == null || existing.isActive());
        Label err = new Label();
        err.getStyleClass().add("field-error");

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("foodItemSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> {
            err.setText("");
            if (foodBox.getValue() == null) { err.setText("Vui lòng chọn món."); return; }
            try {
                BigDecimal p = FormatUtil.parseMoney(price.getText());
                int st = Integer.parseInt(stock.getText().trim());
                if (p.compareTo(BigDecimal.ZERO) < 0 || (existing == null && st < 0)) {
                    err.setText("Giá và tồn kho không được âm.");
                    return;
                }
                FoodItem fi = existing != null ? existing : new FoodItem();
                fi.setFoodId(foodBox.getValue().getId());
                fi.setSize(size.getText().trim());
                fi.setPrice(p);
                if (existing == null) {
                    fi.setStockQuantity(st);
                }
                fi.setActive(active.isSelected());
                AsyncTask.runVoid(() -> {
                    AppServices.CATALOG.saveFoodItem(actor, fi);
                    if (existing != null && st != 0) {
                        AppServices.CATALOG.adjustFoodStock(actor, fi.getId(), st);
                    }
                }, () -> { UiHelper.toastSuccess("Đã lưu giá & tồn kho!"); d.close(); reload(); },
                        ex -> UiHelper.showError("Lỗi", ex));
            } catch (NumberFormatException ex) {
                err.setText("Giá hoặc tồn kho không hợp lệ.");
            }
        });
        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(new Label("Món *"), foodBox, new Label("Size (S / M / L / Combo...)"), size,
                new Label("Giá bán (VNĐ) *"), price, stockLbl, stock, active, err, act);
        showModal(d, box, 420, 410);
    }

    private void showModal(Stage d, VBox box, double w, double h) {
        Scene sc = new Scene(box, w, h);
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
