package com.cinema.ui.customer;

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
import com.cinema.util.AsyncTask;
import com.cinema.util.ConflictException;
import com.cinema.util.FormatUtil;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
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
import javafx.scene.paint.Color;
import javafx.util.Duration;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Complete multi-section customer booking flow:
 * 1. Seat map -> 2. Ticket type per seat -> 3. Food & drinks -> 4. Promo -> Hold seats (5-min countdown) -> Simulated payment -> QR/PDF.
 */
public class BookingFlowView {
    public static volatile java.util.function.BiConsumer<Long, Integer> testSeatLoadDelayHook;

    private final BorderPane root;
    private final User actor;
    private Showtime showtime;
    private final Runnable onBack;

    private final Set<Integer> selectedSeatIds = new LinkedHashSet<>();
    private final Map<Integer, ShowtimeSeat> seatMapById = new LinkedHashMap<>();
    private final Map<Integer, TicketType> ticketTypes = new LinkedHashMap<>();
    private final Map<Integer, FoodItem> foodItemById = new LinkedHashMap<>();
    private final Map<Integer, Integer> foodQuantities = new LinkedHashMap<>();
    private Promotion appliedPromo = null;
    private Booking heldBooking = null;
    private Timeline countdownTimeline;
    private final java.util.concurrent.atomic.AtomicLong seatReqSeq = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong foodReqSeq = new java.util.concurrent.atomic.AtomicLong();

    private final SeatMapPane seatMapPane;
    private final VBox ticketTypeBox = new VBox(8);
    private final VBox foodBox = new VBox(8);
    private final TextField promoField = new TextField();
    private final Label promoStatus = new Label();
    private final Label ticketSubLbl = new Label("0 ₫");
    private final Label discountLbl = new Label("0 ₫");
    private final Label foodSubLbl = new Label("0 ₫");
    private final Label totalLbl = new Label("0 ₫");
    private final Button holdBtn = UiHelper.primaryBtn("Giữ ghế (5 phút)", FontAwesomeSolid.LOCK);
    private final Button reloadBtn = UiHelper.secondaryBtn("Tải lại sơ đồ", FontAwesomeSolid.SYNC_ALT);
    private final Button applyPromoBtn = UiHelper.secondaryBtn("Áp dụng", null);
    private final List<Spinner<Integer>> foodSpinners = new ArrayList<>();
    private final VBox paymentCard = new VBox(12);
    private final Label countdownLbl = new Label("05:00");
    private final VBox seatHost = new VBox();

    public BookingFlowView(User actor, Showtime showtime, Runnable onBack) {
        this.actor = actor;
        this.showtime = showtime;
        this.onBack = onBack;
        this.root = new BorderPane();
        // Ensure countdown timeline always stops when leaving this view or logging out
        this.root.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) stopCountdown();
        });

        seatMapPane = new SeatMapPane(selectedSeatIds, this::toggleSeat);

        // Top showtime info bar
        HBox top = new HBox(14);
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(14, 22, 10, 22));
        Button backBtn = UiHelper.secondaryBtn("Quay lại", FontAwesomeSolid.ARROW_LEFT);
        backBtn.setOnAction(e -> {
            stopCountdown();
            onBack.run();
        });
        VBox info = new VBox(2);
        Label t = new Label(showtime.getMovieTitle() + " (" + showtime.getMovieRating() + ")");
        t.setStyle("-fx-font-size: 16.5px; -fx-font-weight: 800;");
        Label s = new Label(FormatUtil.dateTime(showtime.getStartTime())
                + " • " + showtime.getCinemaName() + " — " + showtime.getTheaterName()
                + " (" + showtime.getScreenType().getLabel() + ")"
                + " • Giá cơ bản: " + FormatUtil.money(showtime.getBasePrice()));
        s.getStyleClass().add("muted-text");
        info.getChildren().addAll(t, s);
        top.getChildren().addAll(backBtn, info);
        root.setTop(top);

        // Center scrollable workspace
        VBox leftCol = new VBox(16);
        leftCol.setPadding(new Insets(6, 12, 24, 22));

        VBox seatCard = new VBox(10);
        seatCard.getStyleClass().add("card");
        HBox seatHead = new HBox(10);
        seatHead.setAlignment(Pos.CENTER_LEFT);
        Label sTitle = new Label("1. Chọn ghế");
        sTitle.getStyleClass().add("section-title");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        reloadBtn.setId("bookingReloadSeatsBtn");
        reloadBtn.getStyleClass().add("btn-sm");
        reloadBtn.setOnAction(e -> loadSeats());
        seatHead.getChildren().addAll(sTitle, sp, reloadBtn);
        seatHost.getChildren().setAll(UiHelper.loadingState("Đang tải sơ đồ ghế..."));
        seatCard.getChildren().addAll(seatHead, seatHost);

        VBox ttCard = new VBox(10);
        ttCard.getStyleClass().add("card");
        Label ttTitle = new Label("2. Chọn loại vé cho từng ghế");
        ttTitle.getStyleClass().add("section-title");
        ttCard.getChildren().addAll(ttTitle, ticketTypeBox);

        VBox fdCard = new VBox(10);
        fdCard.getStyleClass().add("card");
        Label fdTitle = new Label("3. Bắp nước & Combo (tùy chọn)");
        fdTitle.getStyleClass().add("section-title");
        fdCard.getChildren().addAll(fdTitle, foodBox);

        leftCol.getChildren().addAll(seatCard, ttCard, fdCard);

        ScrollPane leftScroll = new ScrollPane(leftCol);
        leftScroll.setFitToWidth(true);
        root.setCenter(leftScroll);

        // Right summary & payment panel
        VBox rightCol = new VBox(14);
        rightCol.setPadding(new Insets(6, 22, 24, 10));
        rightCol.setPrefWidth(365);
        rightCol.setMinWidth(330);

        VBox promoCard = new VBox(8);
        promoCard.getStyleClass().add("card");
        Label pTitle = new Label("Mã khuyến mãi");
        pTitle.getStyleClass().add("section-title");
        promoField.setId("bookingPromoField");
        promoField.setPromptText("Nhập mã (vd: GIAM10)");
        applyPromoBtn.setId("bookingApplyPromoBtn");
        applyPromoBtn.setOnAction(e -> applyPromo());
        HBox promoRow = new HBox(8, promoField, applyPromoBtn);
        HBox.setHgrow(promoField, Priority.ALWAYS);
        promoStatus.setWrapText(true);
        Label promoHint = new Label("Lưu ý: Mã giảm giá chỉ áp dụng trên tiền vé, không giảm bắp nước.");
        promoHint.getStyleClass().add("muted-text");
        promoHint.setWrapText(true);
        promoCard.getChildren().addAll(pTitle, promoRow, promoStatus, promoHint);

        VBox sumCard = new VBox(8);
        sumCard.getStyleClass().add("card");
        Label sumTitle = new Label("Tóm tắt đơn hàng");
        sumTitle.getStyleClass().add("section-title");
        foodSubLbl.setId("bookingFoodSubLbl");
        totalLbl.setId("bookingTotalLbl");
        totalLbl.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #e53946;");
        holdBtn.setId("bookingHoldBtn");
        holdBtn.setMaxWidth(Double.MAX_VALUE);
        holdBtn.setOnAction(e -> holdSeats());
        sumCard.getChildren().addAll(
                sumTitle,
                sumRow("Tiền vé:", ticketSubLbl),
                sumRow("Giảm giá:", discountLbl),
                sumRow("Bắp nước:", foodSubLbl),
                new Separator(),
                sumRow("Tổng thanh toán:", totalLbl),
                holdBtn
        );

        buildPaymentCard();
        paymentCard.setVisible(false);
        paymentCard.setManaged(false);

        rightCol.getChildren().addAll(promoCard, sumCard, paymentCard);
        ScrollPane rightScroll = new ScrollPane(rightCol);
        rightScroll.setFitToWidth(true);
        root.setRight(rightScroll);

        refreshTicketTypes();
        updateTotals();
        loadSeats();
        loadFood();
    }

    public void switchShowtimeForTest(Showtime nextShowtime) {
        this.showtime = nextShowtime;
        this.selectedSeatIds.clear();
        this.ticketTypes.clear();
        loadSeats();
    }

    private void loadSeats() {
        long seq = seatReqSeq.incrementAndGet();
        int stId = showtime.getId();
        AsyncTask.run(() -> {
            AppServices.BOOKING.expireOverdueBookings();
            List<ShowtimeSeat> list = AppServices.SHOWTIME.getShowtimeSeats(stId);
            java.util.function.BiConsumer<Long, Integer> hook = testSeatLoadDelayHook;
            if (hook != null) hook.accept(seq, stId);
            return list;
        }, seats -> {
            if (seq != seatReqSeq.get()) return;
            seatMapById.clear();
            for (ShowtimeSeat ss : seats) {
                seatMapById.put(ss.getSeatId(), ss);
            }
            // Remove any selected seats no longer available
            selectedSeatIds.removeIf(id -> {
                ShowtimeSeat s = seatMapById.get(id);
                return s == null || !s.isSelectable();
            });
            ticketTypes.keySet().retainAll(selectedSeatIds);
            seatMapPane.render(seats);
            seatHost.getChildren().setAll(seatMapPane);
            refreshTicketTypes();
            updateTotals();
        }, ex -> {
            seatHost.getChildren().setAll(new Label("Lỗi tải sơ đồ ghế: " + ex.getMessage()));
            UiHelper.showError("Lỗi tải ghế", ex);
        });
    }

    private void loadFood() {
        long seq = foodReqSeq.incrementAndGet();
        AsyncTask.run(() -> AppServices.CATALOG.listFoodItems(true), items -> {
            if (seq != foodReqSeq.get()) return;
            foodBox.getChildren().clear();
            foodItemById.clear();
            foodQuantities.clear();
            foodSpinners.clear();
            if (items.isEmpty()) {
                foodBox.getChildren().add(new Label("Hiện không có món bắp nước nào."));
                updateTotals();
                return;
            }
            for (FoodItem fi : items) {
                foodItemById.put(fi.getId(), fi);
                HBox row = new HBox(12);
                row.getStyleClass().add("card-compact");
                row.setAlignment(Pos.CENTER_LEFT);

                VBox info = new VBox(2);
                Label n = new Label(fi.getDisplayName());
                n.setStyle("-fx-font-weight: 700;");
                Label p = new Label(FormatUtil.money(fi.getPrice()) + " • Còn " + fi.getStockQuantity());
                p.getStyleClass().add("muted-text");
                info.getChildren().addAll(n, p);

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);

                Spinner<Integer> qtySpinner = new Spinner<>(0, Math.max(0, fi.getStockQuantity()), 0);
                qtySpinner.setId("bookingFoodSpinner-" + fi.getId());
                qtySpinner.setPrefWidth(82);
                qtySpinner.setDisable(fi.getStockQuantity() <= 0 || heldBooking != null);
                foodSpinners.add(qtySpinner);
                qtySpinner.valueProperty().addListener((obs, oldV, newV) -> {
                    foodQuantities.put(fi.getId(), newV != null ? newV : 0);
                    updateTotals();
                });

                row.getChildren().addAll(info, sp, qtySpinner);
                foodBox.getChildren().add(row);
            }
            updateTotals();
        }, ex -> UiHelper.showError("Lỗi tải bắp nước", ex));
    }

    private void toggleSeat(ShowtimeSeat ss) {
        if (heldBooking != null) {
            UiHelper.toastWarning("Đang giữ ghế chờ thanh toán. Hủy đơn giữ nếu muốn đổi ghế.");
            return;
        }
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
            Label empty = new Label("Chưa chọn ghế nào. Vui lòng chọn ghế ở sơ đồ bên trên.");
            empty.getStyleClass().add("muted-text");
            ticketTypeBox.getChildren().add(empty);
            return;
        }
        List<Integer> ordered = new ArrayList<>(selectedSeatIds);
        ordered.sort(Comparator.comparing(id -> seatMapById.get(id) != null ? seatMapById.get(id).getSeatLabel() : ""));
        for (int seatId : ordered) {
            ShowtimeSeat ss = seatMapById.get(seatId);
            if (ss == null) continue;
            TicketType curType = ticketTypes.getOrDefault(seatId, TicketType.ADULT);

            HBox row = new HBox(12);
            row.getStyleClass().add("card-compact");
            row.setAlignment(Pos.CENTER_LEFT);

            Label seatLbl = new Label("Ghế " + ss.getSeatLabel() + " (" + ss.getSeatType().getLabel() + ")");
            seatLbl.setStyle("-fx-font-weight: 700; -fx-min-width: 130;");

            ComboBox<TicketType> cb = new ComboBox<>();
            cb.setId("bookingTicketType-" + seatId);
            cb.getItems().addAll(TicketType.values());
            cb.setValue(curType);
            cb.setDisable(heldBooking != null);

            Label priceLbl = new Label(FormatUtil.money(PricingService.calculateTicketPrice(ss, curType)));
            priceLbl.setStyle("-fx-font-weight: 700; -fx-text-fill: #f5b342;");

            cb.setOnAction(e -> {
                TicketType nt = cb.getValue();
                ticketTypes.put(seatId, nt);
                priceLbl.setText(FormatUtil.money(PricingService.calculateTicketPrice(ss, nt)));
                updateTotals();
            });

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            row.getChildren().addAll(seatLbl, cb, sp, priceLbl);
            ticketTypeBox.getChildren().add(row);
        }
    }

    private void applyPromo() {
        String code = promoField.getText().trim();
        if (code.isEmpty()) {
            appliedPromo = null;
            promoStatus.setText("");
            updateTotals();
            return;
        }
        AsyncTask.run(() -> AppServices.BOOKING.validatePromotionCode(code),
                promo -> {
                    appliedPromo = promo;
                    promoStatus.setText("Đã áp dụng " + promo.getCode() + " — giảm " + promo.getDiscountPercentage().stripTrailingZeros().toPlainString() + "% tiền vé.");
                    promoStatus.setStyle("-fx-text-fill: #22c55e; -fx-font-weight: 600;");
                    updateTotals();
                }, ex -> {
                    appliedPromo = null;
                    promoStatus.setText(UiHelper.friendlyErrorMessage(ex));
                    promoStatus.setStyle("-fx-text-fill: #f87171; -fx-font-weight: 600;");
                    updateTotals();
                });
    }

    private void updateTotals() {
        List<BigDecimal> tkPrices = new ArrayList<>();
        for (int sid : selectedSeatIds) {
            ShowtimeSeat ss = seatMapById.get(sid);
            if (ss != null) {
                tkPrices.add(PricingService.calculateTicketPrice(ss, ticketTypes.getOrDefault(sid, TicketType.ADULT)));
            }
        }
        List<PricingService.FoodLine> flines = new ArrayList<>();
        foodQuantities.forEach((fid, qty) -> {
            FoodItem fi = foodItemById.get(fid);
            if (fi != null && qty > 0) flines.add(new PricingService.FoodLine(fi.getPrice(), qty));
        });

        PricingService.PriceBreakdown bd = PricingService.calculateTotal(tkPrices, appliedPromo, flines, LocalDate.now());
        ticketSubLbl.setText(FormatUtil.money(bd.ticketSubtotal()));
        discountLbl.setText(bd.discountAmount().compareTo(BigDecimal.ZERO) > 0
                ? "-" + FormatUtil.money(bd.discountAmount()) : "0 ₫");
        foodSubLbl.setText(FormatUtil.money(bd.foodSubtotal()));
        totalLbl.setText(FormatUtil.money(bd.totalAmount()));
        holdBtn.setDisable(selectedSeatIds.isEmpty() || heldBooking != null);
    }

    private void holdSeats() {
        if (selectedSeatIds.isEmpty()) {
            UiHelper.toastWarning("Vui lòng chọn ít nhất một ghế.");
            return;
        }
        List<BookingService.SeatSelection> seats = new ArrayList<>();
        for (int sid : selectedSeatIds) {
            seats.add(new BookingService.SeatSelection(sid, ticketTypes.getOrDefault(sid, TicketType.ADULT)));
        }
        List<BookingService.FoodSelection> foods = new ArrayList<>();
        foodQuantities.forEach((fid, qty) -> {
            if (qty > 0) foods.add(new BookingService.FoodSelection(fid, qty));
        });
        String promoCode = appliedPromo != null ? appliedPromo.getCode() : null;

        holdBtn.setDisable(true);
        holdBtn.setText("Đang giữ ghế...");
        AsyncTask.run(() -> AppServices.BOOKING.holdSeatsAndCreateBooking(
                actor, showtime.getId(), seats, foods, promoCode, false, null, null),
                booking -> {
                    this.heldBooking = booking;
                    UiHelper.toastSuccess("Đã giữ ghế thành công! Vui lòng thanh toán trong 5 phút.");
                    setHoldLocked(true);
                    holdBtn.setText("Đang giữ ghế: " + booking.getBookingCode());
                    refreshTicketTypes();
                    showPaymentStep(booking);
                }, ex -> {
                    holdBtn.setDisable(false);
                    holdBtn.setText("Giữ ghế (5 phút)");
                    UiHelper.showError("Không thể giữ ghế", ex);
                    if (ex instanceof ConflictException) {
                        loadSeats();
                    }
                });
    }

    private void buildPaymentCard() {
        paymentCard.getStyleClass().add("card");
        Label pTitle = new Label("4. Thanh toán đơn giữ ghế");
        pTitle.getStyleClass().add("section-title");

        HBox cdBox = new HBox(8);
        cdBox.getStyleClass().add("countdown-box");
        cdBox.setAlignment(Pos.CENTER_LEFT);
        cdBox.getChildren().add(UiHelper.icon(FontAwesomeSolid.HOURGLASS_HALF, 15, Color.web("#f59e0b")));
        Label cdPrefix = new Label("Thời gian giữ còn lại:");
        countdownLbl.setId("bookingCountdownLbl");
        countdownLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 16px; -fx-text-fill: #f59e0b;");
        cdBox.getChildren().addAll(cdPrefix, countdownLbl);

        HBox simNote = new HBox(8);
        simNote.getStyleClass().add("simulated-banner");
        simNote.getChildren().add(UiHelper.icon(FontAwesomeSolid.INFO_CIRCLE, 14, Color.web("#3b82f6")));
        Label simTxt = new Label("Thanh toán trực tuyến là MÔ PHỎNG phục vụ demo, không trừ tiền thật.");
        simTxt.setWrapText(true);
        simTxt.setStyle("-fx-font-size: 12px;");
        simNote.getChildren().add(simTxt);

        ToggleGroup group = new ToggleGroup();
        RadioButton rbVnpay = new RadioButton(PaymentMethod.VNPAY.getLabel());
        rbVnpay.setUserData(PaymentMethod.VNPAY);
        rbVnpay.setToggleGroup(group);
        rbVnpay.setSelected(true);
        RadioButton rbMomo = new RadioButton(PaymentMethod.MOMO.getLabel());
        rbMomo.setUserData(PaymentMethod.MOMO);
        rbMomo.setToggleGroup(group);
        RadioButton rbBank = new RadioButton(PaymentMethod.BANKING.getLabel());
        rbBank.setUserData(PaymentMethod.BANKING);
        rbBank.setToggleGroup(group);

        Button payBtn = UiHelper.primaryBtn("Xác nhận thanh toán", FontAwesomeSolid.CHECK_CIRCLE);
        payBtn.setId("bookingPayBtn");
        payBtn.setMaxWidth(Double.MAX_VALUE);
        payBtn.setOnAction(e -> {
            if (heldBooking == null) return;
            PaymentMethod method = (PaymentMethod) group.getSelectedToggle().getUserData();
            payBtn.setDisable(true);
            payBtn.setText("Đang xử lý...");
            AsyncTask.run(() -> AppServices.BOOKING.payBooking(actor, heldBooking.getId(), method, null),
                    paid -> {
                        stopCountdown();
                        UiHelper.toastSuccess("Thanh toán thành công! Mã đơn: " + paid.getBookingCode());
                        TicketReceiptDialog.show(root.getScene().getWindow(), paid);
                        onBack.run();
                    }, ex -> {
                        payBtn.setDisable(false);
                        payBtn.setText("Xác nhận thanh toán");
                        UiHelper.showError("Lỗi thanh toán", ex);
                        if (ex instanceof ConflictException) {
                            stopCountdown();
                            heldBooking = null;
                            paymentCard.setVisible(false);
                            paymentCard.setManaged(false);
                            setHoldLocked(false);
                            holdBtn.setText("Giữ ghế (5 phút)");
                            loadSeats();
                        }
                    });
        });

        Button cancelHoldBtn = UiHelper.secondaryBtn("Hủy giữ ghế", FontAwesomeSolid.TIMES);
        cancelHoldBtn.setId("bookingCancelHoldBtn");
        cancelHoldBtn.setMaxWidth(Double.MAX_VALUE);
        cancelHoldBtn.setOnAction(e -> {
            if (heldBooking == null) return;
            if (!UiHelper.confirm(root.getScene().getWindow(), "Hủy giữ ghế",
                    "Bạn có chắc muốn hủy đơn đang giữ và trả lại ghế?", "Hủy đơn", true)) return;
            int id = heldBooking.getId();
            AsyncTask.run(() -> AppServices.BOOKING.cancelOrRefundBooking(actor, id),
                    res -> {
                        stopCountdown();
                        heldBooking = null;
                        paymentCard.setVisible(false);
                        paymentCard.setManaged(false);
                        setHoldLocked(false);
                        holdBtn.setText("Giữ ghế (5 phút)");
                        UiHelper.toastInfo("Đã hủy giữ ghế và trả lại chỗ ngồi.");
                        loadSeats();
                        loadFood();
                    }, ex -> UiHelper.showError("Lỗi hủy giữ ghế", ex));
        });

        paymentCard.getChildren().addAll(pTitle, cdBox, simNote, rbVnpay, rbMomo, rbBank, payBtn, cancelHoldBtn);
    }

    private void showPaymentStep(Booking booking) {
        paymentCard.setVisible(true);
        paymentCard.setManaged(true);
        startCountdown(booking.getRemainingSeconds());
    }

    private void startCountdown(long initialSeconds) {
        stopCountdown();
        final long[] remaining = {Math.max(0L, initialSeconds)};
        if (remaining[0] <= 0) {
            countdownLbl.setText("00:00 (Hết hạn)");
            handleCountdownExpired();
            return;
        }
        countdownLbl.setText(String.format("%02d:%02d", remaining[0] / 60, remaining[0] % 60));
        countdownTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remaining[0]--;
            if (remaining[0] <= 0) {
                countdownLbl.setText("00:00 (Hết hạn)");
                stopCountdown();
                handleCountdownExpired();
            } else {
                countdownLbl.setText(String.format("%02d:%02d", remaining[0] / 60, remaining[0] % 60));
            }
        }));
        countdownTimeline.setCycleCount(Timeline.INDEFINITE);
        countdownTimeline.play();
    }

    private void handleCountdownExpired() {
        UiHelper.toastWarning("Đã hết thời gian giữ ghế! Sơ đồ sẽ được tải lại.");
        heldBooking = null;
        paymentCard.setVisible(false);
        paymentCard.setManaged(false);
        setHoldLocked(false);
        holdBtn.setText("Giữ ghế (5 phút)");
        loadSeats();
        loadFood();
    }

    private void setHoldLocked(boolean locked) {
        promoField.setDisable(locked);
        applyPromoBtn.setDisable(locked);
        reloadBtn.setDisable(locked);
        for (Spinner<Integer> sp : foodSpinners) {
            boolean outOfStock = sp.getValueFactory() instanceof javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory ivf
                    && ivf.getMax() <= 0;
            sp.setDisable(locked || outOfStock);
        }
    }

    private void stopCountdown() {
        if (countdownTimeline != null) {
            countdownTimeline.stop();
            countdownTimeline = null;
        }
    }

    private HBox sumRow(String label, Label valueLabel) {
        HBox r = new HBox();
        Label l = new Label(label);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        valueLabel.setStyle(valueLabel == totalLbl ? valueLabel.getStyle() : "-fx-font-weight: 700;");
        r.getChildren().addAll(l, sp, valueLabel);
        return r;
    }

    public Parent getRoot() {
        return root;
    }
}
