package com.ticketing.hub.promotion.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OfferValidationResponse {

    private boolean valid;
    private Long offerId;
    private String code;
    private BigDecimal discountAmount;
    private BigDecimal finalAmount;
    private String message;
}
