package com.ticketing.hub.seat.dto;

import com.ticketing.hub.seat.entity.SeatType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SeatCreateRequest {

    @NotNull(message = "Tier ID is required")
    private Long tierId;

    @NotBlank(message = "Seat row is required")
    private String seatRow;

    @NotBlank(message = "Seat number is required")
    private String seatNumber;

    @Builder.Default
    private SeatType seatType = SeatType.STANDARD;
}
