package com.ticketing.hub.booking.event;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class BookingCancelledEvent {
    private Long bookingId;
    private List<Long> seatIds;
    private String userEmail;
    private String eventName;
}
