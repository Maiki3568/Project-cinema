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
