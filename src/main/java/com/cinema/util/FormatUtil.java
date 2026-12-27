package com.cinema.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Unified Vietnamese formatting for currency, dates, and times. */
public final class FormatUtil {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter SHORT_DATE_FMT = DateTimeFormatter.ofPattern("dd/MM");

    private FormatUtil() {}

    public static String money(BigDecimal amount) {
        if (amount == null) return "0 ₫";
        long rounded = amount.setScale(0, RoundingMode.HALF_UP).longValue();
        return money(rounded);
    }

    public static String money(double amount) {
        return money(Math.round(amount));
    }

    public static String money(long amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("vi", "VN"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        DecimalFormat df = new DecimalFormat("#,##0", symbols);
        return df.format(amount) + " ₫";
    }

    /** Formats a monetary value for editable text fields without trailing decimal zeros. */
    public static String plainMoney(BigDecimal amount) {
        if (amount == null) return "";
        return amount.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    /**
     * Parses a monetary input string supporting plain integers ("95000"),
     * DB decimals with 1-2 fractional digits ("95000.00" or "95000,50"),
     * and thousands-grouped numbers ("95.000" or "95,000").
     */
    public static BigDecimal parseMoney(String raw) {
        if (raw == null) throw new NumberFormatException("Số tiền trống");
        String cleaned = raw.trim()
                .replace("₫", "")
                .replace("đ", "")
                .replace("Đ", "")
                .replaceAll("\\s+", "");
        if (cleaned.isEmpty()) {
            throw new NumberFormatException("Số tiền trống");
        }
        if (cleaned.matches("^-?\\d+$")) {
            return new BigDecimal(cleaned);
        }
        if (cleaned.matches("^-?\\d+\\.\\d{1,2}$")) {
            return new BigDecimal(cleaned).setScale(0, RoundingMode.HALF_UP);
        }
        if (cleaned.matches("^-?\\d+,\\d{1,2}$")) {
            return new BigDecimal(cleaned.replace(',', '.')).setScale(0, RoundingMode.HALF_UP);
        }
        if (cleaned.matches("^-?\\d{1,3}(\\.\\d{3})+$")) {
            return new BigDecimal(cleaned.replace(".", ""));
        }
        if (cleaned.matches("^-?\\d{1,3}(,\\d{3})+$")) {
            return new BigDecimal(cleaned.replace(",", ""));
        }
        throw new NumberFormatException("Định dạng số tiền không hợp lệ: " + raw);
    }

    public static String date(LocalDate date) {
        return date == null ? "" : date.format(DATE_FMT);
    }

    public static String shortDate(LocalDate date) {
        return date == null ? "" : date.format(SHORT_DATE_FMT);
    }

    public static String time(LocalDateTime dt) {
        return dt == null ? "" : dt.format(TIME_FMT);
    }

    public static String dateTime(LocalDateTime dt) {
        return dt == null ? "" : dt.format(DATETIME_FMT);
    }

    public static String dateFromDateTime(LocalDateTime dt) {
        return dt == null ? "" : dt.toLocalDate().format(DATE_FMT);
    }
}
