package com.ticketing.hub.booking.dto;

import com.ticketing.hub.seat.entity.SeatType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookingItemResponse {

    private Long seatId;
    private String tierName;
    private String seatRow;
    private String seatNumber;
    private SeatType seatType;
    private BigDecimal price;
}
