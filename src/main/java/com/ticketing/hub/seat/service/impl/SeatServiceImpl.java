package com.ticketing.hub.seat.service.impl;

import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.event.service.PricingTierService;
import com.ticketing.hub.seat.dto.SeatCreateRequest;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.SeatService;
import com.ticketing.hub.seat.utils.CommonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatServiceImpl implements SeatService {
    private static final String TAG = "[SEAT][SERVICE]";
    private static final String SEAT_AVAIL_CACHE_PREFIX = "seat-avail:";
    private static final Duration SEAT_AVAIL_CACHE_TTL = Duration.ofSeconds(30);

    private final SeatRepository seatRepository;
    private final EventService eventService;
    private final SeatHoldService seatHoldService;
    private final PricingTierService pricingTierService;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${app.seat-hold.ttl-minutes:10}")
    private int holdTtlMinutes;

    @Override
    @Transactional
    public List<SeatResponse> createSeats(Long eventId, List<SeatCreateRequest> requests) {
        Event event = eventService.getEventEntity(eventId);
        List<Seat> seats = requests.stream()
                .map(req -> {
                    PricingTier tier = pricingTierService.getTierEntity(req.getTierId());
                    return Seat.builder()
                            .event(event)
                            .pricingTier(tier)
                            .seatRow(req.getSeatRow())
                            .seatNumber(req.getSeatNumber())
                            .seatType(req.getSeatType() != null ? req.getSeatType() : SeatType.STANDARD)
                            .status(SeatStatus.AVAILABLE)
                            .build();
                })
                .collect(Collectors.toList());
        List<SeatResponse> result = seatRepository.saveAll(seats).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
        evictAvailabilityCache(eventId);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeatResponse> getAvailableSeats(Long eventId) {
        eventService.getEventEntity(eventId);

        String cacheKey = SEAT_AVAIL_CACHE_PREFIX + eventId;

        // Step 1: Try cache first
        List<SeatResponse> cached = readFromCache(cacheKey);
        if (cached != null) {
            return cached;
        }

        // Step 2: Load with distributed lock
        return loadWithLock(cacheKey, eventId);
    }

    private List<SeatResponse> loadWithLock(String cacheKey, Long eventId) {
        String lockKey = "lock:" + cacheKey;
        String lockValue = UUID.randomUUID().toString();

        boolean lockAcquired = Boolean.TRUE.equals(
                redisTemplate.opsForValue()
                        .setIfAbsent(lockKey, lockValue, Duration.ofSeconds(5))
        );

        if (lockAcquired) {
            return loadAndCacheData(cacheKey, lockKey, lockValue, eventId);
        }

        return retryOrFallback(cacheKey, eventId);
    }

    private List<SeatResponse> loadAndCacheData(
            String cacheKey,
            String lockKey,
            String lockValue,
            Long eventId
    ) {
        try {
            // Double check
            List<SeatResponse> cached = readFromCache(cacheKey);
            if (cached != null) {
                return cached;
            }

            // Load from DB
            List<SeatResponse> data = loadAvailableSeatsFromDb(eventId);

            // Cache it
            writeToCache(cacheKey, data);

            return data;

        } finally {
            CommonUtils.releaseLockSafely(redisTemplate, lockKey, lockValue, cacheKey);
        }
    }

    private List<SeatResponse> retryOrFallback(String cacheKey, Long eventId) {
        CommonUtils.sleep(50);

        List<SeatResponse> cached = readFromCache(cacheKey);
        if (cached != null) {
            return cached;
        }

        log.warn("Cache still empty, hitting DB directly for key={}", cacheKey);
        return loadAvailableSeatsFromDb(eventId);
    }

    private List<SeatResponse> readFromCache(String cacheKey) {
        try {
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return deserializeSeatResponses(cached);
            }
        } catch (Exception e) {
            log.warn("Redis read failed for key={}", cacheKey, e);
        }
        return null;
    }

    private void writeToCache(String cacheKey, List<SeatResponse> data) {
        try {
            redisTemplate.opsForValue().set(
                    cacheKey,
                    serializeSeatResponses(data),
                    SEAT_AVAIL_CACHE_TTL
            );
        } catch (Exception e) {
            log.warn("Redis write failed for key={}", cacheKey, e);
        }
    }

    private List<SeatResponse> loadAvailableSeatsFromDb(Long eventId) {
        return seatRepository.findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SeatResponse> getAllSeats(Long eventId) {
        eventService.getEventEntity(eventId);
        return seatRepository.findByEventId(eventId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public SeatHoldResponse holdSeats(Long eventId, SeatHoldRequest request) {
        eventService.getEventEntity(eventId);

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

    /*@Transactional
    public void bookSeats(List<Long> seatIds) {
        List<Seat> seats = seatRepository.findAllById(seatIds);
        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.HELD) {
                throw new SeatNotAvailableException("Seat " + seat.getId() + " is not in HELD state");
            }
            seat.setStatus(SeatStatus.BOOKED);
            // Release Redis hold — seat is now permanently booked in DB
            seatHoldService.releaseHold(seat.getEvent().getId(), List.of(seat.getId()));
        }
        seatRepository.saveAll(seats);
        // Evict cache for all affected events
        seats.stream().map(s -> s.getEvent().getId()).distinct().forEach(this::evictAvailabilityCache);
    }*/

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
            String cacheKey = SEAT_AVAIL_CACHE_PREFIX + eventId;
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

    private String serializeSeatResponses(List<SeatResponse> responses) {
        // Format: id,eventId,tierId,tierName,seatRow,seatNumber,seatType,basePrice,status
        return responses.stream()
                .map(r -> r.getId() + "," + r.getEventId() + "," + r.getTierId() + "," +
                        r.getTierName() + "," + r.getSeatRow() + "," +
                        r.getSeatNumber() + "," + r.getSeatType() + "," + r.getBasePrice() + "," +
                        r.getStatus())
                .collect(Collectors.joining("|"));
    }

    private List<SeatResponse> deserializeSeatResponses(String data) {
        if (data == null || data.isEmpty()) {
            return List.of();
        }
        return java.util.Arrays.stream(data.split("\\|"))
                .map(entry -> {
                    String[] parts = entry.split(",");
                    return SeatResponse.builder()
                            .id(Long.parseLong(parts[0]))
                            .eventId(Long.parseLong(parts[1]))
                            .tierId(Long.parseLong(parts[2]))
                            .tierName(parts[3])
                            .seatRow(parts[4])
                            .seatNumber(parts[5])
                            .seatType(SeatType.valueOf(parts[6]))
                            .basePrice(new java.math.BigDecimal(parts[7]))
                            .status(SeatStatus.valueOf(parts[8]))
                            .build();
                })
                .collect(Collectors.toList());
    }

    private SeatResponse toResponse(Seat seat) {
        PricingTier tier = seat.getPricingTier();
        return SeatResponse.builder()
                .id(seat.getId())
                .eventId(seat.getEvent().getId())
                .tierId(tier.getId())
                .tierName(tier.getName())
                .seatRow(seat.getSeatRow())
                .seatNumber(seat.getSeatNumber())
                .seatType(seat.getSeatType())
                .basePrice(tier.getBasePrice())
                .status(seat.getStatus())
                .build();
    }
}
