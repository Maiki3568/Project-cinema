package com.cinema.app;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import com.cinema.model.User;
import com.cinema.security.SessionContext;
import com.cinema.ui.AuthView;
import com.cinema.ui.DbConfigView;
import com.cinema.ui.MainShellView;
import com.cinema.ui.UiHelper;
import com.cinema.util.AppConfig;
import com.cinema.util.AsyncTask;
import com.cinema.util.DatabaseManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Main JavaFX 21 Application entry point.
 */
public class MainApp extends Application {
    private static final Logger log = LoggerFactory.getLogger(MainApp.class);
    private static MainApp instance;

    private Stage primaryStage;
    private Scene mainScene;
    private StackPane rootContainer;
    private ScheduledExecutorService expiryScheduler;

    @Override
    public void start(Stage stage) {
        instance = this;
        this.primaryStage = stage;
        this.rootContainer = new StackPane();
        this.mainScene = new Scene(rootContainer, 1340, 820);

        String css = Objects.requireNonNull(getClass().getResource("/css/cinema.css")).toExternalForm();
        mainScene.getStylesheets().add(css);

        applyTheme(AppConfig.getInstance().isDarkTheme());
        UiHelper.setToastSink(msg -> Platform.runLater(() -> UiHelper.attachToast(rootContainer, msg)));

        stage.setTitle("CINEMA — Hệ thống Đặt vé & Quản lý Rạp chiếu phim");
        stage.setMinWidth(1280);
        stage.setMinHeight(720);
        stage.setScene(mainScene);
        stage.show();

        bootstrapDatabase();
    }

    public static MainApp getInstance() {
        return instance;
    }

    public Stage getPrimaryStage() {
        return primaryStage;
    }

    public void applyTheme(boolean dark) {
        AppConfig cfg = AppConfig.getInstance();
        cfg.setTheme(dark ? "dark" : "light");
        if (dark) {
            Application.setUserAgentStylesheet(new PrimerDark().getUserAgentStylesheet());
            rootContainer.getStyleClass().remove("cinema-light");
            if (!rootContainer.getStyleClass().contains("cinema-dark")) {
                rootContainer.getStyleClass().add("cinema-dark");
            }
        } else {
            Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
            rootContainer.getStyleClass().remove("cinema-dark");
            if (!rootContainer.getStyleClass().contains("cinema-light")) {
                rootContainer.getStyleClass().add("cinema-light");
            }
        }
    }

    public void bootstrapDatabase() {
        setRootContent(UiHelper.loadingState("Đang kết nối cơ sở dữ liệu và khởi tạo dữ liệu..."));
        AppConfig config = AppConfig.getInstance();
        AsyncTask.run(() -> {
            DatabaseManager.initialize(config);
            if (DatabaseManager.isDatabaseEmpty()) {
                log.info("Database trống — đang tự động nạp dữ liệu demo...");
                AppServices.SEED.seedDemoData();
            }
            return true;
        }, ok -> {
            startExpiryScheduler();
            showAuthScreen();
        }, err -> {
            log.error("Không thể kết nối cơ sở dữ liệu khi khởi động", err);
            showDbConfigScreen(UiHelper.friendlyErrorMessage(err));
        });
    }

    public void showDbConfigScreen(String errorMessage) {
        DbConfigView view = new DbConfigView(errorMessage, this::bootstrapDatabase);
        setRootContent(view.getRoot());
    }

    public void showAuthScreen() {
        SessionContext.clear();
        AuthView view = new AuthView(this::onLoginSuccess);
        setRootContent(view.getRoot());
    }

    private void onLoginSuccess(User user) {
        SessionContext.setCurrentUser(user);
        MainShellView shell = new MainShellView(user, this::showAuthScreen);
        setRootContent(shell.getRoot());
    }

    private void setRootContent(javafx.scene.Node node) {
        rootContainer.getChildren().setAll(node);
        UiHelper.fadeIn(node);
    }

    private void startExpiryScheduler() {
        if (expiryScheduler != null && !expiryScheduler.isShutdown()) return;
        expiryScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cinema-expiry-worker");
            t.setDaemon(true);
            return t;
        });
        expiryScheduler.scheduleAtFixedRate(() -> {
            try {
                if (DatabaseManager.isInitialized()) {
                    AppServices.BOOKING.expireOverdueBookings();
                }
            } catch (Exception e) {
                log.warn("Lỗi tác vụ giải phóng ghế quá hạn: {}", e.getMessage());
            }
        }, 15, 15, TimeUnit.SECONDS);
    }

    @Override
    public void stop() {
        if (expiryScheduler != null) expiryScheduler.shutdownNow();
        AsyncTask.shutdown();
        DatabaseManager.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
