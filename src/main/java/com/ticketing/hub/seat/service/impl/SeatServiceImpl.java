package com.ticketing.hub.seat.service.impl;

import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.service.PricingTierService;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.SeatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatServiceImpl implements SeatService {
    private static final String TAG = "[SEAT][SERVICE]";

    private final SeatRepository seatRepository;
    private final SeatHoldService seatHoldService;
    private final PricingTierService pricingTierService;
    private final SeatCacheRefreshService cacheService;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${app.seat-hold.ttl-minutes:10}")
    private int holdTtlMinutes;

    /**
     * Cache-first: no @Transactional here — avoids opening a DB connection on cache hits.
     * DB is only touched on cache miss (via cacheService) or async refresh.
     */
    @Override
    public List<SeatResponse> getAvailableSeats(Long eventId) {
        String cacheKey = SeatCacheRefreshService.SEAT_AVAIL_CACHE_PREFIX + eventId;

        // Step 1: Read from cache (includes soft-expiry check)
        SeatCacheRefreshService.CacheResult result = cacheService.readFromCache(cacheKey);

        if (result != null) {
            // Step 2: Only refresh if data is stale (soft-expiry passed)
            if (result.stale() && cacheService.tryAcquireRefreshLock(cacheKey)) {
                cacheService.refreshAsync(eventId, cacheKey);
            }
            return result.data();
        }

        // Step 3: Cache miss — load from DB synchronously
        List<SeatResponse> data = cacheService.loadFromDb(eventId);
        cacheService.writeToCache(cacheKey, data);
        return data;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeatResponse> getAllSeats(Long eventId) {
        // getAllSeats returns ALL seats (not just available), so no caching here
        return seatRepository.findByEventId(eventId).stream()
                .map(cacheService::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public SeatHoldResponse holdSeats(Long eventId, SeatHoldRequest request) {
        // Step 1: Validate seats exist and are AVAILABLE in DB
        List<Seat> seats = seatRepository.findByIdInAndEventId(request.getSeatIds(), eventId);
        if (seats.size() != request.getSeatIds().size()) {
            throw new ResourceNotFoundException("One or more seats not found for this event");
        }
        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new SeatNotAvailableException(
                        "Seat " + seat.getSeatRow() + seat.getSeatNumber()
                                + " is not available (current status: " + seat.getStatus() + ")");
            }
        }

        // Step 2: Acquire hold via Redis SETNX (atomic lock + hold in one step)
        String holdToken = seatHoldService.createHold(eventId, request.getSeatIds(), request.getUserId(), holdTtlMinutes);
        if (holdToken == null) {
            throw new SeatNotAvailableException(
                    "One or more seats are currently being held by another user. Please try again.");
        }

        try {
            // Step 3: Update DB state
            for (Seat seat : seats) {
                seat.setStatus(SeatStatus.HELD);
            }
            seatRepository.saveAll(seats);
            evictAvailabilityCache(eventId);

            List<Long> heldIds = seats.stream().map(Seat::getId).collect(Collectors.toList());
            return SeatHoldResponse.builder()
                    .eventId(eventId)
                    .heldSeatIds(heldIds)
                    .holdToken(holdToken)
                    .holdExpiresAt(LocalDateTime.now().plusMinutes(holdTtlMinutes))
                    .message("Seats held successfully for " + holdTtlMinutes + " minutes")
                    .build();
        } catch (Exception ex) {
            // Rollback Redis holds if DB update fails
            seatHoldService.releaseHold(eventId, request.getSeatIds());
            throw ex;
        }
    }

    @Override
    public void bookSeats(List<Long> seatIds) {

        List<Seat> seats = markSeatsBooked(seatIds);

        seatHoldService.releaseHold(
                seats.get(0).getEvent().getId(),
                seatIds
        );

        // Evict cache for all affected events
        seats.stream().map(s -> s.getEvent().getId()).distinct().forEach(this::evictAvailabilityCache);
    }

    @Transactional
    public List<Seat> markSeatsBooked(List<Long> seatIds) {

        List<Seat> seats = seatRepository.findAllById(seatIds);

        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.HELD) {
                throw new SeatNotAvailableException("Seat " + seat.getId() + " is not in HELD state");
            }
            seat.setStatus(SeatStatus.BOOKED);
        }

        return seatRepository.saveAll(seats);
    }

    @Override
    public void releaseSeats(List<Long> seatIds) {
        List<Seat> seats = markSeatsAvailable(seatIds);

        seatHoldService.releaseHold(
                seats.get(0).getEvent().getId(),
                seatIds
        );
        seats.stream()
                .map(s -> s.getEvent().getId())
                .distinct()
                .forEach(this::evictAvailabilityCache);
    }

    @Override
    @Transactional
    public List<Seat> markSeatsAvailable(List<Long> seatIds) {

        List<Seat> seats = seatRepository.findAllById(seatIds);

        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                seat.setStatus(SeatStatus.AVAILABLE);
            }
        }

        return seatRepository.saveAll(seats);
    }

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void releaseExpiredHolds() {
        List<Seat> heldSeats = seatRepository.findByStatus(SeatStatus.HELD);
        List<Seat> expired = heldSeats.stream()
                .filter(seat -> !seatHoldService.isHeld(seat.getEvent().getId(), seat.getId()))
                .collect(Collectors.toList());
        if (!expired.isEmpty()) {
            log.info("{} Releasing {} expired seat holds (Redis TTL expired)", TAG, expired.size());
            for (Seat seat : expired) {
                seat.setStatus(SeatStatus.AVAILABLE);
            }
            seatRepository.saveAll(expired);
            expired.stream().map(s -> s.getEvent().getId()).distinct().forEach(this::evictAvailabilityCache);
        }
    }

    /**
     * Invalidate the cached available seats for an event.
     * Called whenever seat status changes (hold, book, release).
     */
    private void evictAvailabilityCache(Long eventId) {
        try {
            String cacheKey = SeatCacheRefreshService.SEAT_AVAIL_CACHE_PREFIX + eventId;
            redisTemplate.delete(cacheKey);
            log.debug("{} Evicted seat availability cache for eventId={}", TAG, eventId);
        } catch (Exception e) {
            log.warn("{} Failed to evict seat availability cache for eventId={}", TAG, eventId, e);
        }
    }

    @Override
    public Seat getSeatEntity(Long id) {
        return seatRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Seat", id));
    }

}
