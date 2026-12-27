package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.model.Genre;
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
import javafx.scene.control.Label;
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

/** Admin CRUD screen for movie genres. */
public class AdminGenresView {
    private final VBox root;
    private final User actor;
    private final TextField searchField = new TextField();
    private final TableView<Genre> table = new TableView<>();

    public AdminGenresView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Tìm theo tên hoặc mô tả thể loại...");
        searchField.setPrefWidth(300);
        searchField.setOnAction(e -> load());
        Button searchBtn = UiHelper.secondaryBtn("Tìm kiếm", FontAwesomeSolid.SEARCH);
        searchBtn.setOnAction(e -> load());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button addBtn = UiHelper.primaryBtn("Thêm thể loại", FontAwesomeSolid.PLUS);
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
        table.setId("adminGenresTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<Genre, Number> cId = new TableColumn<>("ID");
        cId.setMaxWidth(70);
        cId.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().getId()));

        TableColumn<Genre, String> cName = new TableColumn<>("Tên thể loại");
        cName.setMinWidth(180);
        cName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));

        TableColumn<Genre, String> cDesc = new TableColumn<>("Mô tả");
        cDesc.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getDescription() != null ? d.getValue().getDescription() : ""));

        TableColumn<Genre, Boolean> cStatus = new TableColumn<>("Trạng thái");
        cStatus.setMaxWidth(130);
        cStatus.setCellValueFactory(d -> new SimpleObjectProperty<>(d.getValue().isActive()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(Boolean active, boolean empty) {
                super.updateItem(active, empty);
                setGraphic(empty || active == null ? null : UiHelper.activeBadge(active, "Hoạt động", "Ngừng"));
                setAlignment(Pos.CENTER);
            }
        });

        TableColumn<Genre, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(190);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button editBtn = UiHelper.secondaryBtn("Sửa", FontAwesomeSolid.EDIT);
            final Button toggleBtn = UiHelper.dangerBtn("Ngừng", FontAwesomeSolid.BAN);
            final HBox box = new HBox(6, editBtn, toggleBtn);
            {
                editBtn.getStyleClass().add("btn-sm");
                toggleBtn.getStyleClass().add("btn-sm");
                editBtn.setOnAction(e -> openDialog(getTableView().getItems().get(getIndex())));
                toggleBtn.setOnAction(e -> {
                    Genre g = getTableView().getItems().get(getIndex());
                    boolean next = !g.isActive();
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận",
                            "Bạn chắc chắn muốn " + (next ? "kích hoạt lại" : "ngừng hoạt động") + " thể loại '" + g.getName() + "'?",
                            next ? "Kích hoạt" : "Ngừng", !next)) return;
                    AsyncTask.runVoid(() -> AppServices.CATALOG.setGenreActive(actor, g.getId(), next),
                            () -> {
                                UiHelper.toastSuccess("Đã cập nhật thể loại.");
                                load();
                            }, ex -> UiHelper.showError("Lỗi", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Genre g = getTableView().getItems().get(getIndex());
                editBtn.setId("editGenreBtn-" + g.getId());
                toggleBtn.setId("toggleGenreBtn-" + g.getId());
                toggleBtn.setText(g.isActive() ? "Ngừng" : "Mở lại");
                toggleBtn.getStyleClass().removeAll("btn-danger", "btn-success");
                toggleBtn.getStyleClass().add(g.isActive() ? "btn-danger" : "btn-success");
                setGraphic(box);
            }
        });

        table.getColumns().addAll(cId, cName, cDesc, cStatus, cAct);
        table.setPlaceholder(new Label("Chưa có thể loại nào."));
    }

    private void load() {
        String kw = searchField.getText();
        AsyncTask.run(() -> (kw == null || kw.isBlank())
                        ? AppServices.CATALOG.listGenres(true)
                        : AppServices.CATALOG.searchGenres(kw),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải thể loại", ex));
    }

    private void openDialog(Genre existing) {
        Stage dialog = new Stage();
        dialog.initOwner(root.getScene().getWindow());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle(existing == null ? "Thêm thể loại" : "Sửa thể loại");

        VBox box = new VBox(10);
        box.setPadding(new Insets(20));

        TextField nameField = new TextField(existing != null ? existing.getName() : "");
        nameField.setId("genreNameField");
        nameField.setPromptText("Ví dụ: Hành động, Hài...");
        Label errLbl = new Label();
        errLbl.getStyleClass().add("field-error");

        TextArea descArea = new TextArea(existing != null && existing.getDescription() != null ? existing.getDescription() : "");
        descArea.setId("genreDescArea");
        descArea.setPrefRowCount(3);
        descArea.setWrapText(true);
        CheckBox activeChk = new CheckBox("Đang hoạt động");
        activeChk.setSelected(existing == null || existing.isActive());

        Button saveBtn = UiHelper.primaryBtn("Lưu", FontAwesomeSolid.SAVE);
        saveBtn.setId("genreSaveBtn");
        Button cancelBtn = UiHelper.secondaryBtn("Hủy", null);
        cancelBtn.setOnAction(e -> dialog.close());
        saveBtn.setOnAction(e -> {
            errLbl.setText("");
            String name = nameField.getText().trim();
            if (name.isEmpty()) {
                errLbl.setText("Tên thể loại không được để trống.");
                return;
            }
            Genre g = existing != null ? existing : new Genre();
            g.setName(name);
            g.setDescription(descArea.getText().trim());
            g.setActive(activeChk.isSelected());
            saveBtn.setDisable(true);
            AsyncTask.runVoid(() -> AppServices.CATALOG.saveGenre(actor, g),
                    () -> {
                        UiHelper.toastSuccess("Đã lưu thể loại!");
                        dialog.close();
                        load();
                    }, ex -> {
                        saveBtn.setDisable(false);
                        UiHelper.showError("Lỗi lưu thể loại", ex);
                    });
        });

        HBox actions = new HBox(10, cancelBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        box.getChildren().addAll(new Label("Tên thể loại *"), nameField, errLbl,
                new Label("Mô tả"), descArea, activeChk, actions);

        Scene scene = new Scene(box, 420, 320);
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
