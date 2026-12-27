package com.cinema.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class FormatUtilMoneyTest {
    @Test
    void plainMoneyAndParseMoneyRoundTripPreservesValue() {
        BigDecimal fromDb = new BigDecimal("95000.00");
        String shown = FormatUtil.plainMoney(fromDb);
        assertEquals("95000", shown);
        assertEquals(0, new BigDecimal("95000").compareTo(FormatUtil.parseMoney(shown)));
        assertEquals(0, new BigDecimal("95000").compareTo(FormatUtil.parseMoney("95000.00")));
        assertEquals(0, new BigDecimal("95000").compareTo(FormatUtil.parseMoney("95.000")));
        assertEquals(0, new BigDecimal("95000").compareTo(FormatUtil.parseMoney("95,000")));
        assertEquals(0, new BigDecimal("95001").compareTo(FormatUtil.parseMoney("95000.50")));
        assertEquals(0, new BigDecimal("-5000").compareTo(FormatUtil.parseMoney("-5000")));
        assertEquals(0, new BigDecimal("50000").compareTo(FormatUtil.parseMoney("50.000 ₫")));
    }

    @Test
    void parseMoneyRejectsBlankAndMalformedInputs() {
        assertThrows(NumberFormatException.class, () -> FormatUtil.parseMoney(""));
        assertThrows(NumberFormatException.class, () -> FormatUtil.parseMoney("   "));
        assertThrows(NumberFormatException.class, () -> FormatUtil.parseMoney("abc"));
        assertThrows(NumberFormatException.class, () -> FormatUtil.parseMoney("95.00.00"));
    }
}
