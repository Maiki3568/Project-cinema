package com.cinema.ui;

import com.cinema.util.AppConfig;
import com.cinema.util.AsyncTask;
import com.cinema.util.DatabaseManager;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

/** Startup recovery screen shown when MySQL connection fails. */
public class DbConfigView {
    private final VBox root;

    public DbConfigView(String errorMessage, Runnable onConnected) {
        AppConfig cfg = AppConfig.getInstance();

        root = new VBox(18);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(36));

        VBox card = new VBox(14);
        card.getStyleClass().add("card");
        card.setMaxWidth(580);
        card.setPadding(new Insets(28));

        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getChildren().add(UiHelper.icon(FontAwesomeSolid.DATABASE, 28, Color.web("#e53946")));
        VBox titleBox = new VBox(2);
        Label title = new Label("Cấu hình kết nối MySQL");
        title.getStyleClass().add("page-title");
        Label sub = new Label("Không thể kết nối cơ sở dữ liệu. Vui lòng kiểm tra và nhập lại thông tin kết nối.");
        sub.getStyleClass().add("muted-text");
        sub.setWrapText(true);
        titleBox.getChildren().addAll(title, sub);
        head.getChildren().add(titleBox);

        Label errLabel = new Label(errorMessage != null ? errorMessage : "");
        errLabel.getStyleClass().add("field-error");
        errLabel.setWrapText(true);

        TextField urlField = new TextField(cfg.getDbUrl());
        urlField.setPromptText("jdbc:mysql://localhost:3306/cinema_desktop?...");
        TextField userField = new TextField(cfg.getDbUser());
        userField.setPromptText("root");
        PasswordField passField = new PasswordField();
        passField.setText(cfg.getDbPassword());
        passField.setPromptText("Mật khẩu (để trống nếu không có)");

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);

        Button testBtn = UiHelper.secondaryBtn("Kiểm tra kết nối", FontAwesomeSolid.PLUG);
        Button saveBtn = UiHelper.primaryBtn("Lưu & Kết nối lại", FontAwesomeSolid.CHECK);

        testBtn.setOnAction(e -> {
            statusLabel.setText("Đang kiểm tra kết nối...");
            statusLabel.setStyle("-fx-text-fill: #94a3b8;");
            AsyncTask.run(() -> DatabaseManager.testConnection(
                    urlField.getText().trim(), userField.getText().trim(), passField.getText()),
                    res -> {
                        statusLabel.setText(res);
                        boolean ok = res.startsWith("Kết nối thành công");
                        statusLabel.setStyle(ok ? "-fx-text-fill: #22c55e; -fx-font-weight: 700;"
                                : "-fx-text-fill: #f87171; -fx-font-weight: 700;");
                    },
                    ex -> {
                        statusLabel.setText("Lỗi: " + ex.getMessage());
                        statusLabel.setStyle("-fx-text-fill: #f87171;");
                    });
        });

        saveBtn.setOnAction(e -> {
            cfg.setDbUrl(urlField.getText().trim());
            cfg.setDbUser(userField.getText().trim());
            cfg.setDbPassword(passField.getText());
            try {
                cfg.save();
                onConnected.run();
            } catch (Exception ex) {
                statusLabel.setText(ex.getMessage());
                statusLabel.setStyle("-fx-text-fill: #f87171;");
            }
        });

        HBox actions = new HBox(12, testBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);

        card.getChildren().addAll(
                head, errLabel,
                labeled("JDBC URL", urlField),
                labeled("Tài khoản (User)", userField),
                labeled("Mật khẩu (Password)", passField),
                statusLabel,
                actions
        );

        root.getChildren().add(card);
    }

    private VBox labeled(String text, javafx.scene.Node field) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: 600;");
        return new VBox(5, l, field);
    }

    public Parent getRoot() {
        return root;
    }
}
