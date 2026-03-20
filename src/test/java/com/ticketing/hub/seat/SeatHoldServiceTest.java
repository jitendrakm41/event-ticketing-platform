package com.ticketing.hub.seat;

import com.ticketing.hub.seat.service.SeatHoldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatHoldServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private SeatHoldService seatHoldService;

    @BeforeEach
    void setUp() {
        seatHoldService = new SeatHoldService(redisTemplate);
    }

    @Test
    void createHold_shouldCreateHoldEntriesAndReturnToken() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("seat-hold:1:10"), contains("5:"), eq(Duration.ofMinutes(10)))).thenReturn(true);
        when(valueOperations.setIfAbsent(eq("seat-hold:1:11"), contains("5:"), eq(Duration.ofMinutes(10)))).thenReturn(true);

        String holdToken = seatHoldService.createHold(1L, List.of(10L, 11L), 5L, 10);

        assertThat(holdToken).isNotNull().isNotEmpty();
        verify(valueOperations).setIfAbsent(eq("seat-hold:1:10"), contains("5:"), eq(Duration.ofMinutes(10)));
        verify(valueOperations).setIfAbsent(eq("seat-hold:1:11"), contains("5:"), eq(Duration.ofMinutes(10)));
    }

    @Test
    void createHold_shouldReturnNullAndRollbackWhenSeatAlreadyHeld() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("seat-hold:1:10"), anyString(), eq(Duration.ofMinutes(10)))).thenReturn(true);
        when(valueOperations.setIfAbsent(eq("seat-hold:1:11"), anyString(), eq(Duration.ofMinutes(10)))).thenReturn(false);
        when(redisTemplate.delete(anyString())).thenReturn(true);

        String holdToken = seatHoldService.createHold(1L, List.of(10L, 11L), 5L, 10);

        assertThat(holdToken).isNull();
        // First key should be rolled back
        verify(redisTemplate).delete("seat-hold:1:10");
    }

    @Test
    void createHold_shouldReturnNullWhenFirstSeatAlreadyHeld() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("seat-hold:1:10"), anyString(), eq(Duration.ofMinutes(10)))).thenReturn(false);

        String holdToken = seatHoldService.createHold(1L, List.of(10L, 11L), 5L, 10);

        assertThat(holdToken).isNull();
        // Second seat should never be attempted
        verify(valueOperations, never()).setIfAbsent(eq("seat-hold:1:11"), anyString(), any(Duration.class));
    }

    @Test
    void verifyHold_shouldReturnTrueWhenAllSeatsHaveMatchingToken() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        String token = "abc-123";
        when(valueOperations.get("seat-hold:1:10")).thenReturn("5:" + token);
        when(valueOperations.get("seat-hold:1:11")).thenReturn("5:" + token);

        boolean valid = seatHoldService.verifyHold(token, 5L, 1L, List.of(10L, 11L));

        assertThat(valid).isTrue();
    }

    @Test
    void verifyHold_shouldReturnFalseWhenHoldExpired() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("seat-hold:1:10")).thenReturn(null);

        boolean valid = seatHoldService.verifyHold("abc-123", 1L, 1L, List.of(10L, 11L));

        assertThat(valid).isFalse();
    }

    @Test
    void verifyHold_shouldReturnFalseWhenTokenMismatch() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("seat-hold:1:10")).thenReturn("5:wrong-token");

        boolean valid = seatHoldService.verifyHold("abc-123", 1L, 1L, List.of(10L));

        assertThat(valid).isFalse();
    }

    @Test
    void verifyHold_shouldReturnFalseWhenSecondSeatExpired() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        String token = "abc-123";
        when(valueOperations.get("seat-hold:1:10")).thenReturn("5:" + token);
        when(valueOperations.get("seat-hold:1:11")).thenReturn(null);

        boolean valid = seatHoldService.verifyHold(token, 5L, 1L, List.of(10L, 11L));

        assertThat(valid).isFalse();
    }

    @Test
    void releaseHold_shouldDeleteAllKeys() {
        when(redisTemplate.delete(anyString())).thenReturn(true);

        seatHoldService.releaseHold(1L, List.of(10L, 11L));

        verify(redisTemplate).delete("seat-hold:1:10");
        verify(redisTemplate).delete("seat-hold:1:11");
    }

    @Test
    void isHeld_shouldReturnTrueWhenKeyExists() {
        when(redisTemplate.hasKey("seat-hold:1:10")).thenReturn(true);

        assertThat(seatHoldService.isHeld(1L, 10L)).isTrue();
    }

    @Test
    void isHeld_shouldReturnFalseWhenKeyDoesNotExist() {
        when(redisTemplate.hasKey("seat-hold:1:10")).thenReturn(false);

        assertThat(seatHoldService.isHeld(1L, 10L)).isFalse();
    }

    @Test
    void getHoldUserId_shouldReturnUserIdWhenHoldExists() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("seat-hold:1:10")).thenReturn("5:abc-123");

        Optional<Long> userId = seatHoldService.getHoldUserId(1L, 10L);

        assertThat(userId).isPresent().contains(5L);
    }

    @Test
    void getHoldUserId_shouldReturnEmptyWhenNoHold() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("seat-hold:1:10")).thenReturn(null);

        Optional<Long> userId = seatHoldService.getHoldUserId(1L, 10L);

        assertThat(userId).isEmpty();
    }

    @Test
    void createHold_singleSeat_shouldSucceed() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("seat-hold:2:1"), contains("3:"), eq(Duration.ofMinutes(5)))).thenReturn(true);

        String holdToken = seatHoldService.createHold(2L, List.of(1L), 3L, 5);

        assertThat(holdToken).isNotNull();
        verify(valueOperations).setIfAbsent(eq("seat-hold:2:1"), contains("3:"), eq(Duration.ofMinutes(5)));
    }
}
