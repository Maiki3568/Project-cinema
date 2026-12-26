package com.cinema.service;

import com.cinema.model.MovieRating;
import com.cinema.model.Promotion;
import com.cinema.model.SeatType;
import com.cinema.model.TicketType;
import com.cinema.util.FormatUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PricingServiceTest {

    @Test
    void vipSurchargeIsFixedAt25000() {
        assertEquals(new BigDecimal("25000"), PricingService.seatSurcharge(SeatType.VIP));
        assertEquals(BigDecimal.ZERO, PricingService.seatSurcharge(SeatType.REGULAR));
    }

    @Test
    void sampleDemoOrderEquals225500() {
        // Demo showtime: base 100,000
        // A1 (Regular, Adult): 100,000 * 1.0 + 0 = 100,000
        BigDecimal a1 = PricingService.calculateTicketPrice(
                new BigDecimal("100000"), TicketType.ADULT, PricingService.seatSurcharge(SeatType.REGULAR));
        assertEquals(new BigDecimal("100000"), a1);

        // D1 (VIP, Child): 100,000 * 0.7 + 25,000 = 95,000
        BigDecimal d1 = PricingService.calculateTicketPrice(
                new BigDecimal("100000"), TicketType.CHILD, PricingService.seatSurcharge(SeatType.VIP));
        assertEquals(new BigDecimal("95000"), d1);

        // Promo GIAM10: 10% on ticket subtotal ONLY (195,000 -> discount 19,500)
        Promotion giam10 = new Promotion();
        giam10.setCode("GIAM10");
        giam10.setDiscountPercentage(new BigDecimal("10"));
        giam10.setExpiryDate(LocalDate.now().plusDays(30));
        giam10.setActive(true);

        // 1 Popcorn M = 50,000 (not discounted)
        PricingService.PriceBreakdown breakdown = PricingService.calculateTotal(
                List.of(a1, d1),
                giam10,
                List.of(new PricingService.FoodLine(new BigDecimal("50000"), 1)),
                LocalDate.now());

        assertEquals(new BigDecimal("195000"), breakdown.ticketSubtotal());
        assertEquals(new BigDecimal("19500"), breakdown.discountAmount());
        assertEquals(new BigDecimal("50000"), breakdown.foodSubtotal());
        assertEquals(new BigDecimal("225500"), breakdown.totalAmount());
        assertEquals("225.500 ₫", FormatUtil.money(breakdown.totalAmount()));
    }

    @Test
    void seniorTicketAndExpiredPromo() {
        BigDecimal seniorVip = PricingService.calculateTicketPrice(
                new BigDecimal("100000"), TicketType.SENIOR, PricingService.VIP_SURCHARGE);
        assertEquals(new BigDecimal("105000"), seniorVip);

        Promotion expired = new Promotion();
        expired.setCode("HETHAN");
        expired.setDiscountPercentage(new BigDecimal("20"));
        expired.setExpiryDate(LocalDate.now().minusDays(1));
        expired.setActive(true);

        BigDecimal disc = PricingService.calculateDiscount(new BigDecimal("200000"), expired, LocalDate.now());
        assertEquals(BigDecimal.ZERO, disc);

        // Valid on exact expiry date (inclusive end of day)
        expired.setExpiryDate(LocalDate.now());
        BigDecimal discToday = PricingService.calculateDiscount(new BigDecimal("200000"), expired, LocalDate.now());
        assertEquals(new BigDecimal("40000"), discToday);
    }

    @Test
    void movieRatingMappingHandlesLegacyAndNewCodes() {
        assertEquals(MovieRating.P, MovieRating.fromString("P"));
        assertEquals(MovieRating.P, MovieRating.fromString("G"));
        assertEquals(MovieRating.K, MovieRating.fromString("K"));
        assertEquals(MovieRating.K, MovieRating.fromString("PG"));
        assertEquals(MovieRating.T13, MovieRating.fromString("PG-13"));
        assertEquals(MovieRating.T16, MovieRating.fromString("C16"));
        assertEquals(MovieRating.T16, MovieRating.fromString("T16"));
        assertEquals(MovieRating.T18, MovieRating.fromString("C18"));
        assertEquals(MovieRating.T18, MovieRating.fromString("T18"));
    }
}
