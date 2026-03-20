package com.ticketing.hub.seat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatHoldResponse {

    private Long eventId;
    private List<Long> heldSeatIds;
    private String holdToken;
    private LocalDateTime holdExpiresAt;
    private String message;
}
