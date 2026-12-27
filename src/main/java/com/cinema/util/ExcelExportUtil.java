package com.cinema.util;

import com.cinema.dao.ReportDAO;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.util.List;

/**
 * Exports multi-sheet revenue reports to Excel (.xlsx) via Apache POI.
 */
public final class ExcelExportUtil {
    private ExcelExportUtil() {}

    public static void exportRevenueReportExcel(LocalDate from, LocalDate to,
                                                List<ReportDAO.RevenueRow> byDate,
                                                List<ReportDAO.RevenueRow> byMovie,
                                                List<ReportDAO.RevenueRow> byCinema,
                                                File targetFile) {
        try (Workbook wb = new XSSFWorkbook()) {
            writeSheet(wb, "Theo ngày", "BÁO CÁO DOANH THU — THEO NGÀY", "Ngày", from, to, byDate);
            writeSheet(wb, "Theo phim", "THEO PHIM — Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", "Phim", from, to, byMovie);
            writeSheet(wb, "Theo rạp", "THEO RẠP — Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", "Rạp", from, to, byCinema);

            try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                wb.write(fos);
            }
        } catch (Exception e) {
            throw new CinemaException("Không thể xuất báo cáo Excel: " + e.getMessage(), e);
        }
    }

    private static void writeSheet(Workbook wb, String sheetName, String reportTitle, String labelHeader,
                                   LocalDate from, LocalDate to, List<ReportDAO.RevenueRow> rows) {
        Sheet sheet = wb.createSheet(sheetName);

        CellStyle headerStyle = wb.createCellStyle();
        headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font hf = wb.createFont();
        hf.setBold(true);
        hf.setColor(IndexedColors.WHITE.getIndex());
        headerStyle.setFont(hf);
        headerStyle.setAlignment(HorizontalAlignment.CENTER);
        headerStyle.setBorderBottom(BorderStyle.THIN);

        CellStyle moneyStyle = wb.createCellStyle();
        moneyStyle.setDataFormat(wb.createDataFormat().getFormat("#,##0"));

        CellStyle titleStyle = wb.createCellStyle();
        Font tf = wb.createFont();
        tf.setBold(true);
        tf.setFontHeightInPoints((short) 13);
        titleStyle.setFont(tf);

        Row titleRow = sheet.createRow(0);
        Cell tc = titleRow.createCell(0);
        tc.setCellValue(reportTitle);
        tc.setCellStyle(titleStyle);

        Row subRow = sheet.createRow(1);
        subRow.createCell(0).setCellValue("Từ ngày " + FormatUtil.date(from) + " đến ngày " + FormatUtil.date(to));

        String[] headers = {labelHeader, "Số đơn", "Số vé", "Tiền vé (₫)", "Bắp nước (₫)", "Giảm giá (₫)", "Tổng doanh thu (₫)"};
        Row hRow = sheet.createRow(3);
        for (int i = 0; i < headers.length; i++) {
            Cell c = hRow.createCell(i);
            c.setCellValue(headers[i]);
            c.setCellStyle(headerStyle);
        }

        int rIdx = 4;
        for (ReportDAO.RevenueRow r : rows) {
            Row row = sheet.createRow(rIdx++);
            row.createCell(0).setCellValue(r.label());
            row.createCell(1).setCellValue(r.bookings());
            row.createCell(2).setCellValue(r.tickets());
            setMoneyCell(row, 3, r.ticketRevenue().doubleValue(), moneyStyle);
            setMoneyCell(row, 4, r.foodRevenue().doubleValue(), moneyStyle);
            setMoneyCell(row, 5, r.discount().doubleValue(), moneyStyle);
            setMoneyCell(row, 6, r.totalRevenue().doubleValue(), moneyStyle);
        }

        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
            int width = sheet.getColumnWidth(i);
            sheet.setColumnWidth(i, Math.min(width + 1200, 14000));
        }
    }

    private static void setMoneyCell(Row row, int col, double val, CellStyle style) {
        Cell c = row.createCell(col);
        c.setCellValue(val);
        c.setCellStyle(style);
    }
}
