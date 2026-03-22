package com.ticketing.hub.event.service.impl;

import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.dto.PricingTierCreateRequest;
import com.ticketing.hub.event.dto.PricingTierResponse;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.event.repository.PricingTierRepository;
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.event.service.PricingTierService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PricingTierServiceImpl implements PricingTierService {

    private final PricingTierRepository pricingTierRepository;
    private final EventService eventService;

    @Override
    @Transactional
    public List<PricingTierResponse> createTiers(Long eventId, List<PricingTierCreateRequest> requests) {
        Event event = eventService.getEventEntity(eventId);
        List<PricingTier> tiers = requests.stream()
                .map(req -> PricingTier.builder()
                        .event(event)
                        .name(req.getName())
                        .basePrice(req.getBasePrice())
                        .build())
                .collect(Collectors.toList());
        return pricingTierRepository.saveAll(tiers).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PricingTierResponse> getTiers(Long eventId) {
        eventService.getEventEntity(eventId);
        return pricingTierRepository.findByEventId(eventId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    public PricingTier getTierEntity(Long id) {
        return pricingTierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PricingTier", id));
    }

    private PricingTierResponse toResponse(PricingTier tier) {
        return PricingTierResponse.builder()
                .id(tier.getId())
                .eventId(tier.getEvent().getId())
                .name(tier.getName())
                .basePrice(tier.getBasePrice())
                .build();
    }
}
