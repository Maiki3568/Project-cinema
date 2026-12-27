package com.cinema.ui.customer;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.PaymentMethod;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.time.LocalDateTime;
import java.util.List;

/** Customer booking history: view detail + QR/PDF, pay pending, cancel/refund, review watched movies. */
public class MyBookingsView {
    private final BorderPane root;
    private final User user;
    private final VBox listBox = new VBox(12);

    public MyBookingsView(User user) {
        this.user = user;
        this.root = new BorderPane();

        HBox top = new HBox(10);
        top.setPadding(new Insets(16, 22, 10, 22));
        top.setAlignment(Pos.CENTER_LEFT);
        Label info = new Label("Lịch sử đặt vé của " + user.getDisplayName());
        info.getStyleClass().add("muted-text");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button refreshBtn = UiHelper.secondaryBtn("Làm mới", FontAwesomeSolid.SYNC_ALT);
        refreshBtn.setOnAction(e -> loadBookings());
        top.getChildren().addAll(info, sp, refreshBtn);
        root.setTop(top);

        listBox.setPadding(new Insets(6, 22, 24, 22));
        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        root.setCenter(scroll);

        loadBookings();
    }

    private void loadBookings() {
        listBox.getChildren().setAll(UiHelper.loadingState("Đang tải lịch sử vé..."));
        AsyncTask.run(() -> AppServices.BOOKING.getMyBookings(user),
                this::render,
                ex -> {
                    listBox.getChildren().setAll(UiHelper.emptyState(
                            FontAwesomeSolid.EXCLAMATION_TRIANGLE, "Không thể tải vé", ex.getMessage()));
                    UiHelper.showError("Lỗi", ex);
                });
    }

    private void render(List<Booking> bookings) {
        listBox.getChildren().clear();
        if (bookings == null || bookings.isEmpty()) {
            listBox.getChildren().add(UiHelper.emptyState(
                    FontAwesomeSolid.TICKET_ALT, "Bạn chưa có vé nào", "Hãy vào mục Phim để đặt vé xem phim ngay!"));
            return;
        }
        for (Booking b : bookings) {
            listBox.getChildren().add(createCard(b));
        }
    }

    private VBox createCard(Booking b) {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");

        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox titleBox = new VBox(2);
        Label movieLbl = new Label(b.getMovieTitle() != null ? b.getMovieTitle() : "Đơn " + b.getBookingCode());
        movieLbl.setStyle("-fx-font-size: 16.5px; -fx-font-weight: 800;");
        Label codeLbl = new Label("Mã đơn: " + b.getBookingCode()
                + " • Đặt lúc: " + (b.getBookedAt() != null ? FormatUtil.dateTime(b.getBookedAt()) : "-"));
        codeLbl.getStyleClass().add("muted-text");
        titleBox.getChildren().addAll(movieLbl, codeLbl);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label totalLbl = new Label(FormatUtil.money(b.getTotalAmount()));
        totalLbl.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #e53946;");
        head.getChildren().addAll(titleBox, sp, totalLbl, UiHelper.statusBadge(b.getPaymentStatus()));

        Label detail = new Label(
                "Suất: " + (b.getShowtimeStart() != null ? FormatUtil.dateTime(b.getShowtimeStart()) : "-")
                        + " • Rạp: " + (b.getCinemaName() != null ? b.getCinemaName() : "-")
                        + " (" + (b.getTheaterName() != null ? b.getTheaterName() : "-") + ")"
                        + " • Ghế: " + (b.getSeatSummary() != null ? b.getSeatSummary() : "-"));
        detail.getStyleClass().add("muted-text");

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);

        boolean isPaid = b.getPaymentStatus() == BookingStatus.PAID;
        Button viewBtn = UiHelper.secondaryBtn(
                isPaid ? "Chi tiết / QR / PDF" : "Xem chi tiết",
                isPaid ? FontAwesomeSolid.QRCODE : FontAwesomeSolid.EYE);
        viewBtn.setId("bookingViewBtn-" + b.getId());
        viewBtn.getStyleClass().add("btn-sm");
        viewBtn.setOnAction(e -> AsyncTask.run(() -> AppServices.BOOKING.getBookingDetail(user, b.getId()),
                full -> TicketReceiptDialog.show(root.getScene().getWindow(), full),
                ex -> UiHelper.showError("Lỗi", ex)));
        actions.getChildren().add(viewBtn);

        if (b.getPaymentStatus() == BookingStatus.PENDING) {
            Button payBtn = UiHelper.primaryBtn("Thanh toán ngay", FontAwesomeSolid.CREDIT_CARD);
            payBtn.getStyleClass().add("btn-sm");
            payBtn.setOnAction(e -> openPayDialog(b));
            Button cancelBtn = UiHelper.dangerBtn("Hủy đơn", FontAwesomeSolid.TIMES);
            cancelBtn.getStyleClass().add("btn-sm");
            cancelBtn.setOnAction(e -> doCancelOrRefund(b, "Hủy đơn đang chờ thanh toán?"));
            actions.getChildren().addAll(payBtn, cancelBtn);
        } else if (b.getPaymentStatus() == BookingStatus.PAID) {
            if (b.getShowtimeStart() != null && b.getShowtimeStart().isAfter(LocalDateTime.now().plusHours(2))) {
                Button refundBtn = UiHelper.dangerBtn("Hủy / Hoàn vé", FontAwesomeSolid.UNDO);
                refundBtn.setId("bookingRefundBtn-" + b.getId());
                refundBtn.getStyleClass().add("btn-sm");
                refundBtn.setOnAction(e -> doCancelOrRefund(b,
                        "Bạn muốn hủy vé đã thanh toán và hoàn tiền? Ghế sẽ được trả lại."));
                actions.getChildren().add(refundBtn);
            }
            if (b.getMovieId() != null && b.getShowtimeStart() != null && !b.getShowtimeStart().isAfter(LocalDateTime.now())) {
                Button revBtn = UiHelper.primaryBtn("Đánh giá phim", FontAwesomeSolid.STAR);
                revBtn.setId("bookingReviewBtn-" + b.getId());
                revBtn.getStyleClass().add("btn-sm");
                revBtn.setOnAction(e -> openReviewDialog(b));
                actions.getChildren().add(revBtn);
            }
        }

        card.getChildren().addAll(head, detail, actions);
        return card;
    }

    private void doCancelOrRefund(Booking b, String msg) {
        if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận", msg, "Đồng ý", true)) return;
        AsyncTask.run(() -> AppServices.BOOKING.cancelOrRefundBooking(user, b.getId()),
                updated -> {
                    UiHelper.toastSuccess("Đã cập nhật trạng thái đơn: " + updated.getPaymentStatus().getLabel());
                    loadBookings();
                }, ex -> UiHelper.showError("Không thể hủy vé", ex));
    }

    private void openPayDialog(Booking b) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle("Thanh toán đơn " + b.getBookingCode());

        VBox box = new VBox(12);
        box.setPadding(new Insets(22));
        Label info = new Label("Tổng tiền: " + FormatUtil.money(b.getTotalAmount()));
        info.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: #e53946;");
        Label note = new Label("Thanh toán trực tuyến là MÔ PHỎNG phục vụ demo.");
        note.getStyleClass().add("muted-text");

        ToggleGroup g = new ToggleGroup();
        RadioButton r1 = new RadioButton(PaymentMethod.VNPAY.getLabel()); r1.setUserData(PaymentMethod.VNPAY); r1.setToggleGroup(g); r1.setSelected(true);
        RadioButton r2 = new RadioButton(PaymentMethod.MOMO.getLabel()); r2.setUserData(PaymentMethod.MOMO); r2.setToggleGroup(g);
        RadioButton r3 = new RadioButton(PaymentMethod.BANKING.getLabel()); r3.setUserData(PaymentMethod.BANKING); r3.setToggleGroup(g);

        Button okBtn = UiHelper.primaryBtn("Xác nhận thanh toán", FontAwesomeSolid.CHECK);
        okBtn.setOnAction(e -> {
            PaymentMethod m = (PaymentMethod) g.getSelectedToggle().getUserData();
            AsyncTask.run(() -> AppServices.BOOKING.payBooking(user, b.getId(), m, null),
                    paid -> {
                        d.close();
                        UiHelper.toastSuccess("Thanh toán thành công!");
                        loadBookings();
                        TicketReceiptDialog.show(root.getScene().getWindow(), paid);
                    }, ex -> UiHelper.showError("Lỗi thanh toán", ex));
        });
        box.getChildren().addAll(info, note, r1, r2, r3, okBtn);
        Scene sc = new Scene(box, 380, 270);
        sc.getStylesheets().addAll(root.getScene().getStylesheets());
        sc.getRoot().getStyleClass().addAll(root.getScene().getRoot().getStyleClass());
        d.setScene(sc);
        d.showAndWait();
    }

    private void openReviewDialog(Booking b) {
        Stage d = new Stage();
        d.initOwner(root.getScene().getWindow());
        d.initModality(Modality.APPLICATION_MODAL);
        d.setTitle("Đánh giá phim: " + b.getMovieTitle());

        VBox box = new VBox(12);
        box.setPadding(new Insets(22));
        Label title = new Label("Đánh giá: " + b.getMovieTitle());
        title.getStyleClass().add("section-title");

        Slider stars = new Slider(1, 5, 5);
        stars.setMajorTickUnit(1);
        stars.setMinorTickCount(0);
        stars.setSnapToTicks(true);
        stars.setShowTickMarks(true);
        stars.setShowTickLabels(true);
        Label starLbl = new Label("5 sao");
        starLbl.setStyle("-fx-font-weight: 700; -fx-text-fill: #f5b342;");
        stars.valueProperty().addListener((o, ov, nv) -> starLbl.setText(nv.intValue() + " sao"));

        TextArea cmt = new TextArea();
        cmt.setId("reviewCommentArea");
        cmt.setPromptText("Chia sẻ cảm nhận của bạn về bộ phim...");
        cmt.setPrefRowCount(4);

        Label err = new Label();
        err.getStyleClass().add("field-error");
        err.setWrapText(true);

        Button submitBtn = UiHelper.primaryBtn("Gửi đánh giá", FontAwesomeSolid.PAPER_PLANE);
        submitBtn.setId("reviewSubmitBtn");
        submitBtn.setOnAction(e -> AsyncTask.run(() -> AppServices.REVIEW.submitReview(
                user, b.getMovieId(), (int) Math.round(stars.getValue()), cmt.getText()),
                r -> {
                    d.close();
                    UiHelper.toastSuccess("Cảm ơn bạn đã đánh giá bộ phim!");
                }, ex -> err.setText(UiHelper.friendlyErrorMessage(ex))));

        box.getChildren().addAll(title, new HBox(10, new Label("Số sao:"), starLbl), stars, cmt, err, submitBtn);
        Scene sc = new Scene(box, 440, 340);
        sc.getStylesheets().addAll(root.getScene().getStylesheets());
        sc.getRoot().getStyleClass().addAll(root.getScene().getRoot().getStyleClass());
        d.setScene(sc);
        d.showAndWait();
    }

    public Parent getRoot() {
        return root;
    }
}
