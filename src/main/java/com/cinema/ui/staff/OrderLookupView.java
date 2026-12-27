package com.cinema.ui.staff;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.BookingStatus;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.ui.customer.TicketReceiptDialog;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

/** Shared Staff/Admin order lookup & management table (reprint PDF, cancel/refund). */
public class OrderLookupView {
    private final VBox root;
    private final User actor;

    private final TextField keywordField = new TextField();
    private final DatePicker fromPicker = new DatePicker();
    private final DatePicker toPicker = new DatePicker();
    private final ComboBox<BookingStatus> statusFilter = new ComboBox<>();
    private final TableView<Booking> table = new TableView<>();

    public OrderLookupView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        // Filters
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        keywordField.setId("orderLookupKeyword");
        keywordField.setPromptText("Mã đơn, tên đăng nhập, SĐT hoặc tên khách...");
        keywordField.setPrefWidth(290);
        keywordField.setOnAction(e -> load());
        fromPicker.setPromptText("Từ ngày");
        fromPicker.setPrefWidth(135);
        toPicker.setPromptText("Đến ngày");
        toPicker.setPrefWidth(135);
        statusFilter.setPromptText("Trạng thái");
        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(BookingStatus.values());
        statusFilter.setOnAction(e -> load());

        Button searchBtn = UiHelper.primaryBtn("Tra cứu", FontAwesomeSolid.SEARCH);
        searchBtn.setId("orderLookupSearchBtn");
        searchBtn.setOnAction(e -> load());
        Button clearBtn = UiHelper.secondaryBtn("Xóa lọc", FontAwesomeSolid.TIMES);
        clearBtn.setOnAction(e -> {
            keywordField.clear();
            fromPicker.setValue(null);
            toPicker.setValue(null);
            statusFilter.setValue(null);
            load();
        });
        bar.getChildren().addAll(keywordField, fromPicker, toPicker, statusFilter, searchBtn, clearBtn);

        VBox tableCard = new VBox(10);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        setupTable();
        VBox.setVgrow(table, Priority.ALWAYS);
        tableCard.getChildren().add(table);

        root.getChildren().addAll(bar, tableCard);
        load();
    }

    private void setupTable() {
        table.setId("orderLookupTable");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<Booking, String> cCode = new TableColumn<>("Mã đơn");
        cCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getBookingCode()));
        TableColumn<Booking, String> cMovie = new TableColumn<>("Phim");
        cMovie.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMovieTitle()));
        TableColumn<Booking, String> cShow = new TableColumn<>("Suất chiếu");
        cShow.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.dateTime(d.getValue().getShowtimeStart())));
        TableColumn<Booking, String> cCust = new TableColumn<>("Khách hàng");
        cCust.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDisplayCustomer()));
        TableColumn<Booking, String> cSeats = new TableColumn<>("Ghế");
        cSeats.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSeatSummary()));
        TableColumn<Booking, String> cTotal = new TableColumn<>("Tổng tiền");
        cTotal.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().getTotalAmount())));
        TableColumn<Booking, String> cMethod = new TableColumn<>("TT");
        cMethod.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getPaymentMethod() != null ? d.getValue().getPaymentMethod() : "-"));
        TableColumn<Booking, BookingStatus> cStatus = new TableColumn<>("Trạng thái");
        cStatus.setCellValueFactory(d -> new javafx.beans.property.SimpleObjectProperty<>(d.getValue().getPaymentStatus()));
        cStatus.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(BookingStatus s, boolean empty) {
                super.updateItem(s, empty);
                setGraphic(empty || s == null ? null : UiHelper.statusBadge(s));
                setText(null);
            }
        });
        TableColumn<Booking, Void> cAct = new TableColumn<>("Thao tác");
        cAct.setMinWidth(210);
        cAct.setCellFactory(col -> new TableCell<>() {
            final Button viewBtn = UiHelper.secondaryBtn("In vé / PDF", FontAwesomeSolid.PRINT);
            final Button refundBtn = UiHelper.dangerBtn("Hủy/Hoàn", FontAwesomeSolid.UNDO);
            final HBox box = new HBox(6, viewBtn, refundBtn);
            {
                viewBtn.getStyleClass().add("btn-sm");
                refundBtn.getStyleClass().add("btn-sm");
                box.setAlignment(Pos.CENTER_LEFT);
                viewBtn.setOnAction(e -> {
                    Booking b = getTableView().getItems().get(getIndex());
                    AsyncTask.run(() -> AppServices.BOOKING.getBookingDetail(actor, b.getId()),
                            full -> TicketReceiptDialog.show(root.getScene().getWindow(), full),
                            ex -> UiHelper.showError("Lỗi", ex));
                });
                refundBtn.setOnAction(e -> {
                    Booking b = getTableView().getItems().get(getIndex());
                    if (!UiHelper.confirm(root.getScene().getWindow(), "Xác nhận hủy/hoàn vé",
                            "Bạn chắc chắn muốn hủy/hoàn đơn " + b.getBookingCode() + "?", "Đồng ý", true)) return;
                    AsyncTask.run(() -> AppServices.BOOKING.cancelOrRefundBooking(actor, b.getId()),
                            res -> {
                                UiHelper.toastSuccess("Đã cập nhật: " + res.getPaymentStatus().getLabel());
                                load();
                            }, ex -> UiHelper.showError("Không thể hoàn vé", ex));
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Booking b = getTableView().getItems().get(getIndex());
                boolean isPaid = b.getPaymentStatus() == BookingStatus.PAID;
                viewBtn.setText(isPaid ? "In vé / PDF" : "Chi tiết");
                boolean canCancel = b.getPaymentStatus() == BookingStatus.PENDING || isPaid;
                refundBtn.setDisable(!canCancel);
                setGraphic(box);
            }
        });

        table.getColumns().addAll(cCode, cMovie, cShow, cCust, cSeats, cTotal, cMethod, cStatus, cAct);
        table.setPlaceholder(new Label("Không tìm thấy đơn đặt vé nào."));
    }

    private void load() {
        AsyncTask.run(() -> AppServices.BOOKING.searchBookings(
                actor, keywordField.getText(), fromPicker.getValue(), toPicker.getValue(), statusFilter.getValue()),
                list -> table.getItems().setAll(list),
                ex -> UiHelper.showError("Lỗi tra cứu đơn", ex));
    }

    public Parent getRoot() {
        return root;
    }
}
