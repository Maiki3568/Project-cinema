package com.cinema.ui.customer;

import com.cinema.model.Booking;
import com.cinema.model.FoodOrder;
import com.cinema.model.Payment;
import com.cinema.model.Ticket;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import com.cinema.util.PdfExportUtil;
import com.cinema.util.QrCodeUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.io.File;
import java.math.BigDecimal;

/** Modal dialog showing full booking details, per-ticket QR codes, and PDF export button. */
public final class TicketReceiptDialog {
    private TicketReceiptDialog() {}

    public static void show(Window owner, Booking booking) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("Chi tiết vé — " + booking.getBookingCode());

        VBox content = new VBox(14);
        content.setPadding(new Insets(22));

        // Header
        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox hb = new VBox(3);
        Label title = new Label("Đơn đặt vé: " + booking.getBookingCode());
        title.getStyleClass().add("page-title");
        Label sub = new Label((booking.getMovieTitle() != null ? booking.getMovieTitle() : "")
                + " • " + (booking.getShowtimeStart() != null ? FormatUtil.dateTime(booking.getShowtimeStart()) : ""));
        sub.getStyleClass().add("muted-text");
        hb.getChildren().addAll(title, sub);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        head.getChildren().addAll(hb, sp, UiHelper.statusBadge(booking.getPaymentStatus()));

        // Meta box
        VBox meta = new VBox(4);
        meta.getStyleClass().add("card-compact");
        meta.getChildren().addAll(
                new Label("Rạp & phòng: " + nullSafe(booking.getCinemaName()) + " — " + nullSafe(booking.getTheaterName())),
                new Label("Khách hàng: " + booking.getDisplayCustomer()
                        + (booking.getCustomerPhone() != null ? " (" + booking.getCustomerPhone() + ")" : "")),
                new Label("Ngày đặt: " + (booking.getBookedAt() != null ? FormatUtil.dateTime(booking.getBookedAt()) : "-"))
        );

        content.getChildren().addAll(head, meta);

        // Tickets + QR (only PAID bookings get QR codes and PDF export)
        boolean isPaid = booking.getPaymentStatus() == com.cinema.model.BookingStatus.PAID;
        Label tkHead = new Label("Danh sách vé (" + booking.getTickets().size() + ")");
        tkHead.getStyleClass().add("section-title");
        content.getChildren().add(tkHead);

        for (Ticket tk : booking.getTickets()) {
            HBox row = new HBox(16);
            row.getStyleClass().add("card-compact");
            row.setAlignment(Pos.CENTER_LEFT);

            if (isPaid) {
                ImageView qrView = new ImageView(QrCodeUtil.toFxImage(tk.getTicketCode(), 110));
                qrView.setId("ticketQr-" + tk.getTicketCode());
                qrView.setFitWidth(96);
                qrView.setFitHeight(96);
                row.getChildren().add(qrView);
            } else {
                Label noQr = new Label("Không có\nmã QR");
                noQr.setId("ticketNoQr-" + tk.getTicketCode());
                noQr.getStyleClass().add("muted-text");
                noQr.setStyle("-fx-min-width: 96; -fx-alignment: center; -fx-text-alignment: center;");
                row.getChildren().add(noQr);
            }

            VBox info = new VBox(4);
            Label seatLbl = new Label("Ghế " + tk.getSeatLabel() + " • " + tk.getSeatType().getLabel()
                    + " • " + tk.getTicketType().getLabel());
            seatLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 14.5px;");
            Label codeLbl = new Label("Mã vé: " + tk.getTicketCode());
            codeLbl.setStyle("-fx-font-family: Consolas, monospace; -fx-font-weight: 700;");
            Label priceLbl = new Label("Giá: " + FormatUtil.money(tk.getPrice()));
            Label ciLbl = new Label(tk.getCheckedInAt() != null
                    ? "Đã soát cổng lúc: " + FormatUtil.dateTime(tk.getCheckedInAt())
                    : (isPaid ? "Chưa soát cổng" : "Vé chưa thanh toán hoặc không còn hiệu lực"));
            ciLbl.getStyleClass().add("muted-text");
            info.getChildren().addAll(seatLbl, codeLbl, priceLbl, ciLbl);

            row.getChildren().add(info);
            content.getChildren().add(row);
        }

        // Food orders
        if (booking.getFoodOrders() != null && !booking.getFoodOrders().isEmpty()) {
            Label fdHead = new Label("Bắp nước & Combo");
            fdHead.getStyleClass().add("section-title");
            content.getChildren().add(fdHead);
            VBox fdBox = new VBox(4);
            fdBox.getStyleClass().add("card-compact");
            for (FoodOrder fo : booking.getFoodOrders()) {
                HBox r = new HBox();
                Label name = new Label(fo.getQuantity() + " × " + fo.getDisplayName());
                Region rsp = new Region();
                HBox.setHgrow(rsp, Priority.ALWAYS);
                Label amt = new Label(FormatUtil.money(fo.getLineTotal()));
                amt.setStyle("-fx-font-weight: 600;");
                r.getChildren().addAll(name, rsp, amt);
                fdBox.getChildren().add(r);
            }
            content.getChildren().add(fdBox);
        }

        // Summary
        VBox sum = new VBox(5);
        sum.getStyleClass().add("card-compact");
        sum.getChildren().add(summaryRow("Tiền vé:", FormatUtil.money(booking.getTicketSubtotal()), false));
        if (booking.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
            sum.getChildren().add(summaryRow("Giảm giá" + (booking.getPromotionCode() != null ? " (" + booking.getPromotionCode() + ")" : "") + ":",
                    "-" + FormatUtil.money(booking.getDiscountAmount()), false));
        }
        sum.getChildren().add(summaryRow("Bắp nước:", FormatUtil.money(booking.getFoodSubtotal()), false));
        sum.getChildren().add(new Separator());
        sum.getChildren().add(summaryRow("TỔNG CỘNG:", FormatUtil.money(booking.getTotalAmount()), true));
        if (!booking.getPayments().isEmpty()) {
            Payment p = booking.getPayments().get(0);
            Label payLbl = new Label("Phương thức: " + p.getMethod().getLabel()
                    + " • Mã GD: " + nullSafe(p.getTransactionId())
                    + (p.getCashReceived() != null ? " • Khách đưa: " + FormatUtil.money(p.getCashReceived())
                    + " • Tiền thối: " + FormatUtil.money(p.getChangeAmount()) : ""));
            payLbl.getStyleClass().add("muted-text");
            payLbl.setWrapText(true);
            sum.getChildren().add(payLbl);
        }
        content.getChildren().add(sum);

        // Actions
        Button closeBtn = UiHelper.secondaryBtn("Đóng", null);
        closeBtn.setId("ticketCloseBtn");
        closeBtn.setOnAction(e -> dialog.close());
        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);
        if (isPaid) {
            Button pdfBtn = UiHelper.primaryBtn("Lưu vé PDF", FontAwesomeSolid.FILE_PDF);
            pdfBtn.setId("ticketSavePdfBtn");
            pdfBtn.setOnAction(e -> exportPdfWithChooser(dialog, booking));
            actions.getChildren().add(pdfBtn);
        }
        actions.getChildren().add(closeBtn);
        content.getChildren().add(actions);

        ScrollPane spRoot = new ScrollPane(content);
        spRoot.setFitToWidth(true);
        Scene scene = new Scene(spRoot, 680, 680);
        if (owner != null && owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
            scene.getRoot().getStyleClass().addAll(owner.getScene().getRoot().getStyleClass());
        }
        dialog.setScene(scene);
        dialog.showAndWait();
    }

    public static void exportPdfWithChooser(Window owner, Booking booking) {
        if (booking.getPaymentStatus() != com.cinema.model.BookingStatus.PAID) {
            UiHelper.toastWarning("Chỉ đơn đã thanh toán (PAID) mới được xuất vé PDF.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Lưu vé xem phim PDF");
        fc.setInitialFileName("ve-" + booking.getBookingCode() + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(owner);
        if (file == null) return;
        AsyncTask.runVoid(() -> PdfExportUtil.exportBookingTicketPdf(booking, file),
                () -> UiHelper.toastSuccess("Đã lưu vé PDF: " + file.getName()),
                ex -> UiHelper.showError("Lỗi xuất PDF", ex));
    }

    private static HBox summaryRow(String label, String value, boolean bold) {
        HBox r = new HBox();
        Label l = new Label(label);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label v = new Label(value);
        if (bold) {
            l.setStyle("-fx-font-weight: 800; -fx-font-size: 15px;");
            v.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #e53946;");
        }
        r.getChildren().addAll(l, sp, v);
        return r;
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }
}
