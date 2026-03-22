package com.ticketing.hub.promotion.service;

import com.ticketing.hub.promotion.dto.OfferRequest;
import com.ticketing.hub.promotion.dto.OfferResponse;
import com.ticketing.hub.promotion.dto.OfferValidationRequest;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.Offer;

import java.util.List;

public interface OfferService {

    OfferResponse create(OfferRequest request);

    OfferValidationResponse validate(OfferValidationRequest request);

    void applyUsage(String code, Long eventId);

    List<OfferResponse> getByEvent(Long eventId);

    // internal usage (used by BookingService)
    Offer getOfferEntity(Long id);
}
