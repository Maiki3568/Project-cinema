package com.cinema.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Ticket {
    private int id;
    private String ticketCode;
    private int bookingId;
    private int showtimeSeatId;
    private TicketType ticketType = TicketType.ADULT;
    private BigDecimal price = BigDecimal.ZERO;
    private LocalDateTime checkedInAt;
    private Boolean activeSeatFlag = Boolean.TRUE;

    // Joined display fields
    private String seatLabel;
    private SeatType seatType = SeatType.REGULAR;
    private String movieTitle;
    private Integer cinemaId;
    private String cinemaName;
    private String theaterName;
    private LocalDateTime showtimeStart;
    private LocalDateTime showtimeEnd;
    private String bookingCode;
    private BookingStatus bookingStatus;
    private boolean showtimeActive = true;
    private String customerDisplay;

    public Ticket() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTicketCode() { return ticketCode; }
    public void setTicketCode(String ticketCode) { this.ticketCode = ticketCode; }

    public int getBookingId() { return bookingId; }
    public void setBookingId(int bookingId) { this.bookingId = bookingId; }

    public int getShowtimeSeatId() { return showtimeSeatId; }
    public void setShowtimeSeatId(int showtimeSeatId) { this.showtimeSeatId = showtimeSeatId; }

    public TicketType getTicketType() { return ticketType; }
    public void setTicketType(TicketType ticketType) { this.ticketType = ticketType; }

    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price != null ? price : BigDecimal.ZERO; }

    public LocalDateTime getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(LocalDateTime checkedInAt) { this.checkedInAt = checkedInAt; }

    public Boolean getActiveSeatFlag() { return activeSeatFlag; }
    public void setActiveSeatFlag(Boolean activeSeatFlag) { this.activeSeatFlag = activeSeatFlag; }

    public String getSeatLabel() { return seatLabel; }
    public void setSeatLabel(String seatLabel) { this.seatLabel = seatLabel; }

    public SeatType getSeatType() { return seatType; }
    public void setSeatType(SeatType seatType) { this.seatType = seatType; }

    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }

    public Integer getCinemaId() { return cinemaId; }
    public void setCinemaId(Integer cinemaId) { this.cinemaId = cinemaId; }

    public String getCinemaName() { return cinemaName; }
    public void setCinemaName(String cinemaName) { this.cinemaName = cinemaName; }

    public String getTheaterName() { return theaterName; }
    public void setTheaterName(String theaterName) { this.theaterName = theaterName; }

    public LocalDateTime getShowtimeStart() { return showtimeStart; }
    public void setShowtimeStart(LocalDateTime showtimeStart) { this.showtimeStart = showtimeStart; }

    public LocalDateTime getShowtimeEnd() { return showtimeEnd; }
    public void setShowtimeEnd(LocalDateTime showtimeEnd) { this.showtimeEnd = showtimeEnd; }

    public String getBookingCode() { return bookingCode; }
    public void setBookingCode(String bookingCode) { this.bookingCode = bookingCode; }

    public BookingStatus getBookingStatus() { return bookingStatus; }
    public void setBookingStatus(BookingStatus bookingStatus) { this.bookingStatus = bookingStatus; }

    public boolean isShowtimeActive() { return showtimeActive; }
    public void setShowtimeActive(boolean showtimeActive) { this.showtimeActive = showtimeActive; }

    public String getCustomerDisplay() { return customerDisplay; }
    public void setCustomerDisplay(String customerDisplay) { this.customerDisplay = customerDisplay; }
}
