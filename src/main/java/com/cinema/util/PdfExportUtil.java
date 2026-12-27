package com.cinema.util;

import com.cinema.dao.ReportDAO;
import com.cinema.model.Booking;
import com.cinema.model.FoodOrder;
import com.cinema.model.Payment;
import com.cinema.model.Ticket;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Exports Vietnamese-capable PDF tickets (with embedded QR codes) and revenue reports using OpenPDF.
 */
public final class PdfExportUtil {
    private static final Color BRAND_DARK = new Color(20, 24, 34);
    private static final Color BRAND_RED = new Color(220, 53, 69);
    private static final Color LIGHT_BG = new Color(245, 247, 250);
    private static final Color BORDER = new Color(220, 224, 232);

    private PdfExportUtil() {}

    private record Fonts(Font title, Font subtitle, Font section, Font body, Font bodyBold, Font small, Font whiteBold) {}

    private static Fonts loadFonts() throws Exception {
        BaseFont regular = loadBaseFont("/fonts/NotoSans-Regular.ttf", "C:/Windows/Fonts/segoeui.ttf");
        BaseFont bold = loadBaseFont("/fonts/NotoSans-Bold.ttf", "C:/Windows/Fonts/segoeuib.ttf");
        return new Fonts(
                new Font(bold, 20, Font.NORMAL, BRAND_DARK),
                new Font(regular, 10, Font.NORMAL, Color.DARK_GRAY),
                new Font(bold, 12, Font.NORMAL, BRAND_RED),
                new Font(regular, 10, Font.NORMAL, Color.BLACK),
                new Font(bold, 10, Font.NORMAL, Color.BLACK),
                new Font(regular, 8.5f, Font.NORMAL, Color.GRAY),
                new Font(bold, 10, Font.NORMAL, Color.WHITE)
        );
    }

    private static BaseFont loadBaseFont(String resourcePath, String fallbackPath) throws Exception {
        try (InputStream in = PdfExportUtil.class.getResourceAsStream(resourcePath)) {
            if (in != null) {
                byte[] bytes = in.readAllBytes();
                return BaseFont.createFont(resourcePath.substring(resourcePath.lastIndexOf('/') + 1),
                        BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
            }
        }
        return BaseFont.createFont(fallbackPath, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
    }

    public static void exportBookingTicketPdf(Booking booking, File targetFile) {
        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            fos.write(buildBookingTicketPdfBytes(booking));
        } catch (Exception e) {
            throw new CinemaException("Không thể xuất file PDF vé: " + e.getMessage(), e);
        }
    }

    public static byte[] buildBookingTicketPdfBytes(Booking booking) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Fonts f = loadFonts();
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            // Header bar
            PdfPTable header = new PdfPTable(2);
            header.setWidthPercentage(100);
            header.setWidths(new float[]{68, 32});
            PdfPCell brandCell = new PdfPCell();
            brandCell.setBackgroundColor(BRAND_DARK);
            brandCell.setBorder(Rectangle.NO_BORDER);
            brandCell.setPadding(16);
            brandCell.addElement(new Paragraph("CINEMA BOOKING SYSTEM", new Font(f.whiteBold.getBaseFont(), 16, Font.NORMAL, Color.WHITE)));
            brandCell.addElement(new Paragraph("VÉ XEM PHIM & HÓA ĐƠN ĐIỆN TỬ", new Font(f.body.getBaseFont(), 9, Font.NORMAL, new Color(210, 216, 226))));
            header.addCell(brandCell);

            PdfPCell codeCell = new PdfPCell();
            codeCell.setBackgroundColor(BRAND_RED);
            codeCell.setBorder(Rectangle.NO_BORDER);
            codeCell.setPadding(16);
            codeCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            Paragraph cp = new Paragraph("MÃ ĐƠN\n" + booking.getBookingCode(), new Font(f.whiteBold.getBaseFont(), 11, Font.NORMAL, Color.WHITE));
            cp.setAlignment(Element.ALIGN_RIGHT);
            codeCell.addElement(cp);
            header.addCell(codeCell);
            doc.add(header);

            doc.add(new Paragraph(" "));

            // Booking info summary
            PdfPTable info = new PdfPTable(2);
            info.setWidthPercentage(100);
            info.setWidths(new float[]{50, 50});
            addInfoCell(info, "Phim", booking.getMovieTitle() != null ? booking.getMovieTitle() : "-", f);
            addInfoCell(info, "Suất chiếu", booking.getShowtimeStart() != null ? FormatUtil.dateTime(booking.getShowtimeStart()) : "-", f);
            addInfoCell(info, "Rạp & Phòng", (booking.getCinemaName() != null ? booking.getCinemaName() : "") + " - " + (booking.getTheaterName() != null ? booking.getTheaterName() : ""), f);
            addInfoCell(info, "Khách hàng", booking.getDisplayCustomer() + (booking.getCustomerPhone() != null ? " (" + booking.getCustomerPhone() + ")" : ""), f);
            addInfoCell(info, "Trạng thái", booking.getPaymentStatus() != null ? booking.getPaymentStatus().getLabel() : "-", f);
            addInfoCell(info, "Ngày đặt", booking.getBookedAt() != null ? FormatUtil.dateTime(booking.getBookedAt()) : "-", f);
            doc.add(info);

            doc.add(new Paragraph(" "));
            boolean isPaid = booking.getPaymentStatus() == com.cinema.model.BookingStatus.PAID;
            Paragraph tkTitle = new Paragraph(
                    isPaid ? "DANH SÁCH VÉ & MÃ QR SOÁT CỔNG" : "DANH SÁCH VÉ (KHÔNG CÓ GIÁ TRỊ VÀO RẠP)",
                    f.section);
            tkTitle.setSpacingAfter(6);
            doc.add(tkTitle);

            // Ticket cards with QR (ONLY for PAID bookings)
            for (Ticket tk : booking.getTickets()) {
                PdfPTable card = new PdfPTable(2);
                card.setWidthPercentage(100);
                card.setWidths(new float[]{72, 28});
                card.setSpacingAfter(8);

                PdfPCell left = new PdfPCell();
                left.setBackgroundColor(LIGHT_BG);
                left.setBorderColor(BORDER);
                left.setPadding(12);
                left.addElement(new Paragraph("Ghế " + tk.getSeatLabel() + " (" + tk.getSeatType().getLabel() + ") — " + tk.getTicketType().getLabel(), f.bodyBold));
                left.addElement(new Paragraph("Mã vé: " + tk.getTicketCode(), f.body));
                left.addElement(new Paragraph("Giá vé: " + FormatUtil.money(tk.getPrice()), f.body));
                left.addElement(new Paragraph(
                        isPaid
                                ? "Lưu ý: Vui lòng xuất trình mã QR này tại cổng soát vé trước giờ chiếu."
                                : "Đơn chưa thanh toán hoặc đã hủy/hoàn tiền — không thể dùng để soát vé.",
                        f.small));
                card.addCell(left);

                PdfPCell right = new PdfPCell();
                right.setBorderColor(BORDER);
                right.setPadding(8);
                right.setHorizontalAlignment(Element.ALIGN_CENTER);
                right.setVerticalAlignment(Element.ALIGN_MIDDLE);
                if (isPaid) {
                    byte[] qrBytes = QrCodeUtil.toPngBytes(tk.getTicketCode(), 180);
                    Image qrImg = Image.getInstance(qrBytes);
                    qrImg.scaleToFit(90, 90);
                    qrImg.setAlignment(Element.ALIGN_CENTER);
                    right.addElement(qrImg);
                } else {
                    Paragraph np = new Paragraph("KHÔNG CÓ\nMÃ QR", f.small);
                    np.setAlignment(Element.ALIGN_CENTER);
                    right.addElement(np);
                }
                card.addCell(right);

                doc.add(card);
            }

            // Food orders
            if (booking.getFoodOrders() != null && !booking.getFoodOrders().isEmpty()) {
                Paragraph fdTitle = new Paragraph("BẮP NƯỚC & COMBO", f.section);
                fdTitle.setSpacingBefore(6);
                fdTitle.setSpacingAfter(6);
                doc.add(fdTitle);

                PdfPTable ft = new PdfPTable(4);
                ft.setWidthPercentage(100);
                ft.setWidths(new float[]{46, 14, 20, 20});
                addTableHeader(ft, new String[]{"Món", "SL", "Đơn giá", "Thành tiền"}, f);
                for (FoodOrder fo : booking.getFoodOrders()) {
                    addCell(ft, fo.getDisplayName(), Element.ALIGN_LEFT, f.body);
                    addCell(ft, String.valueOf(fo.getQuantity()), Element.ALIGN_CENTER, f.body);
                    addCell(ft, FormatUtil.money(fo.getPriceAtBooking()), Element.ALIGN_RIGHT, f.body);
                    addCell(ft, FormatUtil.money(fo.getLineTotal()), Element.ALIGN_RIGHT, f.body);
                }
                doc.add(ft);
            }

            // Totals
            doc.add(new Paragraph(" "));
            PdfPTable totals = new PdfPTable(2);
            totals.setWidthPercentage(55);
            totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
            totals.setWidths(new float[]{55, 45});
            addSummaryRow(totals, "Tiền vé:", FormatUtil.money(booking.getTicketSubtotal()), f.body, f.body);
            if (booking.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
                String code = booking.getPromotionCode() != null ? " (" + booking.getPromotionCode() + ")" : "";
                addSummaryRow(totals, "Giảm giá" + code + ":", "-" + FormatUtil.money(booking.getDiscountAmount()), f.body, f.body);
            }
            addSummaryRow(totals, "Bắp nước:", FormatUtil.money(booking.getFoodSubtotal()), f.body, f.body);
            addSummaryRow(totals, "TỔNG THANH TOÁN:", FormatUtil.money(booking.getTotalAmount()), f.bodyBold, f.section);
            doc.add(totals);

            if (booking.getPayments() != null && !booking.getPayments().isEmpty()) {
                Payment p = booking.getPayments().get(0);
                doc.add(new Paragraph(" "));
                Paragraph payInfo = new Paragraph(
                        "Thanh toán: " + p.getMethod().getLabel()
                                + " · Mã GD: " + p.getTransactionId()
                                + (p.getCashReceived() != null ? " · Khách đưa: " + FormatUtil.money(p.getCashReceived())
                                + " · Tiền thối: " + FormatUtil.money(p.getChangeAmount()) : ""),
                        f.small);
                doc.add(payInfo);
            }

            doc.add(new Paragraph(" "));
            Paragraph footer = new Paragraph("Cảm ơn quý khách đã lựa chọn Cinema Booking System! Chúc quý khách xem phim vui vẻ.", f.small);
            footer.setAlignment(Element.ALIGN_CENTER);
            doc.add(footer);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new CinemaException("Không thể tạo PDF vé: " + e.getMessage(), e);
        }
    }

    public static void exportRevenueReportPdf(LocalDate from, LocalDate to,
                                              List<ReportDAO.RevenueRow> byDate,
                                              List<ReportDAO.RevenueRow> byMovie,
                                              List<ReportDAO.RevenueRow> byCinema,
                                              File targetFile) {
        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
            fos.write(buildRevenueReportPdfBytes(from, to, byDate, byMovie, byCinema));
        } catch (Exception e) {
            throw new CinemaException("Không thể xuất báo cáo PDF: " + e.getMessage(), e);
        }
    }

    public static byte[] buildRevenueReportPdfBytes(LocalDate from, LocalDate to,
                                                    List<ReportDAO.RevenueRow> byDate,
                                                    List<ReportDAO.RevenueRow> byMovie,
                                                    List<ReportDAO.RevenueRow> byCinema) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Fonts f = loadFonts();
            Document doc = new Document(PageSize.A4, 32, 32, 32, 32);
            PdfWriter.getInstance(doc, out);
            doc.open();

            doc.add(new Paragraph("BÁO CÁO DOANH THU RẠP PHIM", f.title));
            doc.add(new Paragraph("Kỳ báo cáo: " + FormatUtil.date(from) + " – " + FormatUtil.date(to), f.subtitle));
            doc.add(new Paragraph(" "));

            addRevenueSection(doc, "1. DOANH THU THEO NGÀY", "Ngày", byDate, f);
            addRevenueSection(doc, "2. THEO PHIM — Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", "Phim", byMovie, f);
            addRevenueSection(doc, "3. THEO RẠP — Doanh thu vé (trước giảm giá, chưa gồm bắp nước)", "Rạp", byCinema, f);

            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new CinemaException("Không thể tạo báo cáo PDF: " + e.getMessage(), e);
        }
    }

    private static void addRevenueSection(Document doc, String heading, String labelHeader,
                                          List<ReportDAO.RevenueRow> rows, Fonts f) throws Exception {
        Paragraph p = new Paragraph(heading, f.section);
        p.setSpacingBefore(10);
        p.setSpacingAfter(6);
        doc.add(p);

        PdfPTable tbl = new PdfPTable(5);
        tbl.setWidthPercentage(100);
        tbl.setWidths(new float[]{38, 12, 12, 18, 20});
        addTableHeader(tbl, new String[]{labelHeader, "Số đơn", "Số vé", "Giảm giá", "Doanh thu"}, f);

        BigDecimal sumTotal = BigDecimal.ZERO;
        int sumTickets = 0;
        for (ReportDAO.RevenueRow r : rows) {
            addCell(tbl, r.label(), Element.ALIGN_LEFT, f.body);
            addCell(tbl, String.valueOf(r.bookings()), Element.ALIGN_CENTER, f.body);
            addCell(tbl, String.valueOf(r.tickets()), Element.ALIGN_CENTER, f.body);
            addCell(tbl, FormatUtil.money(r.discount()), Element.ALIGN_RIGHT, f.body);
            addCell(tbl, FormatUtil.money(r.totalRevenue()), Element.ALIGN_RIGHT, f.bodyBold);
            sumTotal = sumTotal.add(r.totalRevenue());
            sumTickets += r.tickets();
        }
        addCell(tbl, "Tổng cộng", Element.ALIGN_LEFT, f.bodyBold);
        addCell(tbl, "", Element.ALIGN_CENTER, f.bodyBold);
        addCell(tbl, String.valueOf(sumTickets), Element.ALIGN_CENTER, f.bodyBold);
        addCell(tbl, "", Element.ALIGN_RIGHT, f.bodyBold);
        addCell(tbl, FormatUtil.money(sumTotal), Element.ALIGN_RIGHT, f.section);

        doc.add(tbl);
    }

    private static void addInfoCell(PdfPTable table, String label, String value, Fonts f) {
        PdfPCell cell = new PdfPCell();
        cell.setBorderColor(BORDER);
        cell.setPadding(8);
        cell.addElement(new Paragraph(label, f.small));
        cell.addElement(new Paragraph(value, f.bodyBold));
        table.addCell(cell);
    }

    private static void addTableHeader(PdfPTable table, String[] headers, Fonts f) {
        for (String h : headers) {
            PdfPCell c = new PdfPCell(new Phrase(h, f.whiteBold));
            c.setBackgroundColor(BRAND_DARK);
            c.setPadding(7);
            c.setBorderColor(BRAND_DARK);
            c.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(c);
        }
    }

    private static void addCell(PdfPTable table, String text, int align, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setPadding(6);
        c.setBorderColor(BORDER);
        c.setHorizontalAlignment(align);
        table.addCell(c);
    }

    private static void addSummaryRow(PdfPTable table, String label, String value, Font lf, Font vf) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, lf));
        c1.setBorder(Rectangle.NO_BORDER);
        c1.setPadding(4);
        c1.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(c1);

        PdfPCell c2 = new PdfPCell(new Phrase(value, vf));
        c2.setBorder(Rectangle.NO_BORDER);
        c2.setPadding(4);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(c2);
    }
}
