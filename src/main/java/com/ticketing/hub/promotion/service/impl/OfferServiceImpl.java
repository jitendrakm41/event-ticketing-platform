package com.ticketing.hub.promotion.service.impl;

import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.promotion.dto.OfferRequest;
import com.ticketing.hub.promotion.dto.OfferResponse;
import com.ticketing.hub.promotion.dto.OfferValidationRequest;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.DiscountType;
import com.ticketing.hub.promotion.entity.Offer;
import com.ticketing.hub.promotion.repository.OfferRepository;
import com.ticketing.hub.promotion.service.OfferService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OfferServiceImpl implements OfferService {
    private static final String TAG = "[OFFER][SERVICE]";
    private final OfferRepository offerRepository;
    private final EventService eventService;

    @Override
    @Transactional
    public OfferResponse create(OfferRequest request) {
        Event event = eventService.getEventEntity(request.getEventId());
        Offer offer = Offer.builder()
                .code(request.getCode().toUpperCase())
                .description(request.getDescription())
                .discountType(request.getDiscountType())
                .discountValue(request.getDiscountValue())
                .event(event)
                .validFrom(request.getValidFrom())
                .validTo(request.getValidTo())
                .maxUsage(request.getMaxUsage())
                .currentUsage(0)
                .build();
        return toResponse(offerRepository.save(offer));
    }

    @Override
    @Transactional(readOnly = true)
    public OfferValidationResponse validate(OfferValidationRequest request) {
        Offer offer = offerRepository
                .findByCodeAndEventId(request.getCode().toUpperCase(), request.getEventId())
                .orElse(null);

        if (offer == null) {
            return OfferValidationResponse.builder()
                    .valid(false)
                    .code(request.getCode())
                    .message("Offer code not found for this event")
                    .finalAmount(request.getOriginalAmount())
                    .build();
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(offer.getValidFrom()) || now.isAfter(offer.getValidTo())) {
            return invalidResponse(request, "Offer code has expired or is not yet valid");
        }

        if (offer.getCurrentUsage() >= offer.getMaxUsage()) {
            return invalidResponse(request, "Offer code usage limit reached");
        }

        BigDecimal discountAmount;
        if (offer.getDiscountType() == DiscountType.PERCENTAGE) {
            discountAmount = request.getOriginalAmount()
                    .multiply(offer.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            discountAmount = offer.getDiscountValue();
        }
        BigDecimal finalAmount = request.getOriginalAmount().subtract(discountAmount);
        if (finalAmount.compareTo(BigDecimal.ZERO) < 0) {
            finalAmount = BigDecimal.ZERO;
        }

        return OfferValidationResponse.builder()
                .valid(true)
                .offerId(offer.getId())
                .code(offer.getCode())
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .message("Offer code applied successfully")
                .build();
    }

    @Override
    @Transactional
    public void applyUsage(String code, Long eventId) {
        Offer offer = offerRepository.findByCodeAndEventId(code.toUpperCase(), eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found: " + code));
        if (offer.getCurrentUsage() >= offer.getMaxUsage()) {
            throw new BadRequestException("Offer code usage limit reached");
        }
        offer.setCurrentUsage(offer.getCurrentUsage() + 1);
        offerRepository.save(offer);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OfferResponse> getByEvent(Long eventId) {
        return offerRepository.findByEventId(eventId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public Offer getOfferEntity(Long id) {
        return offerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offer", id));
    }

    private OfferValidationResponse invalidResponse(OfferValidationRequest request, String message) {
        return OfferValidationResponse.builder()
                .valid(false)
                .code(request.getCode())
                .message(message)
                .finalAmount(request.getOriginalAmount())
                .build();
    }

    private OfferResponse toResponse(Offer offer) {
        return OfferResponse.builder()
                .id(offer.getId())
                .code(offer.getCode())
                .description(offer.getDescription())
                .discountType(offer.getDiscountType())
                .discountValue(offer.getDiscountValue())
                .eventId(offer.getEvent().getId())
                .validFrom(offer.getValidFrom())
                .validTo(offer.getValidTo())
                .maxUsage(offer.getMaxUsage())
                .currentUsage(offer.getCurrentUsage())
                .build();
    }
}
