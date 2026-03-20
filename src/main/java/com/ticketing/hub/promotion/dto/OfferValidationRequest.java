package com.ticketing.hub.promotion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OfferValidationRequest {

    @NotBlank(message = "Offer code is required")
    private String code;

    @NotNull(message = "Event ID is required")
    private Long eventId;

    @NotNull(message = "Original amount is required")
    private BigDecimal originalAmount;
}
