package com.cinema.ui.staff;

import com.cinema.app.AppServices;
import com.cinema.model.Booking;
import com.cinema.model.FoodItem;
import com.cinema.model.PaymentMethod;
import com.cinema.model.Promotion;
import com.cinema.model.Showtime;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.TicketType;
import com.cinema.model.User;
import com.cinema.service.BookingService;
import com.cinema.service.PricingService;
import com.cinema.ui.UiHelper;
import com.cinema.ui.customer.SeatMapPane;
import com.cinema.ui.customer.TicketReceiptDialog;
import com.cinema.util.AsyncTask;
import com.cinema.util.ConflictException;
import com.cinema.util.FormatUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Staff counter POS screen: sell tickets + food for walk-in customers with CASH (change calc)
 * or simulated online payment, and export QR/PDF ticket.
 */
public class PosView {
    public static volatile java.util.function.IntConsumer testSeatLoadDelayHook;

    private final BorderPane root;
    private final User actor;

    private final DatePicker datePicker = new DatePicker(LocalDate.now());
    private final ComboBox<Showtime> showtimePicker = new ComboBox<>();
    private final Set<Integer> selectedSeatIds = new LinkedHashSet<>();
    private final Map<Integer, ShowtimeSeat> seatById = new LinkedHashMap<>();
    private final Map<Integer, TicketType> ticketTypes = new LinkedHashMap<>();
    private final Map<Integer, FoodItem> foodById = new LinkedHashMap<>();
    private final Map<Integer, Integer> foodQty = new LinkedHashMap<>();
    private Promotion appliedPromo;
    private BigDecimal currentTotal = BigDecimal.ZERO;
    private final java.util.concurrent.atomic.AtomicLong showtimeReqSeq = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong seatReqSeq = new java.util.concurrent.atomic.AtomicLong();

    private final SeatMapPane seatMapPane;
    private final VBox seatHost = new VBox();
    private final VBox ticketTypeBox = new VBox(6);
    private final VBox foodBox = new VBox(6);
    private final TextField custNameField = new TextField();
    private final TextField custPhoneField = new TextField();
    private final TextField promoField = new TextField();
    private final Label promoStatus = new Label();
    private final TextField cashField = new TextField();
    private final Label changeLbl = new Label("0 ₫");
    private final Label ticketSubLbl = new Label("0 ₫");
    private final Label discountLbl = new Label("0 ₫");
    private final Label foodSubLbl = new Label("0 ₫");
    private final Label totalLbl = new Label("0 ₫");
    private final ToggleGroup payGroup = new ToggleGroup();
    private final Button sellBtn = UiHelper.primaryBtn("Xuất vé & Thanh toán", FontAwesomeSolid.PRINT);

    public PosView(User actor) {
        this.actor = actor;
        this.root = new BorderPane();
        this.seatMapPane = new SeatMapPane(selectedSeatIds, this::toggleSeat);

        // Top selector bar
        HBox top = new HBox(10);
        top.setPadding(new Insets(14, 22, 10, 22));
        top.setAlignment(Pos.CENTER_LEFT);
        showtimePicker.setPromptText("Chọn suất chiếu...");
        showtimePicker.setPrefWidth(480);
        showtimePicker.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(Showtime item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : formatShowtime(item));
            }
        });
        showtimePicker.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(Showtime item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : formatShowtime(item));
            }
        });
        datePicker.setId("posDatePicker");
        datePicker.setOnAction(e -> loadShowtimes());
        showtimePicker.setId("posShowtimePicker");
        showtimePicker.setOnAction(e -> loadSeats());

        Button reloadBtn = UiHelper.secondaryBtn("Tải lại", FontAwesomeSolid.SYNC_ALT);
        reloadBtn.setOnAction(e -> { loadShowtimes(); loadFood(); });
        top.getChildren().addAll(new Label("Ngày:"), datePicker, new Label("Suất chiếu:"), showtimePicker, reloadBtn);
        root.setTop(top);

        // Left: seat map, ticket types, food
        VBox left = new VBox(14);
        left.setPadding(new Insets(6, 10, 24, 22));
        VBox seatCard = new VBox(10, sectionLbl("1. Sơ đồ ghế"), seatHost);
        seatCard.getStyleClass().add("card");
        VBox ttCard = new VBox(8, sectionLbl("2. Loại vé"), ticketTypeBox);
        ttCard.getStyleClass().add("card");
        VBox fdCard = new VBox(8, sectionLbl("3. Bắp nước & Combo"), foodBox);
        fdCard.getStyleClass().add("card");
        left.getChildren().addAll(seatCard, ttCard, fdCard);
        ScrollPane leftScroll = new ScrollPane(left);
        leftScroll.setFitToWidth(true);
        root.setCenter(leftScroll);

        // Right: walk-in info + promo + payment + cash change
        VBox right = new VBox(12);
        right.setPadding(new Insets(6, 22, 24, 10));
        right.setPrefWidth(365);
        right.setMinWidth(330);

        VBox guestCard = new VBox(8);
        guestCard.getStyleClass().add("card");
        custNameField.setPromptText("Tên khách (không bắt buộc)");
        custPhoneField.setPromptText("SĐT khách (không bắt buộc)");
        guestCard.getChildren().addAll(sectionLbl("Khách hàng vãng lai"), custNameField, custPhoneField);

        VBox promoCard = new VBox(8);
        promoCard.getStyleClass().add("card");
        promoField.setPromptText("Mã khuyến mãi (vd: GIAM10)");
        Button applyPromo = UiHelper.secondaryBtn("Áp dụng", null);
        applyPromo.setOnAction(e -> checkPromo());
        HBox pr = new HBox(8, promoField, applyPromo);
        HBox.setHgrow(promoField, Priority.ALWAYS);
        promoStatus.setWrapText(true);
        promoCard.getChildren().addAll(sectionLbl("Khuyến mãi"), pr, promoStatus);

        VBox payCard = new VBox(8);
        payCard.getStyleClass().add("card");
        RadioButton rbCash = new RadioButton(PaymentMethod.CASH.getLabel());
        rbCash.setUserData(PaymentMethod.CASH); rbCash.setToggleGroup(payGroup); rbCash.setSelected(true);
        RadioButton rbVn = new RadioButton(PaymentMethod.VNPAY.getLabel());
        rbVn.setUserData(PaymentMethod.VNPAY); rbVn.setToggleGroup(payGroup);
        RadioButton rbMomo = new RadioButton(PaymentMethod.MOMO.getLabel());
        rbMomo.setUserData(PaymentMethod.MOMO); rbMomo.setToggleGroup(payGroup);
        RadioButton rbBank = new RadioButton(PaymentMethod.BANKING.getLabel());
        rbBank.setUserData(PaymentMethod.BANKING); rbBank.setToggleGroup(payGroup);

        cashField.setId("posCashField");
        cashField.setPromptText("Tiền khách đưa (VNĐ)");
        cashField.textProperty().addListener((o, ov, nv) -> recalcChange());
        changeLbl.setId("posChangeLbl");
        changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #22c55e;");

        VBox cashBox = new VBox(6, new Label("Tiền khách đưa (tiền mặt):"), cashField, sumRow("Tiền thối lại:", changeLbl));
        payGroup.selectedToggleProperty().addListener((o, ov, nv) -> {
            boolean isCash = nv != null && nv.getUserData() == PaymentMethod.CASH;
            cashBox.setVisible(isCash);
            cashBox.setManaged(isCash);
        });

        totalLbl.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #e53946;");
        sellBtn.setId("posSellBtn");
        sellBtn.setMaxWidth(Double.MAX_VALUE);
        sellBtn.setOnAction(e -> submitSale());

        payCard.getChildren().addAll(
                sectionLbl("Thanh toán tại quầy"),
                sumRow("Tiền vé:", ticketSubLbl),
                sumRow("Giảm giá:", discountLbl),
                sumRow("Bắp nước:", foodSubLbl),
                new Separator(),
                sumRow("TỔNG TIỀN:", totalLbl),
                rbCash, rbVn, rbMomo, rbBank,
                cashBox,
                sellBtn
        );

        right.getChildren().addAll(guestCard, promoCard, payCard);
        ScrollPane rightScroll = new ScrollPane(right);
        rightScroll.setFitToWidth(true);
        root.setRight(rightScroll);

        loadShowtimes();
        loadFood();
        updateTotals();
    }

    private String formatShowtime(Showtime s) {
        return String.format("%s %s | %s | %s - %s (%s) | Còn %d ghế",
                FormatUtil.dateFromDateTime(s.getStartTime()),
                FormatUtil.time(s.getStartTime()),
                s.getMovieTitle(),
                s.getCinemaName(),
                s.getTheaterName(),
                FormatUtil.money(s.getBasePrice()),
                s.getAvailableSeats());
    }

    private void loadShowtimes() {
        long seq = showtimeReqSeq.incrementAndGet();
        LocalDate d = datePicker.getValue();
        AsyncTask.run(() -> AppServices.SHOWTIME.findShowtimes(
                null, actor.getStaffCinemaId(), null, d, true, false),
                list -> {
                    if (seq != showtimeReqSeq.get()) return;
                    showtimePicker.getItems().setAll(list);
                    if (!list.isEmpty()) {
                        showtimePicker.getSelectionModel().selectFirst();
                    } else {
                        seatHost.getChildren().setAll(UiHelper.emptyState(
                                FontAwesomeSolid.CLOCK, "Không có suất chiếu sắp tới", "Hãy chọn ngày khác."));
                    }
                }, ex -> UiHelper.showError("Lỗi tải suất chiếu", ex));
    }

    private void loadSeats() {
        Showtime st = showtimePicker.getValue();
        if (st == null) return;
        long seq = seatReqSeq.incrementAndGet();
        selectedSeatIds.clear();
        ticketTypes.clear();
        int stId = st.getId();
        AsyncTask.run(() -> {
            AppServices.BOOKING.expireOverdueBookings();
            List<ShowtimeSeat> list = AppServices.SHOWTIME.getShowtimeSeats(stId);
            java.util.function.IntConsumer hook = testSeatLoadDelayHook;
            if (hook != null) hook.accept(stId);
            return list;
        }, seats -> {
            if (seq != seatReqSeq.get()) return;
            seatById.clear();
            for (ShowtimeSeat ss : seats) seatById.put(ss.getSeatId(), ss);
            seatMapPane.render(seats);
            seatHost.getChildren().setAll(seatMapPane);
            refreshTicketTypes();
            updateTotals();
        }, ex -> UiHelper.showError("Lỗi tải ghế", ex));
    }

    private void loadFood() {
        AsyncTask.run(() -> AppServices.CATALOG.listFoodItems(true), items -> {
            foodBox.getChildren().clear();
            foodById.clear();
            foodQty.clear();
            for (FoodItem fi : items) {
                foodById.put(fi.getId(), fi);
                HBox r = new HBox(10);
                r.getStyleClass().add("card-compact");
                r.setAlignment(Pos.CENTER_LEFT);
                Label n = new Label(fi.getDisplayName() + " — " + FormatUtil.money(fi.getPrice()) + " (Còn " + fi.getStockQuantity() + ")");
                n.setStyle("-fx-font-weight: 600;");
                Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
                Spinner<Integer> spn = new Spinner<>(0, Math.max(0, fi.getStockQuantity()), 0);
                spn.setId("posFoodSpinner-" + fi.getId());
                spn.setPrefWidth(80);
                spn.setDisable(fi.getStockQuantity() <= 0);
                spn.valueProperty().addListener((o, ov, nv) -> {
                    foodQty.put(fi.getId(), nv != null ? nv : 0);
                    updateTotals();
                });
                r.getChildren().addAll(n, sp, spn);
                foodBox.getChildren().add(r);
            }
        }, ex -> UiHelper.showError("Lỗi tải bắp nước", ex));
    }

    private void toggleSeat(ShowtimeSeat ss) {
        if (selectedSeatIds.contains(ss.getSeatId())) {
            selectedSeatIds.remove(ss.getSeatId());
            ticketTypes.remove(ss.getSeatId());
        } else {
            selectedSeatIds.add(ss.getSeatId());
            ticketTypes.put(ss.getSeatId(), TicketType.ADULT);
        }
        refreshTicketTypes();
        updateTotals();
    }

    private void refreshTicketTypes() {
        ticketTypeBox.getChildren().clear();
        if (selectedSeatIds.isEmpty()) {
            Label l = new Label("Chưa chọn ghế nào.");
            l.getStyleClass().add("muted-text");
            ticketTypeBox.getChildren().add(l);
            return;
        }
        for (int sid : selectedSeatIds) {
            ShowtimeSeat ss = seatById.get(sid);
            if (ss == null) continue;
            HBox r = new HBox(10);
            r.getStyleClass().add("card-compact");
            r.setAlignment(Pos.CENTER_LEFT);
            Label l = new Label("Ghế " + ss.getSeatLabel() + " (" + ss.getSeatType().getLabel() + ")");
            l.setStyle("-fx-font-weight: 700; -fx-min-width: 120;");
            ComboBox<TicketType> cb = new ComboBox<>();
            cb.getItems().addAll(TicketType.values());
            cb.setValue(ticketTypes.getOrDefault(sid, TicketType.ADULT));
            Label price = new Label(FormatUtil.money(PricingService.calculateTicketPrice(ss, cb.getValue())));
            cb.setOnAction(e -> {
                ticketTypes.put(sid, cb.getValue());
                price.setText(FormatUtil.money(PricingService.calculateTicketPrice(ss, cb.getValue())));
                updateTotals();
            });
            Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
            r.getChildren().addAll(l, cb, sp, price);
            ticketTypeBox.getChildren().add(r);
        }
    }

    private void checkPromo() {
        String code = promoField.getText().trim();
        if (code.isEmpty()) {
            appliedPromo = null;
            promoStatus.setText("");
            updateTotals();
            return;
        }
        AsyncTask.run(() -> AppServices.BOOKING.validatePromotionCode(code),
                p -> {
                    appliedPromo = p;
                    promoStatus.setText("Áp dụng " + p.getCode() + " (-" + p.getDiscountPercentage().stripTrailingZeros().toPlainString() + "% vé)");
                    promoStatus.setStyle("-fx-text-fill: #22c55e; -fx-font-weight: 600;");
                    updateTotals();
                }, ex -> {
                    appliedPromo = null;
                    promoStatus.setText(UiHelper.friendlyErrorMessage(ex));
                    promoStatus.setStyle("-fx-text-fill: #f87171;");
                    updateTotals();
                });
    }

    private void updateTotals() {
        List<BigDecimal> tPrices = new ArrayList<>();
        for (int sid : selectedSeatIds) {
            ShowtimeSeat ss = seatById.get(sid);
            if (ss != null) tPrices.add(PricingService.calculateTicketPrice(ss, ticketTypes.getOrDefault(sid, TicketType.ADULT)));
        }
        List<PricingService.FoodLine> fl = new ArrayList<>();
        foodQty.forEach((fid, qty) -> {
            FoodItem fi = foodById.get(fid);
            if (fi != null && qty > 0) fl.add(new PricingService.FoodLine(fi.getPrice(), qty));
        });
        PricingService.PriceBreakdown bd = PricingService.calculateTotal(tPrices, appliedPromo, fl, LocalDate.now());
        currentTotal = bd.totalAmount();
        ticketSubLbl.setText(FormatUtil.money(bd.ticketSubtotal()));
        discountLbl.setText(bd.discountAmount().compareTo(BigDecimal.ZERO) > 0 ? "-" + FormatUtil.money(bd.discountAmount()) : "0 ₫");
        foodSubLbl.setText(FormatUtil.money(bd.foodSubtotal()));
        totalLbl.setText(FormatUtil.money(bd.totalAmount()));
        sellBtn.setDisable(selectedSeatIds.isEmpty() || showtimePicker.getValue() == null);
        recalcChange();
    }

    private void recalcChange() {
        String raw = cashField.getText() != null ? cashField.getText().trim() : "";
        if (raw.isEmpty()) {
            changeLbl.setText("0 ₫");
            changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #94a3b8;");
            return;
        }
        try {
            BigDecimal received = FormatUtil.parseMoney(raw);
            if (received.compareTo(BigDecimal.ZERO) < 0) {
                changeLbl.setText("Không hợp lệ");
                changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #f87171;");
                return;
            }
            BigDecimal diff = received.subtract(currentTotal);
            if (diff.compareTo(BigDecimal.ZERO) < 0) {
                changeLbl.setText("Thiếu " + FormatUtil.money(diff.abs()));
                changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #f87171;");
            } else {
                changeLbl.setText(FormatUtil.money(diff));
                changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #22c55e;");
            }
        } catch (NumberFormatException ignored) {
            changeLbl.setText("Không hợp lệ");
            changeLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #f87171;");
        }
    }

    private void submitSale() {
        Showtime st = showtimePicker.getValue();
        if (st == null || selectedSeatIds.isEmpty()) return;
        PaymentMethod method = (PaymentMethod) payGroup.getSelectedToggle().getUserData();
        BigDecimal cashReceived = null;
        if (method == PaymentMethod.CASH) {
            String raw = cashField.getText() != null ? cashField.getText().trim() : "";
            if (raw.isEmpty()) {
                UiHelper.toastWarning("Vui lòng nhập số tiền khách đưa.");
                return;
            }
            try {
                cashReceived = FormatUtil.parseMoney(raw);
            } catch (NumberFormatException ex) {
                UiHelper.toastWarning("Số tiền khách đưa không hợp lệ.");
                return;
            }
            if (cashReceived.compareTo(BigDecimal.ZERO) < 0 || cashReceived.compareTo(currentTotal) < 0) {
                UiHelper.toastWarning("Tiền khách đưa chưa đủ tổng tiền.");
                return;
            }
        }

        List<BookingService.SeatSelection> seats = new ArrayList<>();
        for (int sid : selectedSeatIds) seats.add(new BookingService.SeatSelection(sid, ticketTypes.getOrDefault(sid, TicketType.ADULT)));
        List<BookingService.FoodSelection> foods = new ArrayList<>();
        foodQty.forEach((fid, q) -> { if (q > 0) foods.add(new BookingService.FoodSelection(fid, q)); });
        String promo = appliedPromo != null ? appliedPromo.getCode() : null;
        BigDecimal finalCash = cashReceived;

        sellBtn.setDisable(true);
        sellBtn.setText("Đang xuất vé...");
        AsyncTask.run(() -> AppServices.BOOKING.createAndPayCounterSale(
                actor, st.getId(), seats, foods, promo,
                custNameField.getText(), custPhoneField.getText(), method, finalCash),
                paid -> {
            sellBtn.setDisable(false);
            sellBtn.setText("Xuất vé & Thanh toán");
            UiHelper.toastSuccess("Bán vé thành công! Mã đơn: " + paid.getBookingCode());
            TicketReceiptDialog.show(root.getScene().getWindow(), paid);
            custNameField.clear();
            custPhoneField.clear();
            cashField.clear();
            promoField.clear();
            promoStatus.setText("");
            appliedPromo = null;
            loadSeats();
            loadFood();
        }, ex -> {
            sellBtn.setDisable(false);
            sellBtn.setText("Xuất vé & Thanh toán");
            UiHelper.showError("Lỗi bán vé", ex);
            if (ex instanceof ConflictException) loadSeats();
        });
    }

    private Label sectionLbl(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("section-title");
        return l;
    }

    private HBox sumRow(String l, Label v) {
        HBox h = new HBox();
        Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
        h.getChildren().addAll(new Label(l), sp, v);
        return h;
    }

    public Parent getRoot() {
        return root;
    }
}
