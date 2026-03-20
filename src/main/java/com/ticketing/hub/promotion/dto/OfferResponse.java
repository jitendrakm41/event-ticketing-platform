package com.ticketing.hub.promotion.dto;

import com.ticketing.hub.promotion.entity.DiscountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OfferResponse {

    private Long id;
    private String code;
    private String description;
    private DiscountType discountType;
    private BigDecimal discountValue;
    private Long eventId;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private Integer maxUsage;
    private Integer currentUsage;
}
