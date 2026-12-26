package com.cinema.model;

public class Seat {
    private int id;
    private String rowLabel;
    private int seatNumber;
    private SeatType seatType = SeatType.REGULAR;
    private boolean broken;
    private boolean active = true;
    private int theaterId;

    public Seat() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getRowLabel() { return rowLabel; }
    public void setRowLabel(String rowLabel) { this.rowLabel = rowLabel; }

    public int getSeatNumber() { return seatNumber; }
    public void setSeatNumber(int seatNumber) { this.seatNumber = seatNumber; }

    public SeatType getSeatType() { return seatType; }
    public void setSeatType(SeatType seatType) { this.seatType = seatType; }

    public boolean isBroken() { return broken; }
    public void setBroken(boolean broken) { this.broken = broken; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public int getTheaterId() { return theaterId; }
    public void setTheaterId(int theaterId) { this.theaterId = theaterId; }

    public String getSeatLabel() {
        return (rowLabel != null ? rowLabel : "") + seatNumber;
    }

    @Override
    public String toString() { return getSeatLabel(); }
}
