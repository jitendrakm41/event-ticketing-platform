package com.ticketing.hub.seat.service.impl;

import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.entity.Seat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Separate Spring bean so that @Async calls go through the AOP proxy.
 * Handles: async cache refresh, cache read/write, DB loading.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeatCacheRefreshService {

    static final String SEAT_AVAIL_CACHE_PREFIX = "seat-avail:";

    /**
     * Hard TTL — Redis evicts after this. Set generously so the scheduler/eviction
     * handles freshness, not TTL expiry. Cache misses should be rare.
     */
    static final Duration CACHE_HARD_TTL = Duration.ofMinutes(5);

    /**
     * Soft-expiry window — after this many seconds the data is "stale" and
     * the next reader triggers an async background refresh.  Reads still return
     * the stale value instantly.
     */
    private static final long SOFT_EXPIRY_SECONDS = 15;

    private static final String REFRESH_LOCK_PREFIX = "refresh-lock:";
    private static final Duration REFRESH_LOCK_TTL = Duration.ofSeconds(10);

    /** Atomic Lua: delete key only if value matches (safe lock release). */
    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT;
    static {
        RELEASE_LOCK_SCRIPT = new DefaultRedisScript<>();
        RELEASE_LOCK_SCRIPT.setScriptText(
                "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                "  return redis.call('del', KEYS[1]) " +
                "else " +
                "  return 0 " +
                "end"
        );
        RELEASE_LOCK_SCRIPT.setResultType(Long.class);
    }

    private final SeatRepository seatRepository;
    private final RedisTemplate<String, String> redisTemplate;

    // ── Cache read / write ──────────────────────────────────────────────

    /**
     * Read from cache.  Returns null on miss or Redis failure.
     * The stored value is prefixed with an epoch-second timestamp
     * so callers can check staleness.
     */
    public CacheResult readFromCache(String cacheKey) {
        try {
            String raw = redisTemplate.opsForValue().get(cacheKey);
            if (raw == null) return null;

            // Format: "<epoch_seconds>\n<serialized_data>"
            int sep = raw.indexOf('\n');
            if (sep < 0) return null;

            long writtenAt = Long.parseLong(raw.substring(0, sep));
            String payload = raw.substring(sep + 1);
            List<SeatResponse> data = deserialize(payload);
            boolean stale = Instant.now().getEpochSecond() - writtenAt > SOFT_EXPIRY_SECONDS;
            return new CacheResult(data, stale);
        } catch (Exception e) {
            log.warn("Redis read failed for key={}", cacheKey, e);
            return null;
        }
    }

    public void writeToCache(String cacheKey, List<SeatResponse> data) {
        try {
            String payload = Instant.now().getEpochSecond() + "\n" + serialize(data);
            redisTemplate.opsForValue().set(cacheKey, payload, CACHE_HARD_TTL);
        } catch (Exception e) {
            log.warn("Redis write failed for key={}", cacheKey, e);
        }
    }

    // ── Async refresh (runs on @Async thread pool) ──────────────────────

    /**
     * Triggered only when cached data is stale.  At most one thread refreshes
     * at a time per event (distributed lock).
     */
    @Async
    @Transactional(readOnly = true)
    public void refreshAsync(Long eventId, String cacheKey) {
        String lockKey = REFRESH_LOCK_PREFIX + cacheKey;
        String lockValue = UUID.randomUUID().toString();

        boolean acquired = Boolean.TRUE.equals(
                redisTemplate.opsForValue()
                        .setIfAbsent(lockKey, lockValue, REFRESH_LOCK_TTL)
        );
        if (!acquired) return;   // another thread is already refreshing

        try {
            List<SeatResponse> fresh = loadFromDb(eventId);
            writeToCache(cacheKey, fresh);
            log.debug("Async cache refresh completed for eventId={}", eventId);
        } catch (Exception e) {
            log.warn("Async cache refresh failed for eventId={}", eventId, e);
        } finally {
            releaseLockAtomically(lockKey, lockValue);
        }
    }

    // ── DB loading ──────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SeatResponse> loadFromDb(Long eventId) {
        return seatRepository.findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    // ── Lock release (Lua — atomic) ─────────────────────────────────────

    private void releaseLockAtomically(String lockKey, String lockValue) {
        try {
            redisTemplate.execute(RELEASE_LOCK_SCRIPT,
                    Collections.singletonList(lockKey), lockValue);
        } catch (Exception e) {
            log.warn("Failed to release lock key={}", lockKey, e);
        }
    }

    // ── Serialization ───────────────────────────────────────────────────

    private String serialize(List<SeatResponse> responses) {
        return responses.stream()
                .map(r -> r.getId() + "," + r.getEventId() + "," + r.getTierId() + "," +
                        r.getTierName() + "," + r.getSeatRow() + "," +
                        r.getSeatNumber() + "," + r.getSeatType() + "," +
                        r.getBasePrice() + "," + r.getStatus())
                .collect(Collectors.joining("|"));
    }

    private List<SeatResponse> deserialize(String data) {
        if (data == null || data.isEmpty()) return List.of();
        return Arrays.stream(data.split("\\|"))
                .map(entry -> {
                    String[] p = entry.split(",");
                    return SeatResponse.builder()
                            .id(Long.parseLong(p[0]))
                            .eventId(Long.parseLong(p[1]))
                            .tierId(Long.parseLong(p[2]))
                            .tierName(p[3])
                            .seatRow(p[4])
                            .seatNumber(p[5])
                            .seatType(SeatType.valueOf(p[6]))
                            .basePrice(new java.math.BigDecimal(p[7]))
                            .status(SeatStatus.valueOf(p[8]))
                            .build();
                })
                .collect(Collectors.toList());
    }

    public boolean tryAcquireRefreshLock(String cacheKey) {
        String lockKey = REFRESH_LOCK_PREFIX + cacheKey;

        return Boolean.TRUE.equals(
                redisTemplate.opsForValue()
                        .setIfAbsent(lockKey, "pre-lock", Duration.ofSeconds(5))
        );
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

    // ── Cache result holder ─────────────────────────────────────────────

    public record CacheResult(List<SeatResponse> data, boolean stale) {}
}
