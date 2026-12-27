package com.cinema.ui;

import com.cinema.app.AppServices;
import com.cinema.app.MainApp;
import com.cinema.model.User;
import com.cinema.security.SessionContext;
import com.cinema.util.AppConfig;
import com.cinema.util.AsyncTask;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.function.Consumer;

/** Account profile, password change, theme toggle, and logout view. */
public class AccountView {
    private final ScrollPane root;

    public AccountView(User user, Consumer<User> onUserUpdated, Runnable onLogout) {
        VBox content = new VBox(18);
        content.setPadding(new Insets(24));
        content.setMaxWidth(760);

        // Profile Card
        VBox profileCard = new VBox(14);
        profileCard.getStyleClass().add("card");
        Label pTitle = new Label("Thông tin cá nhân");
        pTitle.getStyleClass().add("section-title");

        TextField usernameField = new TextField(user.getUsername());
        usernameField.setDisable(true);
        TextField roleField = new TextField(user.getRole().getDisplayName()
                + (user.getStaffCinemaName() != null ? " — " + user.getStaffCinemaName() : ""));
        roleField.setDisable(true);

        TextField fullNameField = new TextField(user.getFullName() != null ? user.getFullName() : "");
        fullNameField.setId("accFullName");
        TextField emailField = new TextField(user.getEmail() != null ? user.getEmail() : "");
        emailField.setId("accEmail");
        TextField phoneField = new TextField(user.getPhone() != null ? user.getPhone() : "");
        phoneField.setId("accPhone");
        Label pErr = new Label();
        pErr.getStyleClass().add("field-error");

        Button saveProfileBtn = UiHelper.primaryBtn("Lưu hồ sơ", FontAwesomeSolid.SAVE);
        saveProfileBtn.setId("accSaveProfileBtn");
        saveProfileBtn.setOnAction(e -> {
            pErr.setText("");
            saveProfileBtn.setDisable(true);
            AsyncTask.run(() -> AppServices.AUTH.updateProfile(
                    user, fullNameField.getText(), emailField.getText(), phoneField.getText()),
                    updated -> {
                        saveProfileBtn.setDisable(false);
                        SessionContext.setCurrentUser(updated);
                        if (onUserUpdated != null) onUserUpdated.accept(updated);
                        UiHelper.toastSuccess("Đã cập nhật thông tin tài khoản.");
                    }, ex -> {
                        saveProfileBtn.setDisable(false);
                        pErr.setText(UiHelper.friendlyErrorMessage(ex));
                    });
        });

        HBox row1 = new HBox(14, grow(labeled("Tên đăng nhập", usernameField)), grow(labeled("Vai trò", roleField)));
        HBox row2 = new HBox(14, grow(labeled("Họ và tên", fullNameField)), grow(labeled("Số điện thoại", phoneField)));
        profileCard.getChildren().addAll(pTitle, row1, row2, labeled("Email", emailField), pErr, saveProfileBtn);

        // Password Card
        VBox pwCard = new VBox(14);
        pwCard.getStyleClass().add("card");
        Label pwTitle = new Label("Đổi mật khẩu");
        pwTitle.getStyleClass().add("section-title");

        PasswordField curPw = new PasswordField();
        curPw.setId("accCurPw");
        PasswordField newPw = new PasswordField();
        newPw.setId("accNewPw");
        PasswordField cfmPw = new PasswordField();
        cfmPw.setId("accCfmPw");
        Label pwErr = new Label();
        pwErr.getStyleClass().add("field-error");

        Button changePwBtn = UiHelper.primaryBtn("Cập nhật mật khẩu", FontAwesomeSolid.KEY);
        changePwBtn.setId("accChangePwBtn");
        changePwBtn.setOnAction(e -> {
            pwErr.setText("");
            changePwBtn.setDisable(true);
            AsyncTask.runVoid(() -> AppServices.AUTH.changePassword(
                    user, curPw.getText(), newPw.getText(), cfmPw.getText()),
                    () -> {
                        changePwBtn.setDisable(false);
                        curPw.clear();
                        newPw.clear();
                        cfmPw.clear();
                        UiHelper.toastSuccess("Đổi mật khẩu thành công.");
                    }, ex -> {
                        changePwBtn.setDisable(false);
                        pwErr.setText(UiHelper.friendlyErrorMessage(ex));
                    });
        });

        pwCard.getChildren().addAll(pwTitle,
                labeled("Mật khẩu hiện tại", curPw),
                new HBox(14, grow(labeled("Mật khẩu mới (8–100 ký tự)", newPw)), grow(labeled("Xác nhận mật khẩu mới", cfmPw))),
                pwErr, changePwBtn);

        // Preferences & logout
        VBox prefCard = new VBox(12);
        prefCard.getStyleClass().add("card");
        Label prefTitle = new Label("Giao diện & Phiên đăng nhập");
        prefTitle.getStyleClass().add("section-title");

        CheckBox darkToggle = new CheckBox("Sử dụng giao diện tối (Dark Mode)");
        darkToggle.setSelected(AppConfig.getInstance().isDarkTheme());
        darkToggle.setOnAction(e -> {
            MainApp.getInstance().applyTheme(darkToggle.isSelected());
            AppConfig.getInstance().save();
        });

        Button logoutBtn = UiHelper.dangerBtn("Đăng xuất", FontAwesomeSolid.SIGN_OUT_ALT);
        logoutBtn.setOnAction(e -> {
            if (onLogout != null) onLogout.run();
        });

        prefCard.getChildren().addAll(prefTitle, darkToggle, logoutBtn);

        content.getChildren().addAll(profileCard, pwCard, prefCard);

        root = new ScrollPane(content);
        root.setFitToWidth(true);
    }

    private VBox labeled(String text, javafx.scene.Node field) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: 600; -fx-font-size: 12.5px;");
        return new VBox(5, l, field);
    }

    private VBox grow(VBox v) {
        javafx.scene.layout.HBox.setHgrow(v, javafx.scene.layout.Priority.ALWAYS);
        return v;
    }

    public Parent getRoot() {
        return root;
    }
}
