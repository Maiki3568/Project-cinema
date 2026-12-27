package com.cinema.ui.admin;

import com.cinema.app.AppServices;
import com.cinema.dao.ReportDAO;
import com.cinema.model.User;
import com.cinema.ui.UiHelper;
import com.cinema.util.AsyncTask;
import com.cinema.util.ExcelExportUtil;
import com.cinema.util.FormatUtil;
import com.cinema.util.PdfExportUtil;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Admin Revenue Reports (by Date / Movie / Cinema) with Excel (.xlsx) and Vietnamese PDF export. */
public class AdminReportsView {
    private final VBox root;
    private final User actor;

    private final DatePicker fromPicker = new DatePicker(LocalDate.now().minusDays(29));
    private final DatePicker toPicker = new DatePicker(LocalDate.now());
    private final Label summaryLbl = new Label("Chưa tải dữ liệu");

    private final TableView<ReportDAO.RevenueRow> dateTable = createTable("Ngày");
    private final TableView<ReportDAO.RevenueRow> movieTable = createTable("Phim");
    private final TableView<ReportDAO.RevenueRow> cinemaTable = createTable("Rạp");

    private List<ReportDAO.RevenueRow> byDate = List.of();
    private List<ReportDAO.RevenueRow> byMovie = List.of();
    private List<ReportDAO.RevenueRow> byCinema = List.of();

    public AdminReportsView(User actor) {
        this.actor = actor;
        this.root = new VBox(14);
        root.setPadding(new Insets(20));

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("card-compact");
        fromPicker.setPrefWidth(145);
        toPicker.setPrefWidth(145);

        Button loadBtn = UiHelper.primaryBtn("Tải báo cáo", FontAwesomeSolid.SEARCH);
        loadBtn.setOnAction(e -> loadReports());

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button excelBtn = UiHelper.secondaryBtn("Xuất Excel (.xlsx)", FontAwesomeSolid.FILE_EXCEL);
        excelBtn.setOnAction(e -> exportExcel());

        Button pdfBtn = UiHelper.secondaryBtn("Xuất PDF (.pdf)", FontAwesomeSolid.FILE_PDF);
        pdfBtn.setOnAction(e -> exportPdf());

        bar.getChildren().addAll(new Label("Từ ngày:"), fromPicker, new Label("Đến ngày:"), toPicker,
                loadBtn, sp, excelBtn, pdfBtn);

        HBox summaryCard = new HBox(12, summaryLbl);
        summaryCard.getStyleClass().add("card-compact");
        summaryLbl.setStyle("-fx-font-weight: 700; -fx-font-size: 14px;");

        TabPane tabs = new TabPane();
        tabs.setId("reportsTabPane");
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        dateTable.setId("reportsDateTable");
        movieTable.setId("reportsMovieTable");
        cinemaTable.setId("reportsCinemaTable");
        Label movieNote = new Label("Doanh thu vé (trước giảm giá, chưa gồm bắp nước)");
        movieNote.setId("reportsMovieTitleLbl");
        movieNote.getStyleClass().add("section-title");
        Label cinemaNote = new Label("Doanh thu vé (trước giảm giá, chưa gồm bắp nước)");
        cinemaNote.setId("reportsCinemaTitleLbl");
        cinemaNote.getStyleClass().add("section-title");
        tabs.getTabs().addAll(
                new Tab("Theo ngày", wrapTable(dateTable, null)),
                new Tab("Theo phim — Doanh thu vé", wrapTable(movieTable, movieNote)),
                new Tab("Theo rạp — Doanh thu vé", wrapTable(cinemaTable, cinemaNote))
        );

        root.getChildren().addAll(bar, summaryCard, tabs);
        loadReports();
    }

    private VBox wrapTable(TableView<ReportDAO.RevenueRow> tbl, Label heading) {
        VBox box = heading != null ? new VBox(8, heading, tbl) : new VBox(tbl);
        box.getStyleClass().add("card");
        VBox.setVgrow(tbl, Priority.ALWAYS);
        VBox.setVgrow(box, Priority.ALWAYS);
        box.setPadding(new Insets(12));
        return box;
    }

    private TableView<ReportDAO.RevenueRow> createTable(String labelHeader) {
        TableView<ReportDAO.RevenueRow> tbl = new TableView<>();
        tbl.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        TableColumn<ReportDAO.RevenueRow, String> cLbl = new TableColumn<>(labelHeader);
        cLbl.setMinWidth(180);
        cLbl.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().label()));
        TableColumn<ReportDAO.RevenueRow, Number> cBookings = new TableColumn<>("Số đơn");
        cBookings.setMaxWidth(95);
        cBookings.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().bookings()));
        TableColumn<ReportDAO.RevenueRow, Number> cTickets = new TableColumn<>("Số vé");
        cTickets.setMaxWidth(95);
        cTickets.setCellValueFactory(d -> new SimpleIntegerProperty(d.getValue().tickets()));
        TableColumn<ReportDAO.RevenueRow, String> cTicketRev = new TableColumn<>("Tiền vé");
        cTicketRev.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().ticketRevenue())));
        TableColumn<ReportDAO.RevenueRow, String> cFoodRev = new TableColumn<>("Bắp nước");
        cFoodRev.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().foodRevenue())));
        TableColumn<ReportDAO.RevenueRow, String> cDisc = new TableColumn<>("Giảm giá");
        cDisc.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().discount())));
        TableColumn<ReportDAO.RevenueRow, String> cTotal = new TableColumn<>("Tổng doanh thu");
        cTotal.setCellValueFactory(d -> new SimpleStringProperty(FormatUtil.money(d.getValue().totalRevenue())));

        tbl.getColumns().addAll(cLbl, cBookings, cTickets, cTicketRev, cFoodRev, cDisc, cTotal);
        tbl.setPlaceholder(new Label("Chưa có dữ liệu trong khoảng ngày này."));
        return tbl;
    }

    private record ReportBundle(List<ReportDAO.RevenueRow> byDate,
                                List<ReportDAO.RevenueRow> byMovie,
                                List<ReportDAO.RevenueRow> byCinema) {}

    private void loadReports() {
        LocalDate from = fromPicker.getValue() != null ? fromPicker.getValue() : LocalDate.now().minusDays(29);
        LocalDate to = toPicker.getValue() != null ? toPicker.getValue() : LocalDate.now();
        if (from.isAfter(to)) {
            UiHelper.toastWarning("Ngày bắt đầu không được sau ngày kết thúc.");
            return;
        }
        AsyncTask.run(() -> new ReportBundle(
                AppServices.REPORT.getRevenueByDate(actor, from, to),
                AppServices.REPORT.getRevenueByMovie(actor, from, to),
                AppServices.REPORT.getRevenueByCinema(actor, from, to)
        ), b -> {
            byDate = b.byDate();
            byMovie = b.byMovie();
            byCinema = b.byCinema();
            dateTable.getItems().setAll(byDate);
            movieTable.getItems().setAll(byMovie);
            cinemaTable.getItems().setAll(byCinema);

            int totalOrders = byDate.stream().mapToInt(ReportDAO.RevenueRow::bookings).sum();
            int totalTickets = byDate.stream().mapToInt(ReportDAO.RevenueRow::tickets).sum();
            BigDecimal totalRev = byDate.stream().map(ReportDAO.RevenueRow::totalRevenue)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            summaryLbl.setText(String.format("Kỳ %s – %s  •  Tổng đơn: %d  •  Tổng vé: %d  •  Tổng doanh thu: %s",
                    FormatUtil.date(from), FormatUtil.date(to), totalOrders, totalTickets, FormatUtil.money(totalRev)));
        }, ex -> UiHelper.showError("Lỗi tải báo cáo", ex));
    }

    private void exportExcel() {
        LocalDate from = fromPicker.getValue() != null ? fromPicker.getValue() : LocalDate.now().minusDays(29);
        LocalDate to = toPicker.getValue() != null ? toPicker.getValue() : LocalDate.now();
        FileChooser fc = new FileChooser();
        fc.setTitle("Xuất báo cáo doanh thu Excel");
        fc.setInitialFileName("bao-cao-doanh-thu-" + from + "-den-" + to + ".xlsx");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
        File file = fc.showSaveDialog(root.getScene().getWindow());
        if (file == null) return;
        AsyncTask.runVoid(() -> ExcelExportUtil.exportRevenueReportExcel(from, to, byDate, byMovie, byCinema, file),
                () -> UiHelper.toastSuccess("Đã xuất Excel: " + file.getName()),
                ex -> UiHelper.showError("Lỗi xuất Excel", ex));
    }

    private void exportPdf() {
        LocalDate from = fromPicker.getValue() != null ? fromPicker.getValue() : LocalDate.now().minusDays(29);
        LocalDate to = toPicker.getValue() != null ? toPicker.getValue() : LocalDate.now();
        FileChooser fc = new FileChooser();
        fc.setTitle("Xuất báo cáo doanh thu PDF");
        fc.setInitialFileName("bao-cao-doanh-thu-" + from + "-den-" + to + ".pdf");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));
        File file = fc.showSaveDialog(root.getScene().getWindow());
        if (file == null) return;
        AsyncTask.runVoid(() -> PdfExportUtil.exportRevenueReportPdf(from, to, byDate, byMovie, byCinema, file),
                () -> UiHelper.toastSuccess("Đã xuất PDF: " + file.getName()),
                ex -> UiHelper.showError("Lỗi xuất PDF", ex));
    }

    public Parent getRoot() {
        return root;
    }
}
