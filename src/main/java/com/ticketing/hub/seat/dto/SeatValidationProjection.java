package com.ticketing.hub.seat.dto;

import com.ticketing.hub.seat.entity.SeatStatus;

import java.math.BigDecimal;

public interface SeatValidationProjection {
    Long getId();
    SeatStatus getStatus();
    Long getEventId();
    BigDecimal getPrice();
}
