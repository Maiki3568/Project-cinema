package com.cinema.ui;

import com.cinema.model.BookingStatus;
import com.cinema.model.MovieRating;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Optional;
import java.util.function.Consumer;

/** Common JavaFX UI helpers: badges, icons, toasts, confirmations, empty/loading states. */
public final class UiHelper {
    private static Consumer<ToastMsg> toastSink;

    public record ToastMsg(String message, String type) {}

    private UiHelper() {}

    public static void setToastSink(Consumer<ToastMsg> sink) {
        toastSink = sink;
    }

    public static void toastSuccess(String msg) { toast(msg, "toast-success"); }
    public static void toastError(String msg) { toast(msg, "toast-error"); }
    public static void toastInfo(String msg) { toast(msg, "toast-info"); }
    public static void toastWarning(String msg) { toast(msg, "toast-warning"); }

    private static void toast(String msg, String styleClass) {
        if (toastSink != null) {
            toastSink.accept(new ToastMsg(msg, styleClass));
        }
    }

    public static void showError(String title, Throwable ex) {
        String msg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Đã xảy ra lỗi không xác định.";
        toastError(msg);
    }

    public static void showAlertError(Window owner, String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static boolean confirm(Window owner, String title, String message, String confirmLabel, boolean danger) {
        Alert alert = new Alert(danger ? Alert.AlertType.WARNING : Alert.AlertType.CONFIRMATION);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        ButtonType okBtn = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("Hủy bỏ", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(okBtn, cancelBtn);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == okBtn;
    }

    public static FontIcon icon(FontAwesomeSolid iconType, int size) {
        FontIcon fi = new FontIcon(iconType);
        fi.setIconSize(size);
        return fi;
    }

    public static FontIcon icon(FontAwesomeSolid iconType, int size, Color color) {
        FontIcon fi = new FontIcon(iconType);
        fi.setIconSize(size);
        fi.setIconColor(color);
        return fi;
    }

    public static Label ratingBadge(MovieRating rating) {
        MovieRating r = rating != null ? rating : MovieRating.P;
        Label lbl = new Label(r.getCode());
        lbl.getStyleClass().addAll("badge", "badge-" + r.getCode().toLowerCase());
        return lbl;
    }

    public static Label statusBadge(BookingStatus status) {
        BookingStatus s = status != null ? status : BookingStatus.PENDING;
        Label lbl = new Label(s.getLabel());
        lbl.getStyleClass().addAll("badge", "badge-" + s.name().toLowerCase());
        return lbl;
    }

    public static Label activeBadge(boolean active, String onText, String offText) {
        Label lbl = new Label(active ? onText : offText);
        lbl.getStyleClass().addAll("badge", active ? "badge-paid" : "badge-cancelled");
        return lbl;
    }

    public static Node emptyState(FontAwesomeSolid iconType, String title, String subtitle) {
        VBox box = new VBox(10);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(48, 24, 48, 24));
        FontIcon fi = icon(iconType, 42, Color.web("#64748b"));
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 16px; -fx-font-weight: 700;");
        Label s = new Label(subtitle);
        s.getStyleClass().add("muted-text");
        s.setWrapText(true);
        box.getChildren().addAll(fi, t, s);
        return box;
    }

    public static Node loadingState(String text) {
        VBox box = new VBox(12);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(48));
        ProgressIndicator pi = new ProgressIndicator();
        pi.setMaxSize(42, 42);
        Label lbl = new Label(text);
        lbl.getStyleClass().add("muted-text");
        box.getChildren().addAll(pi, lbl);
        return box;
    }

    public static void fadeIn(Node node) {
        node.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(180), node);
        ft.setFromValue(0);
        ft.setToValue(1);
        ft.play();
    }

    public static void attachToast(StackPane host, ToastMsg msg) {
        Label lbl = new Label(msg.message());
        lbl.getStyleClass().addAll("toast", msg.type());
        lbl.setWrapText(true);
        lbl.setMaxWidth(480);

        HBox wrap = new HBox(lbl);
        wrap.setAlignment(Pos.TOP_RIGHT);
        wrap.setPadding(new Insets(18, 24, 0, 0));
        wrap.setPickOnBounds(false);
        StackPane.setAlignment(wrap, Pos.TOP_RIGHT);

        host.getChildren().add(wrap);
        fadeIn(wrap);

        PauseTransition pause = new PauseTransition(Duration.seconds(3.4));
        pause.setOnFinished(e -> {
            FadeTransition out = new FadeTransition(Duration.millis(250), wrap);
            out.setToValue(0);
            out.setOnFinished(ev -> host.getChildren().remove(wrap));
            out.play();
        });
        pause.play();
    }

    public static Button primaryBtn(String text, FontAwesomeSolid iconType) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-primary");
        if (iconType != null) {
            FontIcon fi = icon(iconType, 13, Color.WHITE);
            b.setGraphic(fi);
            b.setGraphicTextGap(8);
        }
        return b;
    }

    public static Button secondaryBtn(String text, FontAwesomeSolid iconType) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-secondary");
        if (iconType != null) {
            b.setGraphic(icon(iconType, 13));
            b.setGraphicTextGap(8);
        }
        return b;
    }

    public static Button dangerBtn(String text, FontAwesomeSolid iconType) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-danger");
        if (iconType != null) {
            b.setGraphic(icon(iconType, 13, Color.WHITE));
            b.setGraphicTextGap(8);
        }
        return b;
    }

    public static String friendlyErrorMessage(Throwable ex) {
        if (ex == null) return "Lỗi không xác định.";
        if (ex.getMessage() != null && !ex.getMessage().isBlank()) return ex.getMessage();
        return ex.getClass().getSimpleName();
    }
}
