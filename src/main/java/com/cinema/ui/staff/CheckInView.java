package com.cinema.ui.staff;

import com.cinema.app.AppServices;
import com.cinema.model.Ticket;
import com.cinema.model.User;
import com.cinema.service.CheckInService;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

/** Staff ticket check-in screen compatible with USB QR scanners (keyboard-wedge + Enter). */
public class CheckInView {
    private final VBox root;
    private final User actor;

    private final TextField codeField = new TextField();
    private final VBox resultBanner = new VBox(8);
    private final TableView<Ticket> historyTable = new TableView<>();

    public CheckInView(User actor) {
        this.actor = actor;
        this.root = new VBox(18);
        root.setPadding(new Insets(22));

        // Scanner input card
        VBox scanCard = new VBox(12);
        scanCard.getStyleClass().add("card");
        Label title = new Label("Quét mã QR hoặc nhập mã vé");
        title.getStyleClass().add("section-title");
        Label hint = new Label("Hỗ trợ máy quét QR kiểu bàn phím (tự nhấn Enter). Vé thử nghiệm hôm nay: DEMO-CHECKIN");
        hint.getStyleClass().add("muted-text");

        codeField.setId("checkInCodeField");
        codeField.setPromptText("Nhập hoặc quét mã vé (vd: DEMO-CHECKIN)...");
        codeField.setStyle("-fx-font-size: 17px; -fx-font-family: Consolas, monospace; -fx-padding: 12 14;");
        HBox.setHgrow(codeField, Priority.ALWAYS);

        Button checkBtn = UiHelper.primaryBtn("Soát vé", FontAwesomeSolid.QRCODE);
        checkBtn.setId("checkInSubmitBtn");
        checkBtn.setStyle("-fx-font-size: 15px; -fx-padding: 12 24;");
        checkBtn.setOnAction(e -> doCheckIn());
        codeField.setOnAction(e -> doCheckIn());

        HBox row = new HBox(12, codeField, checkBtn);
        row.setAlignment(Pos.CENTER_LEFT);
        scanCard.getChildren().addAll(title, hint, row);

        resultBanner.setId("checkInResultBanner");
        resultBanner.setVisible(false);
        resultBanner.setManaged(false);

        // Recent check-in table
        VBox histCard = new VBox(10);
        histCard.getStyleClass().add("card");
        VBox.setVgrow(histCard, Priority.ALWAYS);
        HBox hh = new HBox(10);
        hh.setAlignment(Pos.CENTER_LEFT);
        Label hTitle = new Label("Lịch sử soát vé gần đây");
        hTitle.getStyleClass().add("section-title");
        Button refreshBtn = UiHelper.secondaryBtn("Làm mới", FontAwesomeSolid.SYNC_ALT);
        refreshBtn.getStyleClass().add("btn-sm");
        refreshBtn.setOnAction(e -> loadHistory());
        hh.getChildren().addAll(hTitle, refreshBtn);

        setupTable();
        VBox.setVgrow(historyTable, Priority.ALWAYS);
        histCard.getChildren().addAll(hh, historyTable);

        root.getChildren().addAll(scanCard, resultBanner, histCard);
        Platform.runLater(codeField::requestFocus);
        loadHistory();
    }

    private void setupTable() {
        historyTable.setId("checkInHistoryTable");
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Ticket, String> cCode = new TableColumn<>("Mã vé");
        cCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTicketCode()));
        TableColumn<Ticket, String> cMovie = new TableColumn<>("Phim");
        cMovie.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMovieTitle()));
        TableColumn<Ticket, String> cSeat = new TableColumn<>("Ghế");
        cSeat.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSeatLabel()));
        TableColumn<Ticket, String> cShow = new TableColumn<>("Suất chiếu");
        cShow.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateTime(d.getValue().getShowtimeStart())));
        TableColumn<Ticket, String> cGuest = new TableColumn<>("Khách hàng");
        cGuest.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCustomerDisplay()));
        TableColumn<Ticket, String> cAt = new TableColumn<>("Giờ soát");
        cAt.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateTime(d.getValue().getCheckedInAt())));
        historyTable.getColumns().addAll(cCode, cMovie, cSeat, cShow, cGuest, cAt);
    }

    private void doCheckIn() {
        String code = codeField.getText().trim();
        AsyncTask.run(() -> AppServices.CHECKIN.checkIn(actor, code),
                res -> {
                    showResult(res);
                    codeField.clear();
                    codeField.requestFocus();
                    if (res.status() == CheckInService.CheckInStatus.VALID) {
                        loadHistory();
                    }
                }, ex -> UiHelper.showError("Lỗi soát vé", ex));
    }

    private void showResult(CheckInService.CheckInResult res) {
        resultBanner.getChildren().clear();
        resultBanner.getStyleClass().clear();
        resultBanner.setVisible(true);
        resultBanner.setManaged(true);

        FontAwesomeSolid ic;
        Color color;
        String headline;
        switch (res.status()) {
            case VALID -> {
                resultBanner.getStyleClass().add("checkin-banner-valid");
                ic = FontAwesomeSolid.CHECK_CIRCLE;
                color = Color.web("#22c55e");
                headline = "HỢP LỆ — CHO PHÉP VÀO RẠP";
            }
            case ALREADY_USED -> {
                resultBanner.getStyleClass().add("checkin-banner-warn");
                ic = FontAwesomeSolid.EXCLAMATION_TRIANGLE;
                color = Color.web("#f59e0b");
                headline = "VÉ ĐÃ ĐƯỢC SỬ DỤNG";
            }
            case WRONG_DATE -> {
                resultBanner.getStyleClass().add("checkin-banner-warn");
                ic = FontAwesomeSolid.CALENDAR_TIMES;
                color = Color.web("#f59e0b");
                headline = "SAI NGÀY CHIẾU";
            }
            default -> {
                resultBanner.getStyleClass().add("checkin-banner-error");
                ic = FontAwesomeSolid.TIMES_CIRCLE;
                color = Color.web("#ef4444");
                headline = "KHÔNG HỢP LỆ";
            }
        }

        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getChildren().add(UiHelper.icon(ic, 28, color));
        VBox tx = new VBox(2);
        Label h = new Label(headline);
        h.setStyle("-fx-font-size: 19px; -fx-font-weight: 800;");
        Label m = new Label(res.message());
        m.setWrapText(true);
        tx.getChildren().addAll(h, m);
        head.getChildren().add(tx);
        resultBanner.getChildren().add(head);

        if (res.ticket() != null) {
            Ticket t = res.ticket();
            Label detail = new Label(String.format(
                    "Mã vé: %s  |  Phim: %s  |  Rạp: %s - %s  |  Ghế: %s (%s)  |  Suất: %s  |  Khách: %s",
                    t.getTicketCode(), t.getMovieTitle(), t.getCinemaName(), t.getTheaterName(),
                    t.getSeatLabel(), t.getTicketType().getLabel(),
                    FormatUtil.dateTime(t.getShowtimeStart()), t.getCustomerDisplay()));
            detail.setWrapText(true);
            detail.setStyle("-fx-font-weight: 600;");
            resultBanner.getChildren().add(detail);
        }
    }

    private void loadHistory() {
        AsyncTask.run(() -> AppServices.CHECKIN.getRecentCheckIns(actor, 30),
                list -> historyTable.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tải lịch sử soát vé", ex));
    }

    public Parent getRoot() {
        return root;
    }
}
