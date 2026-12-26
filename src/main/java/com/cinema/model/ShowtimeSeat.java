package com.cinema.model;

import java.math.BigDecimal;

/**
 * ShowtimeSeat holds the persisted price_modifier from the database.
 * It NEVER overrides priceModifier in setSeat() — pricing is computed solely in PricingService.
 */
public class ShowtimeSeat {
    public enum Status {
        AVAILABLE("Trống"),
        UNDER_REPAIR("Hỏng / Bảo trì"),
        RESERVED("Đang giữ"),
        BOOKED("Đã bán");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        public static Status fromString(String s) {
            if (s == null || s.isBlank()) return AVAILABLE;
            try {
                return Status.valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return AVAILABLE;
            }
        }
    }

    private int id;
    private BigDecimal priceModifier = BigDecimal.ZERO;
    private Status status = Status.AVAILABLE;
    private int seatId;
    private int showtimeId;
    private String rowLabel;
    private int seatNumber;
    private SeatType seatType = SeatType.REGULAR;
    private boolean broken;
    private BigDecimal basePrice = BigDecimal.ZERO;

    public ShowtimeSeat() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public BigDecimal getPriceModifier() { return priceModifier; }
    public void setPriceModifier(BigDecimal priceModifier) { this.priceModifier = priceModifier != null ? priceModifier : BigDecimal.ZERO; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public int getSeatId() { return seatId; }
    public void setSeatId(int seatId) { this.seatId = seatId; }

    public int getShowtimeId() { return showtimeId; }
    public void setShowtimeId(int showtimeId) { this.showtimeId = showtimeId; }

    public String getRowLabel() { return rowLabel; }
    public void setRowLabel(String rowLabel) { this.rowLabel = rowLabel; }

    public int getSeatNumber() { return seatNumber; }
    public void setSeatNumber(int seatNumber) { this.seatNumber = seatNumber; }

    public SeatType getSeatType() { return seatType; }
    public void setSeatType(SeatType seatType) { this.seatType = seatType; }

    public boolean isBroken() { return broken; }
    public void setBroken(boolean broken) { this.broken = broken; }

    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal basePrice) { this.basePrice = basePrice != null ? basePrice : BigDecimal.ZERO; }

    public String getSeatLabel() {
        return (rowLabel != null ? rowLabel : "") + seatNumber;
    }

    public boolean isSelectable() {
        return status == Status.AVAILABLE && !broken;
    }
}
