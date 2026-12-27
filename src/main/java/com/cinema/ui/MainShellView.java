package com.cinema.ui;

import com.cinema.app.MainApp;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.ui.admin.*;
import com.cinema.ui.customer.*;
import com.cinema.ui.staff.*;
import com.cinema.util.AppConfig;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Main application shell with role-based sidebar matching exact Section 4 Vietnamese menu names.
 */
public class MainShellView {
    private final BorderPane root;
    private User user;
    private final Runnable onLogout;
    private final VBox navContainer;
    private final StackPane contentArea;
    private final Label pageTitleLabel;
    private final Label userNameLabel;
    private final Label userRoleLabel;
    private final Map<String, Button> navButtons = new LinkedHashMap<>();

    public MainShellView(User user, Runnable onLogout) {
        this.user = user;
        this.onLogout = onLogout;
        this.root = new BorderPane();

        // Sidebar
        VBox sidebar = new VBox(12);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(238);
        sidebar.setMinWidth(220);

        HBox brand = new HBox(10);
        brand.setAlignment(Pos.CENTER_LEFT);
        brand.setPadding(new Insets(0, 6, 12, 6));
        Label mark = new Label("C");
        mark.getStyleClass().add("brand-mark");
        VBox bt = new VBox(0);
        Label bTitle = new Label("CINEMA");
        bTitle.getStyleClass().add("brand-title");
        Label bSub = new Label("Desktop System");
        bSub.getStyleClass().add("brand-subtitle");
        bt.getChildren().addAll(bTitle, bSub);
        brand.getChildren().addAll(mark, bt);

        navContainer = new VBox(4);
        ScrollPane navScroll = new ScrollPane(navContainer);
        navScroll.setFitToWidth(true);
        navScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(navScroll, Priority.ALWAYS);

        Button themeBtn = UiHelper.secondaryBtn(
                AppConfig.getInstance().isDarkTheme() ? "Chế độ sáng" : "Chế độ tối",
                AppConfig.getInstance().isDarkTheme() ? FontAwesomeSolid.SUN : FontAwesomeSolid.MOON);
        themeBtn.setMaxWidth(Double.MAX_VALUE);
        themeBtn.setOnAction(e -> {
            boolean nextDark = !AppConfig.getInstance().isDarkTheme();
            MainApp.getInstance().applyTheme(nextDark);
            AppConfig.getInstance().save();
            themeBtn.setText(nextDark ? "Chế độ sáng" : "Chế độ tối");
            themeBtn.setGraphic(UiHelper.icon(nextDark ? FontAwesomeSolid.SUN : FontAwesomeSolid.MOON, 13));
        });

        Button logoutBtn = UiHelper.secondaryBtn("Đăng xuất", FontAwesomeSolid.SIGN_OUT_ALT);
        logoutBtn.setId("sidebarLogoutBtn");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> onLogout.run());

        sidebar.getChildren().addAll(brand, navScroll, themeBtn, logoutBtn);

        // Top Bar
        HBox topbar = new HBox(14);
        topbar.getStyleClass().add("topbar");
        topbar.setAlignment(Pos.CENTER_LEFT);
        pageTitleLabel = new Label("CINEMA");
        pageTitleLabel.getStyleClass().add("page-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox userBox = new VBox(1);
        userBox.setAlignment(Pos.CENTER_RIGHT);
        userNameLabel = new Label(user.getDisplayName());
        userNameLabel.setStyle("-fx-font-weight: 700; -fx-font-size: 13.5px;");
        userRoleLabel = new Label(user.getRole().getDisplayName());
        userRoleLabel.getStyleClass().addAll("badge", "badge-gold");
        userBox.getChildren().addAll(userNameLabel, userRoleLabel);

        topbar.getChildren().addAll(pageTitleLabel, spacer, userBox);

        contentArea = new StackPane();
        BorderPane centerPane = new BorderPane();
        centerPane.setTop(topbar);
        centerPane.setCenter(contentArea);

        root.setLeft(sidebar);
        root.setCenter(centerPane);

        buildMenuForRole();
    }

    private void buildMenuForRole() {
        UserRole role = user.getRole();
        String defaultMenu;

        if (role == UserRole.ADMIN) {
            addNav("Tổng quan", FontAwesomeSolid.CHART_LINE, () -> new AdminDashboardView(user).getRoot());
            addNav("Phim", FontAwesomeSolid.FILM, () -> new AdminMoviesView(user).getRoot());
            addNav("Thể loại", FontAwesomeSolid.TAGS, () -> new AdminGenresView(user).getRoot());
            addNav("Rạp & phòng", FontAwesomeSolid.BUILDING, () -> new AdminCinemasView(user).getRoot());
            addNav("Suất chiếu", FontAwesomeSolid.CLOCK, () -> new AdminShowtimesView(user).getRoot());
            addNav("Bắp nước", FontAwesomeSolid.UTENSILS, () -> new AdminFoodView(user).getRoot());
            addNav("Khuyến mãi", FontAwesomeSolid.PERCENT, () -> new AdminPromotionsView(user).getRoot());
            addNav("Nhân viên", FontAwesomeSolid.ID_BADGE, () -> new AdminStaffView(user).getRoot());
            addNav("Người dùng", FontAwesomeSolid.USERS, () -> new AdminUsersView(user).getRoot());
            addNav("Đơn vé & thanh toán", FontAwesomeSolid.RECEIPT, () -> new AdminBookingsView(user).getRoot());
            addNav("Đánh giá", FontAwesomeSolid.STAR, () -> new AdminReviewsView(user).getRoot());
            addNav("Báo cáo", FontAwesomeSolid.FILE_EXCEL, () -> new AdminReportsView(user).getRoot());
            addNav("Cài đặt", FontAwesomeSolid.COG, () -> new AdminSettingsView(user).getRoot());
            addNav("Tài khoản", FontAwesomeSolid.USER_CIRCLE, () -> new AccountView(user, this::refreshUser, onLogout).getRoot());
            defaultMenu = "Tổng quan";
        } else if (role == UserRole.STAFF) {
            addNav("Bán vé tại quầy", FontAwesomeSolid.CASH_REGISTER, () -> new PosView(user).getRoot());
            addNav("Soát vé", FontAwesomeSolid.QRCODE, () -> new CheckInView(user).getRoot());
            addNav("Tra cứu đơn", FontAwesomeSolid.SEARCH, () -> new OrderLookupView(user).getRoot());
            addNav("Tài khoản", FontAwesomeSolid.USER_CIRCLE, () -> new AccountView(user, this::refreshUser, onLogout).getRoot());
            defaultMenu = "Bán vé tại quầy";
        } else {
            // CUSTOMER and VIP_CUSTOMER
            addNav("Phim", FontAwesomeSolid.FILM, () -> new MoviesView(user, this::showSubView).getRoot());
            addNav("Vé của tôi", FontAwesomeSolid.TICKET_ALT, () -> new MyBookingsView(user).getRoot());
            addNav("Tài khoản", FontAwesomeSolid.USER_CIRCLE, () -> new AccountView(user, this::refreshUser, onLogout).getRoot());
            defaultMenu = "Phim";
        }

        navigate(defaultMenu);
    }

    private void addNav(String label, FontAwesomeSolid iconType, Supplier<Node> factory) {
        Button btn = new Button(label);
        btn.setId("nav-" + label);
        btn.setGraphic(UiHelper.icon(iconType, 15));
        btn.getStyleClass().add("nav-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setOnAction(e -> {
            setActiveButton(label);
            pageTitleLabel.setText(label);
            Node view = factory.get();
            contentArea.getChildren().setAll(view);
            UiHelper.fadeIn(view);
        });
        navButtons.put(label, btn);
        navContainer.getChildren().add(btn);
    }

    public void navigate(String label) {
        Button btn = navButtons.get(label);
        if (btn != null) btn.fire();
    }

    public void showSubView(String title, Node view) {
        pageTitleLabel.setText(title);
        contentArea.getChildren().setAll(view);
        UiHelper.fadeIn(view);
    }

    private void setActiveButton(String activeLabel) {
        navButtons.forEach((k, b) -> {
            b.getStyleClass().remove("active");
            if (k.equals(activeLabel)) b.getStyleClass().add("active");
        });
    }

    private void refreshUser(User updated) {
        this.user = updated;
        userNameLabel.setText(updated.getDisplayName());
    }

    public Parent getRoot() {
        return root;
    }
}
