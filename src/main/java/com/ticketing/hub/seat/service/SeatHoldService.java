package com.ticketing.hub.seat.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages seat holds in Redis with hold tokens.
 * Also serves as the distributed lock — uses SETNX (set-if-not-exists)
 * so only one user can hold a seat at a time.
 *
 * Key:   seat-hold:{eventId}:{seatId}
 * Value: {userId}:{holdToken}
 * TTL:   configured hold duration (default 10 min)
 *
 * The holdToken is a UUID generated when seats are held and must be
 * presented by the client when creating a booking (verifyHold).
 * Redis TTL provides real-time expiry — no scheduler needed.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeatHoldService {
    private static final String TAG = "[SEAT-HOLD][SERVICE]";
    private static final String SEAT_HOLD_PREFIX = "seat-hold:";

    private final RedisTemplate<String, String> redisTemplate;

    /**
     * Atomically create hold entries in Redis using SETNX (set-if-not-exists).
     * This serves as both the distributed lock AND the hold — if another user
     * already holds the seat, SETNX fails and we rollback.
     *
     * @return the holdToken if ALL seats were held, or null if any seat was already held
     */
    public String createHold(Long eventId, List<Long> seatIds, Long userId, int ttlMinutes) {
        String holdToken = UUID.randomUUID().toString();
        String value = userId + ":" + holdToken;
        Duration ttl = Duration.ofMinutes(ttlMinutes);
        List<String> acquiredKeys = new ArrayList<>();

        for (Long seatId : seatIds) {
            String key = buildKey(eventId, seatId);
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, value, ttl);

            if (Boolean.TRUE.equals(acquired)) {
                acquiredKeys.add(key);
                log.debug("{} Hold acquired: key={}, userId={}, token={}, ttl={}m", TAG, key, userId, holdToken, ttlMinutes);
            } else {
                // Another user holds this seat — rollback all acquired holds
                log.warn("{} Hold failed: key={} already held. Rolling back {} holds.", TAG, key, acquiredKeys.size());
                for (String acquired_key : acquiredKeys) {
                    redisTemplate.delete(acquired_key);
                }
                return null;
            }
        }

        log.info("{} Hold created: eventId={}, seats={}, userId={}, holdToken={}, ttl={}m",
                TAG, eventId, seatIds, userId, holdToken, ttlMinutes);
        return holdToken;
    }

    /**
     * Verify that the given holdToken is still valid for all requested seats.
     * Returns true only if ALL seats have an active hold matching the token.
     */
    public boolean verifyHold(String holdToken, Long userId, Long eventId, List<Long> seatIds) {
        for (Long seatId : seatIds) {
            String key = buildKey(eventId, seatId);
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                log.warn("{} Hold verification failed: key={} expired or not found", TAG, key);
                return false;
            }
            Long storedUserId = extractUserId(value);
            String storedToken = extractToken(value);
            if (!holdToken.equals(storedToken)) {
                log.warn("{} Hold verification failed: key={} token mismatch (expected={}, found={})",
                        TAG, key, holdToken, storedToken);
                return false;
            }

            if (!userId.equals(storedUserId)) {
                log.warn("{} User mismatch: key={}, expectedUser={}, actualUser={}",
                        TAG, key, userId, storedUserId);
                return false;
            }
        }
        log.info("{} Hold verified: holdToken={}, eventId={}, seats={}", TAG, holdToken, eventId, seatIds);
        return true;
    }

    /**
     * Release holds for the given seats (delete Redis keys).
     */
    public void releaseHold(Long eventId, List<Long> seatIds) {
        for (Long seatId : seatIds) {
            String key = buildKey(eventId, seatId);
            Boolean deleted = redisTemplate.delete(key);
            if (Boolean.TRUE.equals(deleted)) {
                log.debug("{} Released hold: key={}", TAG, key);
            }
        }
        log.info("{} Released {} seat holds for eventId={}", TAG, seatIds.size(), eventId);
    }

    /**
     * Check if a seat has an active hold in Redis.
     */
    public boolean isHeld(Long eventId, Long seatId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(buildKey(eventId, seatId)));
    }

    /**
     * Get hold info for a seat: returns userId if hold exists.
     */
    public Optional<Long> getHoldUserId(Long eventId, Long seatId) {
        String value = redisTemplate.opsForValue().get(buildKey(eventId, seatId));
        if (value != null) {
            return Optional.of(extractUserId(value));
        }
        return Optional.empty();
    }

    private String buildKey(Long eventId, Long seatId) {
        return SEAT_HOLD_PREFIX + eventId + ":" + seatId;
    }

    private Long extractUserId(String value) {
        return Long.parseLong(value.split(":")[0]);
    }

    private String extractToken(String value) {
        return value.split(":", 2)[1];
    }
}
