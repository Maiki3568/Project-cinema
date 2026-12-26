package com.cinema.service;

import com.cinema.model.Promotion;
import com.cinema.model.SeatType;
import com.cinema.model.ShowtimeSeat;
import com.cinema.model.TicketType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Single source of truth for ALL pricing calculations across UI, Services, POS, and PDFs.
 * Fixes legacy bug #1 where VIP surcharge was inconsistently 50,000 vs 25,000.
 */
public final class PricingService {
    public static final BigDecimal VIP_SURCHARGE = new BigDecimal("25000");
    public static final BigDecimal REGULAR_SURCHARGE = BigDecimal.ZERO;

    private PricingService() {}

    public static BigDecimal seatSurcharge(SeatType seatType) {
        return seatType == SeatType.VIP ? VIP_SURCHARGE : REGULAR_SURCHARGE;
    }

    /**
     * Ticket price = basePrice * ticketType.multiplier + seatSurcharge (rounded to nearest VND).
     */
    public static BigDecimal calculateTicketPrice(BigDecimal basePrice, TicketType ticketType, BigDecimal seatSurcharge) {
        BigDecimal base = basePrice != null ? basePrice : BigDecimal.ZERO;
        TicketType type = ticketType != null ? ticketType : TicketType.ADULT;
        BigDecimal surcharge = seatSurcharge != null ? seatSurcharge : BigDecimal.ZERO;

        BigDecimal discountedBase = base
                .multiply(BigDecimal.valueOf(type.getMultiplier()))
                .setScale(0, RoundingMode.HALF_UP);
        return discountedBase.add(surcharge.setScale(0, RoundingMode.HALF_UP));
    }

    public static BigDecimal calculateTicketPrice(ShowtimeSeat seat, TicketType ticketType) {
        if (seat == null) return BigDecimal.ZERO;
        return calculateTicketPrice(seat.getBasePrice(), ticketType, seat.getPriceModifier());
    }

    /**
     * Discount applies to TICKET SUBTOTAL ONLY — never to food/drink orders.
     */
    public static BigDecimal calculateDiscount(BigDecimal ticketSubtotal, Promotion promotion, LocalDate date) {
        if (ticketSubtotal == null || ticketSubtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        if (promotion == null || !promotion.isValidOn(date)) {
            return BigDecimal.ZERO;
        }
        BigDecimal pct = promotion.getDiscountPercentage();
        if (pct == null || pct.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        if (pct.compareTo(BigDecimal.valueOf(100)) > 0) {
            pct = BigDecimal.valueOf(100);
        }
        return ticketSubtotal
                .multiply(pct)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
    }

    public static BigDecimal calculateDiscount(BigDecimal ticketSubtotal, Promotion promotion) {
        return calculateDiscount(ticketSubtotal, promotion, LocalDate.now());
    }

    public record FoodLine(BigDecimal unitPrice, int quantity) {
        public BigDecimal lineTotal() {
            if (unitPrice == null || quantity <= 0) return BigDecimal.ZERO;
            return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(0, RoundingMode.HALF_UP);
        }
    }

    public record PriceBreakdown(BigDecimal ticketSubtotal,
                                 BigDecimal discountAmount,
                                 BigDecimal foodSubtotal,
                                 BigDecimal totalAmount) {}

    public static PriceBreakdown calculateTotal(List<BigDecimal> ticketPrices,
                                                Promotion promotion,
                                                List<FoodLine> foodLines,
                                                LocalDate onDate) {
        BigDecimal ticketSubtotal = BigDecimal.ZERO;
        if (ticketPrices != null) {
            for (BigDecimal p : ticketPrices) {
                if (p != null) ticketSubtotal = ticketSubtotal.add(p);
            }
        }
        ticketSubtotal = ticketSubtotal.setScale(0, RoundingMode.HALF_UP);

        BigDecimal discount = calculateDiscount(ticketSubtotal, promotion, onDate);

        BigDecimal foodSubtotal = BigDecimal.ZERO;
        if (foodLines != null) {
            for (FoodLine fl : foodLines) {
                if (fl != null) foodSubtotal = foodSubtotal.add(fl.lineTotal());
            }
        }
        foodSubtotal = foodSubtotal.setScale(0, RoundingMode.HALF_UP);

        BigDecimal total = ticketSubtotal.subtract(discount).add(foodSubtotal);
        if (total.compareTo(BigDecimal.ZERO) < 0) total = BigDecimal.ZERO;
        return new PriceBreakdown(ticketSubtotal, discount, foodSubtotal, total);
    }
}
