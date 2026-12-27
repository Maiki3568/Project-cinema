package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.User;
import com.cinema.model.UserRole;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.List;

/** Admin User management: change role, lock/unlock accounts, and reset passwords. */
public class AdminUsersView {
    private final VBox root;
    private final User actor;
    private final TextField searchField = new TextField();
    private final ComboBox<UserRole> roleFilter = new ComboBox<>();
    private final TableView<User> table = new TableView<>();
    private List<User> allUsers = List.of();

    public AdminUsersView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        searchField.setId("adminUsersSearch");
        searchField.setPromptText("Tìm username, họ tên, email, SĐT...");
        searchField.setPrefWidth(290);
        searchField.setOnAction(e -> load());
        roleFilter.setPromptText("Tất cả vai trò");
        roleFilter.getItems().add(null);
        roleFilter.getItems().addAll(UserRole.values());
        roleFilter.setOnAction(e -> applyFilter());
        Button searchBtn = UiHelper.secondaryBtn("Tìm kiếm", FontAwesomeSolid.SEARCH);
        searchBtn.setId("adminUsersSearchBtn");
        searchBtn.setOnAction(e -> load());
        bar.getChildren().addAll(searchField, roleFilter, searchBtn);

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
        table.setId("adminUsersTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<User, Number> cId = new TableColumn<>("ID");
        cId.setMaxWidth(60);
        cId.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getId()));
        TableColumn<User, String> cUser = new TableColumn<>("Tên đăng nhập");
        cUser.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getUsername()));
        TableColumn<User, String> cName = new TableColumn<>("Họ tên");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDisplayName()));
        TableColumn<User, String> cEmail = new TableColumn<>("Email");
        cEmail.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getEmail()));
        TableColumn<User, String> cPhone = new TableColumn<>("SĐT");
        cPhone.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPhone() != null ? d.getValue().getPhone() : ""));
        TableColumn<User, UserRole> cRole = new TableColumn<>("Vai trò");
        cRole.setMaxWidth(145);
        cRole.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().getRole()));
        cRole.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(UserRole r, boolean empty) {
                super.updateItem(r, empty);
                if (empty || r == null) { setGraphic(null); return; }
                Label badge = new Label(r.getDisplayName());
                String cls = switch (r) {
                    case ADMIN -> "badge-t18";
                    case STAFF -> "badge-k";
                    case VIP_CUSTOMER -> "badge-gold";
                    default -> "badge-paid";
                };
                badge.getStyleClass().addAll("badge", cls);
                setGraphic(badge);
                setAlignment(Pos.CENTER);
            }
        });
        TableColumn<User, Boolean> cSt = new TableColumn<>("Trạng thái");
        cSt.setMaxWidth(115);
        cSt.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cSt.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean act, boolean empty) {
                super.updateItem(act, empty);
                setGraphic(empty || act == null ? null : UiHelper.activeBadge(act, "Hoạt động", "Đã khóa"));
                setAlignment(Pos.CENTER);
            }
        });
        TableColumn<User, String> cCreated = new TableColumn<>("Ngày tạo");
        cCreated.setMaxWidth(110);
        cCreated.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateFromDateTime(d.getValue().getCreatedAt())));
        TableColumn<User, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(275);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button roleBtn = UiHelper.secondaryBtn("Vai trò", FontAwesomeSolid.USER_TAG);
            final Button pwBtn = UiHelper.secondaryBtn("Đặt MK", FontAwesomeSolid.KEY);
            final Button lockBtn = UiHelper.dangerBtn("Khóa", FontAwesomeSolid.LOCK);
            final HBox b = new HBox(6, roleBtn, pwBtn, lockBtn);
            {
                roleBtn.getStyleClass().add("btn-sm");
                pwBtn.getStyleClass().add("btn-sm");
                lockBtn.getStyleClass().add("btn-sm");
                roleBtn.setOnAction(e -> openRoleDialog(getTableView().getItems().get(getIndex())));
                pwBtn.setOnAction(e -> openResetPwDialog(getTableView().getItems().get(getIndex())));
                lockBtn.setOnAction(e -> {
                    User u = getTableView().getItems().get(getIndex());
                    boolean next = !u.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "mở khóa" : "khóa") + " tài khoản '" + u.getUsername() + "'?",
                            next ? "Mở khóa" : "Khóa", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setUserActive(actor, u.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật trạng thái tài khoản."); load(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                User u = getTableView().getItems().get(getIndex());
                roleBtn.setId("userRoleBtn-" + u.getUsername());
                pwBtn.setId("userPwBtn-" + u.getUsername());
                lockBtn.setId("userLockBtn-" + u.getUsername());
                lockBtn.setText(u.isActive() ? "Khóa" : "Mở");
                lockBtn.getStyleClass().removeAll("btn-danger", "btn-success");
                lockBtn.getStyleClass().add(u.isActive() ? "btn-danger" : "btn-success");
                setGraphic(b);
            }
        });

        table.getColumns().addAll(cId, cUser, cName, cEmail, cPhone, cRole, cSt, cCreated, cAct);
        table.setPlaceholder(new Label("Không tìm thấy người dùng nào."));
    }

    private void load() {
        AsyncTask.run(() -> AppServices.CATALOG.listUsers(actor, searchField.getText()),
                list -> {
                    allUsers = list;
                    applyFilter();
                }, ex -> UiHelper.showError("Lỗi tải người dùng", ex));
    }

    private void applyFilter() {
        UserRole rf = roleFilter.getValue();
        table.getItems().setAll(allUsers.stream()
                .filter(u -> rf == null || u.getRole() == rf)
                .toList());
    }

    private void openRoleDialog(User u) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle("Đổi vai trò — " + u.getUsername());
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        ComboBox<UserRole> rb = new ComboBox<>();
        rb.setId("userRoleCombo");
        rb.getItems().addAll(UserRole.values());
        rb.setValue(u.getRole());
        rb.setMaxWidth(Double.MAX_VALUE);
        Button save = UiHelper.primaryBtn("Cập nhật", FontAwesomeSolid.SAVE);
        save.setId("userRoleSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> AsyncTask.runVoid(() -> AppServices.CATALOG.updateUserRole(actor, u.getId(), rb.getValue()),
                () -> { UiHelper.toastSuccess("Đã đổi vai trò tài khoản."); d.close(); load(); },
                ex -> UiHelper.showError("Lỗi", ex)));
        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(new Label("Tài khoản: " + u.getUsername()), new Label("Chọn vai trò mới:"), rb, act);
        showModal(d, box, 360, 210);
    }

    private void openResetPwDialog(User u) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle("Đặt lại mật khẩu — " + u.getUsername());
        VBox box = new VBox(10);
        box.setPadding(new Insets(18));
        PasswordField pw1 = new PasswordField();
        pw1.setId("userPw1Field");
        pw1.setPromptText("Mật khẩu mới (8–100 ký tự)");
        PasswordField pw2 = new PasswordField();
        pw2.setId("userPw2Field");
        pw2.setPromptText("Nhập lại mật khẩu mới");
        Label err = new Label();
        err.getStyleClass().add("field-error");
        Button save = UiHelper.primaryBtn("Đặt lại mật khẩu", FontAwesomeSolid.KEY);
        save.setId("userPwSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> {
            err.setText("");
            if (pw1.getText().length() < 8 || pw1.getText().length() > 100) {
                err.setText("Mật khẩu phải từ 8 đến 100 ký tự.");
                return;
            }
            if (!pw1.getText().equals(pw2.getText())) {
                err.setText("Mật khẩu xác nhận không khớp.");
                return;
            }
            AsyncTask.runVoid(() -> AppServices.CATALOG.resetUserPassword(actor, u.getId(), pw1.getText()),
                    () -> { UiHelper.toastSuccess("Đã đặt lại mật khẩu cho " + u.getUsername()); d.close(); },
                    ex -> err.setText(ex.getMessage()));
        });
        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(new Label("Mật khẩu mới *"), pw1, new Label("Xác nhận mật khẩu *"), pw2, err, act);
        showModal(d, box, 380, 260);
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
