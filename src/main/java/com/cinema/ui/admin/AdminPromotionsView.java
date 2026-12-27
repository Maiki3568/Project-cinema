package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Promotion;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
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

/** Admin CRUD screen for Promotion codes (applies to ticket subtotal only). */
public class AdminPromotionsView {
    private final VBox root;
    private final User actor;
    private final TextField searchField = new TextField();
    private final TableView<Promotion> table = new TableView<>();

    public AdminPromotionsView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Tìm theo mã khuyến mãi...");
        searchField.setPrefWidth(260);
        searchField.setOnAction(e -> load());
        Button searchBtn = UiHelper.secondaryBtn("Tìm kiếm", FontAwesomeSolid.SEARCH);
        searchBtn.setOnAction(e -> load());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm mã khuyến mãi", FontAwesomeSolid.PLUS);
        addBtn.setId("adminAddPromoBtn");
        addBtn.setOnAction(e -> openDialog(null));
        bar.getChildren().addAll(searchField, searchBtn, sp, addBtn);

        VBox card = new VBox(10);
        card.getStyleClass().add("card");
        VBox.setVgrow(card, Priority.ALWAYS);
        setupTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        card.getChildren().add(table);

        root.getChildren().addAll(bar, card);
        load();
    }

    private void setupTable() {
        table.setId("adminPromosTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Promotion, String> cCode = new TableColumn<>("Mã khuyến mãi");
        cCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCode()));

        TableColumn<Promotion, String> cPct = new TableColumn<>("Giảm giá (trên vé)");
        cPct.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getDiscountPercentage().stripTrailingZeros().toPlainString() + "%"));

        TableColumn<Promotion, String> cExp = new TableColumn<>("Hạn sử dụng");
        cExp.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.date(d.getValue().getExpiryDate())));

        TableColumn<Promotion, Promotion> cStatus = new TableColumn<>("Tình trạng");
        cStatus.setMaxWidth(150);
        cStatus.setCellValueFactory(d -> new javafx.beans.property.SimpleObjectProperty<>(d.getValue()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Promotion p, boolean empty) {
                super.updateItem(p, empty);
                if (empty || p == null) { setGraphic(null); return; }
                Label badge;
                if (!p.isActive()) {
                    badge = new Label("Đã tắt");
                    badge.getStyleClass().addAll("badge", "badge-cancelled");
                } else if (p.isValidToday()) {
                    badge = new Label("Đang áp dụng");
                    badge.getStyleClass().addAll("badge", "badge-paid");
                } else {
                    badge = new Label("Hết hạn");
                    badge.getStyleClass().addAll("badge", "badge-expired");
                }
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Promotion, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(185);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button edit = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggle = UiHelper.dangerBtn("Tắt", FontAwesomeSolid.BAN);
            final HBox b = new HBox(6, edit, toggle);
            {
                edit.getStyleClass().add("btn-sm");
                toggle.getStyleClass().add("btn-sm");
                edit.setOnAction(e -> openDialog(getTableView().getItems().get(getIndex())));
                toggle.setOnAction(e -> {
                    Promotion p = getTableView().getItems().get(getIndex());
                    boolean next = !p.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "bật" : "tắt") + " mã '" + p.getCode() + "'?",
                            next ? "Bật mã" : "Tắt mã", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setPromotionActive(actor, p.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật mã khuyến mãi."); load(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Promotion p = getTableView().getItems().get(getIndex());
                edit.setId("editPromoBtn-" + p.getId());
                toggle.setId("togglePromoBtn-" + p.getId());
                toggle.setText(p.isActive() ? "Tắt" : "Bật");
                toggle.getStyleClass().removeAll("btn-danger", "btn-success");
                toggle.getStyleClass().add(p.isActive() ? "btn-danger" : "btn-success");
                setGraphic(b);
            }
        });

        table.getColumns().addAll(cCode, cPct, cExp, cStatus, cAct);
        table.setPlaceholder(new Label("Chưa có mã khuyến mãi nào."));
    }

    private void load() {
        AsyncTask.run(() -> AppServices.CATALOG.listPromotions(actor, searchField.getText()),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải khuyến mãi", ex));
    }

    private void openDialog(Promotion existing) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle(existing == null ? "Thêm mã khuyến mãi" : "Sửa mã khuyến mãi");

        VBox box = new VBox(10);
        box.setPadding(new Insets(18));

        TextField code = new TextField(existing != null ? existing.getCode() : "");
        code.setId("promoCodeField");
        code.setPromptText("VD: GIAM15");
        TextField pct = new TextField(existing != null ? existing.getDiscountPercentage().stripTrailingZeros().toPlainString() : "10");
        pct.setId("promoPctField");
        pct.setPromptText("1 - 100");
        DatePicker exp = new DatePicker(existing != null ? existing.getExpiryDate() : LocalDate.now().plusDays(30));
        exp.setMaxWidth(Double.MAX_VALUE);
        CheckBox active = new CheckBox("Kích hoạt mã khuyến mãi");
        active.setSelected(existing == null || existing.isActive());
        Label err = new Label();
        err.getStyleClass().add("field-error");

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("promoSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> {
            err.setText("");
            String c = code.getText().trim().toUpperCase();
            if (c.isEmpty()) { err.setText("Vui lòng nhập mã khuyến mãi."); return; }
            try {
                BigDecimal percent = new BigDecimal(pct.getText().trim());
                if (percent.compareTo(BigDecimal.ZERO) <= 0 || percent.compareTo(BigDecimal.valueOf(100)) > 0) {
                    err.setText("Phần trăm giảm giá phải từ 1 đến 100.");
                    return;
                }
                if (exp.getValue() == null) { err.setText("Vui lòng chọn hạn sử dụng."); return; }
                Promotion p = existing != null ? existing : new Promotion();
                p.setCode(c);
                p.setDiscountPercentage(percent);
                p.setExpiryDate(exp.getValue());
                p.setActive(active.isSelected());
                save.setDisable(true);
                AsyncTask.runVoid(() -> AppServices.CATALOG.savePromotion(actor, p),
                        () -> { UiHelper.toastSuccess("Đã lưu mã khuyến mãi!"); d.close(); load(); },
                        ex -> { save.setDisable(false); err.setText(ex.getMessage()); });
            } catch (NumberFormatException ex) {
                err.setText("Phần trăm giảm giá không hợp lệ.");
            }
        });

        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(new Label("Mã khuyến mãi *"), code,
                new Label("Phần trăm giảm giá (%) * — chỉ áp dụng trên tiền vé"), pct,
                new Label("Ngày hết hạn (dùng đến hết ngày) *"), exp,
                active, err, act);

        Scene sc = new Scene(box, 420, 360);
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
