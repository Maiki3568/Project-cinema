package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.dao.ReportDAO;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.FormatUtil;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.time.LocalDate;
import java.util.List;

/** Admin overview dashboard with KPIs, daily revenue bar chart, and top movies table. */
public class AdminDashboardView {
    private final ScrollPane scrollRoot;
    private final VBox root;
    private final User actor;

    private final DatePicker fromPicker = new DatePicker(LocalDate.now().minusDays(29));
    private final DatePicker toPicker = new DatePicker(LocalDate.now());

    private final Label revValue = new Label("0 ₫");
    private final Label revSub = new Label("0 đơn đã thanh toán");
    private final Label ticketsValue = new Label("0");
    private final Label ticketsSub = new Label("Vé đã bán trong kỳ");
    private final Label occValue = new Label("0,0%");
    private final Label occSub = new Label("Tỷ lệ lấp đầy ghế");
    private final Label topValue = new Label("—");
    private final Label topSub = new Label("0 phim đang chiếu");

    private final BarChart<String, Number> revenueChart;
    private final TableView<ReportDAO.TopMovie> topTable = new TableView<>();
    private final Label statusLbl = new Label();

    public AdminDashboardView(User actor) {
        this.actor = actor;
        this.root = new VBox(16);
        root.setPadding(new Insets(20));

        // Filter bar
        HBox filterBar = new HBox(10);
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("card-compact");
        Label lFrom = new Label("Từ ngày:");
        Label lTo = new Label("Đến ngày:");
        fromPicker.setPrefWidth(145);
        toPicker.setPrefWidth(145);

        Button refreshBtn = UiHelper.primaryBtn("Cập nhật", FontAwesomeSolid.SYNC_ALT);
        refreshBtn.setOnAction(e -> loadDashboard());

        Button last7Btn = UiHelper.secondaryBtn("7 ngày", null);
        last7Btn.getStyleClass().add("btn-sm");
        last7Btn.setOnAction(e -> {
            fromPicker.setValue(LocalDate.now().minusDays(6));
            toPicker.setValue(LocalDate.now());
            loadDashboard();
        });

        Button last30Btn = UiHelper.secondaryBtn("30 ngày", null);
        last30Btn.getStyleClass().add("btn-sm");
        last30Btn.setOnAction(e -> {
            fromPicker.setValue(LocalDate.now().minusDays(29));
            toPicker.setValue(LocalDate.now());
            loadDashboard();
        });

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        statusLbl.getStyleClass().add("muted-text");
        filterBar.getChildren().addAll(lFrom, fromPicker, lTo, toPicker, refreshBtn, last7Btn, last30Btn, sp, statusLbl);

        // KPI Row
        revValue.setId("dashRevValue");
        ticketsValue.setId("dashTicketsValue");
        HBox kpiRow = new HBox(14);
        VBox k1 = buildKpiCard("TỔNG DOANH THU", revValue, revSub, FontAwesomeSolid.MONEY_BILL_WAVE, Color.web("#22c55e"));
        VBox k2 = buildKpiCard("SỐ VÉ ĐÃ BÁN", ticketsValue, ticketsSub, FontAwesomeSolid.TICKET_ALT, Color.web("#3b82f6"));
        VBox k3 = buildKpiCard("TỶ LỆ LẤP ĐẦY", occValue, occSub, FontAwesomeSolid.CHAIR, Color.web("#f5b342"));
        VBox k4 = buildKpiCard("PHIM BÁN CHẠY NHẤT", topValue, topSub, FontAwesomeSolid.TROPHY, Color.web("#e53946"));
        for (VBox k : List.of(k1, k2, k3, k4)) {
            HBox.setHgrow(k, Priority.ALWAYS);
            k.setMaxWidth(Double.MAX_VALUE);
        }
        topValue.setStyle("-fx-font-size: 18px; -fx-font-weight: 800;");
        topValue.setWrapText(true);
        kpiRow.getChildren().addAll(k1, k2, k3, k4);

        // Daily Revenue Chart
        VBox chartCard = new VBox(10);
        chartCard.getStyleClass().add("card");
        Label chartTitle = new Label("Doanh thu theo ngày (VNĐ)");
        chartTitle.getStyleClass().add("section-title");

        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Ngày");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Doanh thu (₫)");
        revenueChart = new BarChart<>(xAxis, yAxis);
        revenueChart.setId("dashRevenueChart");
        revenueChart.setLegendVisible(false);
        revenueChart.setAnimated(false);
        revenueChart.setMinHeight(300);
        revenueChart.setPrefHeight(330);
        chartCard.getChildren().addAll(chartTitle, revenueChart);

        // Top Movies Table
        VBox topCard = new VBox(10);
        topCard.getStyleClass().add("card");
        Label topTitle = new Label("Top phim bán chạy");
        topTitle.getStyleClass().add("section-title");
        setupTopTable();
        topTable.setPrefHeight(260);
        topCard.getChildren().addAll(topTitle, topTable);

        root.getChildren().addAll(filterBar, kpiRow, chartCard, topCard);

        scrollRoot = new ScrollPane(root);
        scrollRoot.setFitToWidth(true);
        loadDashboard();
    }

    private VBox buildKpiCard(String label, Label valueLbl, Label subLbl, FontAwesomeSolid iconType, Color iconColor) {
        VBox card = new VBox(8);
        card.getStyleClass().add("kpi-card");
        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        Label lbl = new Label(label);
        lbl.getStyleClass().add("kpi-label");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        head.getChildren().addAll(lbl, sp, UiHelper.icon(iconType, 18, iconColor));
        valueLbl.getStyleClass().add("kpi-value");
        subLbl.getStyleClass().add("muted-text");
        card.getChildren().addAll(head, valueLbl, subLbl);
        return card;
    }

    private void setupTopTable() {
        topTable.setId("dashTopTable");
        topTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        TableColumn<ReportDAO.TopMovie, Number> cRank = new TableColumn<>("#");
        cRank.setMaxWidth(60);
        cRank.setCellValueFactory(d -> new SimpleIntegerProperty(topTable.getItems().indexOf(d.getValue()) + 1));

        TableColumn<ReportDAO.TopMovie, String> cTitle = new TableColumn<>("Tên phim");
        cTitle.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().title()));

        TableColumn<ReportDAO.TopMovie, Number> cTickets = new TableColumn<>("Số vé đã bán");
        cTickets.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().ticketsSold()));

        TableColumn<ReportDAO.TopMovie, String> cRev = new TableColumn<>("Doanh thu vé (trước giảm giá, chưa gồm bắp nước)");
        cRev.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().revenue())));

        topTable.getColumns().addAll(cRank, cTitle, cTickets, cRev);
        topTable.setPlaceholder(new Label("Chưa có dữ liệu vé bán ra trong khoảng ngày đã chọn."));
    }

    private record DashboardData(ReportDAO.DashboardSummary summary,
                                 List<ReportDAO.DailyRevenue> daily,
                                 List<ReportDAO.TopMovie> topMovies) {}

    private void loadDashboard() {
        LocalDate from = fromPicker.getValue() != null ? fromPicker.getValue() : LocalDate.now().minusDays(29);
        LocalDate to = toPicker.getValue() != null ? toPicker.getValue() : LocalDate.now();
        if (from.isAfter(to)) {
            UiHelper.toastWarning("Ngày bắt đầu không được sau ngày kết thúc.");
            return;
        }
        statusLbl.setText("Đang tải...");
        AsyncTask.run(() -> new DashboardData(
                AppServices.REPORT.getDashboardSummary(actor, from, to),
                AppServices.REPORT.getDailyRevenue(actor, from, to),
                AppServices.REPORT.getTopMovies(actor, from, to, 10)
        ), data -> {
            ReportDAO.DashboardSummary s = data.summary();
            revValue.setText(FormatUtil.money(s.revenue()));
            revSub.setText(s.totalBookings() + " đơn đã thanh toán");
            ticketsValue.setText(String.valueOf(s.ticketsSold()));
            ticketsSub.setText("Từ " + FormatUtil.date(from) + " đến " + FormatUtil.date(to));
            occValue.setText(String.format("%.1f%%", s.occupancyRate()));
            occSub.setText("Ghế đã bán / tổng ghế hoạt động");
            topValue.setText(s.topMovie());
            topSub.setText(s.activeMovies() + " phim đang chiếu");

            XYChart.Series<String, Number> series = new XYChart.Series<>();
            for (ReportDAO.DailyRevenue d : data.daily()) {
                series.getData().add(new XYChart.Data<>(FormatUtil.shortDate(d.date()), d.revenue()));
            }
            revenueChart.getData().clear();
            revenueChart.getData().add(series);

            topTable.getItems().setAll(data.topMovies());
            statusLbl.setText("Cập nhật lúc " + FormatUtil.time(java.time.LocalDateTime.now()));
        }, ex -> {
            statusLbl.setText("Lỗi tải dữ liệu");
            UiHelper.showError("Lỗi tải tổng quan", ex);
        });
    }

    public Parent getRoot() {
        return scrollRoot;
    }
}
