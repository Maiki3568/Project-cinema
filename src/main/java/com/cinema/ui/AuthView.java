package com.cinema.ui;

import com.cinema.app.AppServices;
import com.cinema.model.User;
import com.cinema.util.AsyncTask;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.function.Consumer;

/** Modern split-screen Login & Registration view. */
public class AuthView {
    private final HBox root;
    private final Consumer<User> onSuccess;

    public AuthView(Consumer<User> onSuccess) {
        this.onSuccess = onSuccess;
        root = new HBox();
        root.setFillHeight(true);

        // Left cinema hero panel
        VBox hero = new VBox(20);
        hero.getStyleClass().add("auth-hero");
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.setPrefWidth(540);
        HBox.setHgrow(hero, Priority.ALWAYS);

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("C");
        mark.getStyleClass().add("brand-mark");
        Label brandName = new Label("CINEMA DESKTOP");
        brandName.setStyle("-fx-font-size: 22px; -fx-font-weight: 800; -fx-text-fill: white;");
        brand.getChildren().addAll(mark, brandName);

        Label headline = new Label("Trải nghiệm\nđiện ảnh đích thực.");
        headline.setStyle("-fx-font-size: 40px; -fx-font-weight: 800; -fx-text-fill: white; -fx-line-spacing: 4;");

        Label desc = new Label("Đặt vé nhanh chóng, chọn ghế trực quan, combo bắp nước hấp dẫn, mã QR vé điện tử và hệ thống quản trị rạp chiếu phim chuyên nghiệp.");
        desc.setStyle("-fx-font-size: 14.5px; -fx-text-fill: #cbd5e1;");
        desc.setWrapText(true);
        desc.setMaxWidth(440);

        VBox demoHints = new VBox(8);
        demoHints.setStyle("-fx-background-color: rgba(255,255,255,0.06); -fx-background-radius: 12; -fx-padding: 16;");
        demoHints.setMaxWidth(440);
        Label hintTitle = new Label("Tài khoản demo có sẵn:");
        hintTitle.setStyle("-fx-font-weight: 700; -fx-text-fill: #f5b342; -fx-font-size: 12.5px;");
        Label h1 = new Label("• Quản trị viên:  admin / admin1234");
        Label h2 = new Label("• Nhân viên quầy: staff1 / staff1234");
        Label h3 = new Label("• Khách hàng:     customer1 / user1234");
        Label h4 = new Label("• Khách hàng VIP: customer2 / user1234");
        for (Label l : new Label[]{h1, h2, h3, h4}) {
            l.setStyle("-fx-text-fill: #e2e8f0; -fx-font-family: Consolas, monospace; -fx-font-size: 12.5px;");
        }
        demoHints.getChildren().addAll(hintTitle, h1, h2, h3, h4);

        hero.getChildren().addAll(brand, headline, desc, demoHints);

        // Right auth form panel
        VBox right = new VBox();
        right.setAlignment(Pos.CENTER);
        right.setPadding(new Insets(36, 48, 36, 48));
        right.setPrefWidth(540);
        right.setMinWidth(460);

        VBox card = new VBox(16);
        card.getStyleClass().add("card");
        card.setMaxWidth(440);
        card.setPadding(new Insets(28));

        TabPane tabs = new TabPane();
        tabs.setId("authTabs");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab loginTab = new Tab("Đăng nhập", buildLoginForm());
        Tab regTab = new Tab("Đăng ký tài khoản", buildRegisterForm());
        tabs.getTabs().addAll(loginTab, regTab);

        card.getChildren().add(tabs);
        right.getChildren().add(card);

        root.getChildren().addAll(hero, right);
    }

    private VBox buildLoginForm() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(18, 4, 6, 4));

        TextField userField = new TextField();
        userField.setId("authLoginUser");
        userField.setPromptText("Nhập tên đăng nhập (vd: customer1)");
        PasswordField passField = new PasswordField();
        passField.setId("authLoginPass");
        passField.setPromptText("Nhập mật khẩu");

        Label errorLabel = new Label();
        errorLabel.setId("authLoginErr");
        errorLabel.getStyleClass().add("field-error");
        errorLabel.setWrapText(true);

        Button loginBtn = UiHelper.primaryBtn("Đăng nhập", FontAwesomeSolid.SIGN_IN_ALT);
        loginBtn.setId("authLoginBtn");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setDefaultButton(true);

        Runnable doLogin = () -> {
            errorLabel.setText("");
            String u = userField.getText().trim();
            String p = passField.getText();
            if (u.isEmpty()) {
                errorLabel.setText("Vui lòng nhập tên đăng nhập.");
                return;
            }
            if (p.isEmpty()) {
                errorLabel.setText("Vui lòng nhập mật khẩu.");
                return;
            }
            loginBtn.setDisable(true);
            loginBtn.setText("Đang đăng nhập...");
            AsyncTask.run(() -> AppServices.AUTH.login(u, p),
                    user -> {
                        UiHelper.toastSuccess("Xin chào, " + user.getDisplayName() + "!");
                        onSuccess.accept(user);
                    },
                    ex -> {
                        loginBtn.setDisable(false);
                        loginBtn.setText("Đăng nhập");
                        errorLabel.setText(UiHelper.friendlyErrorMessage(ex));
                    });
        };

        loginBtn.setOnAction(e -> doLogin.run());
        passField.setOnAction(e -> doLogin.run());

        // Quick fill demo buttons
        HBox quickRow = new HBox(8);
        quickRow.setAlignment(Pos.CENTER);
        Button qCust = UiHelper.secondaryBtn("Khách", null);
        Button qStaff = UiHelper.secondaryBtn("Nhân viên", null);
        Button qAdmin = UiHelper.secondaryBtn("Admin", null);
        for (Button b : new Button[]{qCust, qStaff, qAdmin}) b.getStyleClass().add("btn-sm");
        qCust.setOnAction(e -> { userField.setText("customer1"); passField.setText("user1234"); });
        qStaff.setOnAction(e -> { userField.setText("staff1"); passField.setText("staff1234"); });
        qAdmin.setOnAction(e -> { userField.setText("admin"); passField.setText("admin1234"); });
        Label qLbl = new Label("Điền nhanh:");
        qLbl.getStyleClass().add("muted-text");
        quickRow.getChildren().addAll(qLbl, qCust, qStaff, qAdmin);

        box.getChildren().addAll(
                labeled("Tên đăng nhập", userField),
                labeled("Mật khẩu", passField),
                errorLabel,
                loginBtn,
                quickRow
        );
        return box;
    }

    private VBox buildRegisterForm() {
        VBox box = new VBox(11);
        box.setPadding(new Insets(16, 4, 6, 4));

        TextField userField = new TextField();
        userField.setId("authRegUser");
        userField.setPromptText("Ít nhất 5 ký tự (chữ, số, _, .)");
        TextField fullNameField = new TextField();
        fullNameField.setId("authRegFullName");
        fullNameField.setPromptText("Họ và tên");
        TextField emailField = new TextField();
        emailField.setId("authRegEmail");
        emailField.setPromptText("example@email.com");
        TextField phoneField = new TextField();
        phoneField.setId("authRegPhone");
        phoneField.setPromptText("Số điện thoại (tùy chọn)");
        PasswordField passField = new PasswordField();
        passField.setId("authRegPass");
        passField.setPromptText("Từ 8 đến 100 ký tự");
        PasswordField confirmField = new PasswordField();
        confirmField.setId("authRegConfirm");
        confirmField.setPromptText("Nhập lại mật khẩu");

        Label errorLabel = new Label();
        errorLabel.setId("authRegErr");
        errorLabel.getStyleClass().add("field-error");
        errorLabel.setWrapText(true);

        Button regBtn = UiHelper.primaryBtn("Tạo tài khoản", FontAwesomeSolid.USER_PLUS);
        regBtn.setId("authRegBtn");
        regBtn.setMaxWidth(Double.MAX_VALUE);

        regBtn.setOnAction(e -> {
            errorLabel.setText("");
            regBtn.setDisable(true);
            regBtn.setText("Đang xử lý...");
            AsyncTask.run(() -> AppServices.AUTH.register(
                    userField.getText(),
                    emailField.getText(),
                    passField.getText(),
                    confirmField.getText(),
                    fullNameField.getText(),
                    phoneField.getText()
            ), user -> {
                UiHelper.toastSuccess("Đăng ký thành công! Chào mừng " + user.getDisplayName());
                onSuccess.accept(user);
            }, ex -> {
                regBtn.setDisable(false);
                regBtn.setText("Tạo tài khoản");
                errorLabel.setText(UiHelper.friendlyErrorMessage(ex));
            });
        });

        box.getChildren().addAll(
                labeled("Tên đăng nhập *", userField),
                labeled("Họ và tên", fullNameField),
                labeled("Email *", emailField),
                labeled("Số điện thoại", phoneField),
                labeled("Mật khẩu *", passField),
                labeled("Xác nhận mật khẩu *", confirmField),
                errorLabel,
                regBtn
        );
        return box;
    }

    private VBox labeled(String text, javafx.scene.Node field) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: 600; -fx-font-size: 12.5px;");
        return new VBox(4, l, field);
    }

    public Parent getRoot() {
        return root;
    }
}
