package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.app.MainApp;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AppConfig;
import com.cinema.util.AsyncTask;
import com.cinema.util.DatabaseManager;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.io.IOException;

/** Admin Settings view backed by FXML (/fxml/admin_settings.fxml): DB config, theme toggle, demo reset. */
public class AdminSettingsView {
    private final User actor;
    private final Parent root;

    @FXML private TextField urlField;
    @FXML private TextField userField;
    @FXML private PasswordField passwordField;
    @FXML private Label dbStatusLabel;
    @FXML private Button testConnBtn;
    @FXML private Button saveDbBtn;
    @FXML private Button darkThemeBtn;
    @FXML private Button lightThemeBtn;
    @FXML private Button resetDemoBtn;

    public AdminSettingsView(User actor) {
        this.actor = actor;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/admin_settings.fxml"));
            loader.setController(this);
            this.root = loader.load();
        } catch (IOException e) {
            throw new RuntimeException("Không thể tải giao diện cài đặt (/fxml/admin_settings.fxml): " + e.getMessage(), e);
        }
    }

    @FXML
    private void initialize() {
        AppConfig cfg = AppConfig.getInstance();
        urlField.setText(cfg.getDbUrl());
        userField.setText(cfg.getDbUser());
        passwordField.setText(cfg.getDbPassword());

        testConnBtn.setGraphic(UiHelper.icon(FontAwesomeSolid.PLUG, 13));
        saveDbBtn.setGraphic(UiHelper.icon(FontAwesomeSolid.SAVE, 13));
        darkThemeBtn.setGraphic(UiHelper.icon(FontAwesomeSolid.MOON, 13));
        lightThemeBtn.setGraphic(UiHelper.icon(FontAwesomeSolid.SUN, 13));
        resetDemoBtn.setGraphic(UiHelper.icon(FontAwesomeSolid.DATABASE, 13));
        resetDemoBtn.setId("resetDemoBtn");

        testConnBtn.setOnAction(e -> onTestConnection());
        saveDbBtn.setOnAction(e -> onSaveAndReconnect());
        darkThemeBtn.setOnAction(e -> applyTheme(true));
        lightThemeBtn.setOnAction(e -> applyTheme(false));
        resetDemoBtn.setOnAction(e -> onResetDemo());
        updateThemeButtons();
    }

    private void onTestConnection() {
        String url = urlField.getText().trim();
        String user = userField.getText().trim();
        String pw = passwordField.getText();
        dbStatusLabel.setText("Đang kiểm tra kết nối...");
        testConnBtn.setDisable(true);
        AsyncTask.run(() -> DatabaseManager.testConnection(url, user, pw),
                msg -> {
                    testConnBtn.setDisable(false);
                    dbStatusLabel.setText(msg);
                    if (msg.startsWith("Kết nối thành công")) {
                        UiHelper.toastSuccess(msg);
                    } else {
                        UiHelper.toastError(msg);
                    }
                },
                ex -> {
                    testConnBtn.setDisable(false);
                    dbStatusLabel.setText("Lỗi: " + ex.getMessage());
                    UiHelper.showError("Lỗi kiểm tra kết nối", ex);
                });
    }

    private void onSaveAndReconnect() {
        String url = urlField.getText().trim();
        String user = userField.getText().trim();
        String pw = passwordField.getText();
        if (url.isEmpty() || user.isEmpty()) {
            dbStatusLabel.setText("Vui lòng nhập JDBC URL và User.");
            return;
        }
        saveDbBtn.setDisable(true);
        dbStatusLabel.setText("Đang lưu cấu hình và kết nối lại...");
        AsyncTask.runVoid(() -> {
            AppConfig cfg = AppConfig.getInstance();
            cfg.setDbUrl(url);
            cfg.setDbUser(user);
            cfg.setDbPassword(pw);
            try {
                DatabaseManager.reinitialize(cfg);
            } catch (java.sql.SQLException ex) {
                throw new com.cinema.util.DataAccessException("Không thể kết nối CSDL: " + ex.getMessage(), ex);
            }
            cfg.save();
        }, () -> {
            saveDbBtn.setDisable(false);
            dbStatusLabel.setText("Đã lưu cấu hình và kết nối lại thành công!");
            UiHelper.toastSuccess("Đã lưu cấu hình và kết nối lại CSDL.");
        }, ex -> {
            saveDbBtn.setDisable(false);
            dbStatusLabel.setText("Không thể kết nối: " + ex.getMessage());
            UiHelper.showError("Lỗi kết nối CSDL", ex);
        });
    }

    private void applyTheme(boolean dark) {
        MainApp.getInstance().applyTheme(dark);
        AppConfig.getInstance().save();
        updateThemeButtons();
        UiHelper.toastInfo("Đã chuyển sang giao diện " + (dark ? "Tối" : "Sáng") + ".");
    }

    private void updateThemeButtons() {
        boolean dark = AppConfig.getInstance().isDarkTheme();
        darkThemeBtn.getStyleClass().removeAll("btn-primary", "btn-secondary");
        lightThemeBtn.getStyleClass().removeAll("btn-primary", "btn-secondary");
        darkThemeBtn.getStyleClass().add(dark ? "btn-primary" : "btn-secondary");
        lightThemeBtn.getStyleClass().add(dark ? "btn-secondary" : "btn-primary");
    }

    private void onResetDemo() {
        boolean ok = UiHelper.confirm(root.getScene().getWindow(),
                "Xác nhận nạp lại dữ liệu demo",
                "CẢNH BÁO: Toàn bộ đơn vé, phim, rạp, suất chiếu và tài khoản hiện tại trong database sẽ bị XÓA và thay bằng dữ liệu demo mới.\n\nBạn có chắc chắn muốn tiếp tục?",
                "Xóa & nạp lại demo",
                true);
        if (!ok) return;
        resetDemoBtn.setDisable(true);
        AsyncTask.runVoid(() -> AppServices.SEED.resetDemoData(actor),
                () -> {
                    resetDemoBtn.setDisable(false);
                    UiHelper.toastSuccess("Đã nạp lại toàn bộ dữ liệu demo thành công!");
                },
                ex -> {
                    resetDemoBtn.setDisable(false);
                    UiHelper.showError("Lỗi nạp lại dữ liệu demo", ex);
                });
    }

    public Parent getRoot() {
        return root;
    }
}
