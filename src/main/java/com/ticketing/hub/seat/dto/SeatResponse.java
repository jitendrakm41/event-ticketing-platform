package com.ticketing.hub.seat.dto;

import com.ticketing.hub.seat.entity.SeatStatus;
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
public class SeatResponse {

    private Long id;
    private Long eventId;
    private Long tierId;
    private String tierName;
    private String seatRow;
    private String seatNumber;
    private SeatType seatType;
    private BigDecimal basePrice;
    private SeatStatus status;
}
