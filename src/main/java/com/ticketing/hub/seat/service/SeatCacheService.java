package com.ticketing.hub.seat.service;

import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.utils.CommonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatCacheService {
    private static final int RETRY_COUNT = 5;
    private static final int RETRY_DELAY_MS = 50;
    private static final Duration SEAT_AVAIL_CACHE_TTL = Duration.ofSeconds(30);
    private static final Duration LOCK_TTL = Duration.ofSeconds(5);

    private final SeatRepository seatRepository;
    private final RedisTemplate<String, String> redisTemplate;

    public List<SeatResponse> loadSeatsWithLock(String cacheKey, Long eventId) {
        String lockKey = "lock:" + cacheKey;
        String lockValue = UUID.randomUUID().toString();

        boolean lockAcquired = tryAcquireLock(lockKey, lockValue);

        if (lockAcquired) {
            return loadFromDbAndCache(cacheKey, lockKey, lockValue, eventId);
        }

        // 3. Retry cache (avoid DB stampede)
        return retryCacheThenFallback(cacheKey, eventId);
    }

    private boolean tryAcquireLock(String lockKey, String lockValue) {
        return Boolean.TRUE.equals(
                redisTemplate.opsForValue()
                        .setIfAbsent(lockKey, lockValue, LOCK_TTL)
        );
    }

    private List<SeatResponse> loadFromDbAndCache(
            String cacheKey,
            String lockKey,
            String lockValue,
            Long eventId
    ) {
        try {
            // Double check cache (important!)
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

    private List<SeatResponse> retryCacheThenFallback(String cacheKey, Long eventId) {
        for (int i = 0; i < RETRY_COUNT; i++) {
            CommonUtils.sleep(RETRY_DELAY_MS);

            List<SeatResponse> cached = readFromCache(cacheKey);
            if (cached != null) {
                return cached;
            }
        }

        // Rare fallback
        log.warn("Cache still empty, hitting DB directly for key={}", cacheKey);
        return loadAvailableSeatsFromDb(eventId);
    }

    public List<SeatResponse> readFromCache(String cacheKey) {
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

    public SeatResponse toResponse(Seat seat) {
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
