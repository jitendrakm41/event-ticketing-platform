package com.ticketing.hub.event.service;

import com.ticketing.hub.event.dto.PricingTierCreateRequest;
import com.ticketing.hub.event.dto.PricingTierResponse;
import com.ticketing.hub.event.entity.PricingTier;

import java.util.List;

public interface PricingTierService {

    List<PricingTierResponse> createTiers(Long eventId, List<PricingTierCreateRequest> requests);

    List<PricingTierResponse> getTiers(Long eventId);

    // internal usage (used by SeatService or others)
    PricingTier getTierEntity(Long id);
}
