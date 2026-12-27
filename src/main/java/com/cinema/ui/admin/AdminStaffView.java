package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Cinema;
import com.cinema.model.Staff;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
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
import javafx.scene.control.PasswordField;
import javafx.scene.control.Separator;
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

import java.util.ArrayList;
import java.util.List;

/** Admin CRUD screen for Staff profiles, cinema assignments, and STAFF login account creation. */
public class AdminStaffView {
    private final VBox root;
    private final User actor;
    private final TextField searchField = new TextField();
    private final TableView<Staff> table = new TableView<>();
    private List<Cinema> cinemas = new ArrayList<>();

    public AdminStaffView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Tìm theo họ tên, tài khoản, email, SĐT...");
        searchField.setPrefWidth(300);
        searchField.setOnAction(e -> load());
        Button searchBtn = UiHelper.secondaryBtn("Tìm kiếm", FontAwesomeSolid.SEARCH);
        searchBtn.setOnAction(e -> load());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm nhân viên", FontAwesomeSolid.USER_PLUS);
        addBtn.setId("adminAddStaffBtn");
        addBtn.setOnAction(e -> openDialog(null));
        bar.getChildren().addAll(searchField, searchBtn, sp, addBtn);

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
        AsyncTask.run(() -> AppServices.CATALOG.listCinemas(true),
                list -> { cinemas = list; load(); },
                ex -> load());
    }

    private void setupTable() {
        table.setId("adminStaffTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Staff, String> cName = new TableColumn<>("Họ tên");
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFullName()));
        TableColumn<Staff, String> cUser = new TableColumn<>("Tài khoản");
        cUser.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getUsername() != null ? d.getValue().getUsername() : "—"));
        TableColumn<Staff, String> cCin = new TableColumn<>("Rạp làm việc");
        cCin.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCinemaName() != null ? d.getValue().getCinemaName() : "—"));
        TableColumn<Staff, String> cRole = new TableColumn<>("Vị trí");
        cRole.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRole() != null ? d.getValue().getRole() : "—"));
        TableColumn<Staff, String> cEmail = new TableColumn<>("Email");
        cEmail.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getEmail() != null ? d.getValue().getEmail() : ""));
        TableColumn<Staff, String> cPhone = new TableColumn<>("SĐT");
        cPhone.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPhone() != null ? d.getValue().getPhone() : ""));
        TableColumn<Staff, Boolean> cSt = new TableColumn<>("Trạng thái");
        cSt.setMaxWidth(120);
        cSt.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cSt.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean act, boolean empty) {
                super.updateItem(act, empty);
                setGraphic(empty || act == null ? null : UiHelper.activeBadge(act, "Đang làm", "Đã nghỉ"));
                setAlignment(Pos.CENTER);
            }
        });
        TableColumn<Staff, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(185);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button edit = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggle = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox b = new HBox(6, edit, toggle);
            {
                edit.getStyleClass().add("btn-sm");
                toggle.getStyleClass().add("btn-sm");
                edit.setOnAction(e -> openDialog(getTableView().getItems().get(getIndex())));
                toggle.setOnAction(e -> {
                    Staff s = getTableView().getItems().get(getIndex());
                    boolean next = !s.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "kích hoạt lại" : "ngừng hoạt động") + " nhân viên '" + s.getFullName() + "'?",
                            next ? "Kích hoạt" : "Ngừng", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setStaffActive(actor, s.getId(), next),
                            () -> { UiHelper.toastSuccess("Đã cập nhật nhân viên."); load(); },
                            ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Staff s = getTableView().getItems().get(getIndex());
                edit.setId("editStaffBtn-" + s.getId());
                toggle.setId("toggleStaffBtn-" + s.getId());
                toggle.setText(s.isActive() ? "Ngừng" : "Mở lại");
                toggle.getStyleClass().removeAll("btn-danger", "btn-success");
                toggle.getStyleClass().add(s.isActive() ? "btn-danger" : "btn-success");
                setGraphic(b);
            }
        });

        table.getColumns().addAll(cName, cUser, cCin, cRole, cEmail, cPhone, cSt, cAct);
        table.setPlaceholder(new Label("Chưa có hồ sơ nhân viên nào."));
    }

    private void load() {
        AsyncTask.run(() -> AppServices.CATALOG.listStaff(actor, searchField.getText()),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải nhân viên", ex));
    }

    private void openDialog(Staff existing) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle(existing == null ? "Thêm nhân viên" : "Sửa hồ sơ nhân viên");

        VBox box = new VBox(9);
        box.setPadding(new Insets(18));

        TextField name = new TextField(existing != null ? existing.getFullName() : "");
        name.setId("staffNameField");
        ComboBox<Cinema> cinBox = new ComboBox<>();
        cinBox.getItems().addAll(cinemas);
        cinBox.setMaxWidth(Double.MAX_VALUE);
        if (existing != null && existing.getCinemaId() != null) {
            cinemas.stream().filter(c -> c.getId() == existing.getCinemaId()).findFirst().ifPresent(cinBox::setValue);
        } else if (!cinemas.isEmpty()) {
            cinBox.setValue(cinemas.get(0));
        }

        ComboBox<String> roleField = new ComboBox<>();
        roleField.setEditable(true);
        roleField.getItems().addAll("Thu ngân", "Soát vé", "Quản lý ca", "Hỗ trợ khách hàng");
        roleField.setValue(existing != null && existing.getRole() != null ? existing.getRole() : "Thu ngân");
        roleField.setMaxWidth(Double.MAX_VALUE);

        TextField email = new TextField(existing != null && existing.getEmail() != null ? existing.getEmail() : "");
        email.setId("staffEmailField");
        TextField phone = new TextField(existing != null && existing.getPhone() != null ? existing.getPhone() : "");
        phone.setId("staffPhoneField");
        CheckBox active = new CheckBox("Đang làm việc");
        active.setSelected(existing == null || existing.isActive());

        TextField newUsername = new TextField();
        newUsername.setId("staffUserField");
        newUsername.setPromptText("Để trống nếu chỉ tạo hồ sơ (≥ 5 ký tự)");
        PasswordField newPassword = new PasswordField();
        newPassword.setId("staffPassField");
        newPassword.setPromptText("Mật khẩu ≥ 8 ký tự");

        Label err = new Label();
        err.getStyleClass().add("field-error");
        err.setWrapText(true);

        box.getChildren().addAll(
                new Label("Họ tên *"), name,
                new Label("Rạp làm việc"), cinBox,
                new Label("Vị trí / chức vụ"), roleField,
                new Label("Email"), email,
                new Label("Số điện thoại"), phone,
                active
        );
        if (existing == null) {
            box.getChildren().addAll(
                    new Separator(),
                    new Label("Tài khoản đăng nhập STAFF (tùy chọn)"),
                    newUsername,
                    newPassword
            );
        }

        Button save = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        save.setId("staffSaveBtn");
        Button cancel = UiHelper.secondaryBtn("Hủy", null);
        cancel.setOnAction(e -> d.close());
        save.setOnAction(e -> {
            err.setText("");
            if (name.getText().trim().isEmpty()) { err.setText("Vui lòng nhập họ tên nhân viên."); return; }
            Staff s = existing != null ? existing : new Staff();
            s.setFullName(name.getText().trim());
            s.setCinemaId(cinBox.getValue() != null ? cinBox.getValue().getId() : null);
            s.setRole(roleField.getEditor().getText().trim());
            s.setEmail(email.getText().trim());
            s.setPhone(phone.getText().trim());
            s.setActive(active.isSelected());

            String u = existing == null ? newUsername.getText().trim() : null;
            String pw = existing == null ? newPassword.getText() : null;
            save.setDisable(true);
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveStaff(actor, s, u, pw),
                    () -> { UiHelper.toastSuccess("Đã lưu hồ sơ nhân viên!"); d.close(); load(); },
                    ex -> { save.setDisable(false); err.setText(ex.getMessage()); });
        });

        HBox act = new HBox(10, cancel, save);
        act.setAlignment(Pos.CENTER_RIGHT);
        box.getChildren().addAll(err, act);

        Scene sc = new Scene(box, 450, existing == null ? 550 : 430);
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
