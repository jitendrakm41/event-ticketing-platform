package com.ticketing.hub.seat;

import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatCacheService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatCacheServiceTest {

    @Mock private SeatRepository seatRepository;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    @InjectMocks private SeatCacheService seatCacheService;

    private final String cacheKey = "seat:1";
    private final String lockKey = "lock:" + cacheKey;
    private final Long eventId = 1L;

    @BeforeEach
    void setup() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    // Lock acquired → DB call + cache write
    @Test
    @DisplayName("Should load from DB and cache when lock is acquired and cache is empty")
    void shouldLoadFromDb_LockAcquired_CacheWrite() {
        // GIVEN
        when(valueOperations.setIfAbsent(eq(lockKey), anyString(), any())).thenReturn(true);
        when(valueOperations.get(cacheKey)).thenReturn(null);

        List<Seat> seats = List.of(mockSeat());
        when(seatRepository.findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE)).thenReturn(seats);

        // WHEN
        List<SeatResponse> result = seatCacheService.loadSeatsWithLock(cacheKey, eventId);

        // THEN
        assertNotNull(result, "Result should not be null when DB returns data");
        assertEquals(1, result.size(), "Expected exactly one seat response");

        verify(seatRepository).findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE);
        verify(valueOperations).set(eq(cacheKey), anyString(), any(Duration.class));
    }

    // Lock acquired → cache hit (double-check)
    @Test
    @DisplayName("Should return cached data when lock is acquired and cache already exists")
    void shouldReturnFromCache_LockAcquired_CacheExists() {
        // GIVEN
        when(valueOperations.setIfAbsent(eq(lockKey), anyString(), any())).thenReturn(true);
        when(valueOperations.get(cacheKey)).thenReturn("1,1,1,VIP,A,1,STANDARD,100,AVAILABLE");

        // WHEN
        List<SeatResponse> result = seatCacheService.loadSeatsWithLock(cacheKey, eventId);

        // THEN
        assertNotNull(result, "Should return cached data");
        verify(seatRepository, never()).findByEventIdAndStatus(any(), any());
    }

    // Lock NOT acquired → retry success
    @Test
    @DisplayName("Should return cached data during retry when lock is not acquired")
    void shouldReturnCache_LockNotAcquired_CacheAvailableDuringRetry() {
        // GIVEN
        when(valueOperations.setIfAbsent(eq(lockKey), anyString(), any())).thenReturn(false);
        when(valueOperations.get(cacheKey))
                .thenReturn(null)
                .thenReturn("1,1,1,VIP,A,1,STANDARD,100,AVAILABLE");

        // WHEN
        List<SeatResponse> result = seatCacheService.loadSeatsWithLock(cacheKey, eventId);

        // THEN
        assertNotNull(result, "Should return cached data during retry");
        verify(seatRepository, never()).findByEventIdAndStatus(any(), any());
    }

    // Lock NOT acquired → retry fails → fallback DB
    @Test
    @DisplayName("Should fallback to DB when cache is empty after retries")
    void shouldFallbackToDb_CacheStillEmptyAfterRetries() {
        // GIVEN
        when(valueOperations.setIfAbsent(eq(lockKey), anyString(), any())).thenReturn(false);
        when(valueOperations.get(cacheKey)).thenReturn(null);

        List<Seat> seats = List.of(mockSeat());
        when(seatRepository.findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE)).thenReturn(seats);

        // WHEN
        List<SeatResponse> result = seatCacheService.loadSeatsWithLock(cacheKey, eventId);

        // THEN
        assertNotNull(result, "Should fallback to DB");
        verify(seatRepository).findByEventIdAndStatus(eventId, SeatStatus.AVAILABLE);
    }

    // Redis read failure → handled gracefully
    @Test
    @DisplayName("Should return null when Redis read fails")
    void shouldReturnNull_whenRedisThrowsException() {
        // GIVEN
        when(valueOperations.get(cacheKey)).thenThrow(new RuntimeException("Redis error"));

        // WHEN
        List<SeatResponse> result = seatCacheService.readFromCache(cacheKey);

        // THEN
        assertNull(result, "Should return null on Redis failure");
    }

    //  Helper
    private Seat mockSeat() {
        Seat seat = mock(Seat.class);
        PricingTier tier = mock(PricingTier.class);
        Event event = mockEvent();

        when(seat.getId()).thenReturn(1L);
        when(seat.getEvent()).thenReturn(event);
        when(seat.getPricingTier()).thenReturn(tier);
        when(seat.getSeatRow()).thenReturn("A");
        when(seat.getSeatNumber()).thenReturn("1");
        when(seat.getSeatType()).thenReturn(SeatType.STANDARD);
        when(seat.getStatus()).thenReturn(SeatStatus.AVAILABLE);

        when(tier.getId()).thenReturn(1L);
        when(tier.getName()).thenReturn("VIP");
        when(tier.getBasePrice()).thenReturn(new BigDecimal("100"));

        return seat;
    }

    private Event mockEvent() {
        Event event = mock(Event.class);
        when(event.getId()).thenReturn(eventId);
        return event;
    }
}
