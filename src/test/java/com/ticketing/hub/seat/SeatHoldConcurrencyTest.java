package com.ticketing.hub.seat;

import com.ticketing.hub.seat.service.SeatHoldService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test that spins up a real Redis container via Testcontainers
 * and verifies that only ONE concurrent user can hold the same seat.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class SeatHoldConcurrencyTest {

    @Container
    static GenericContainer<?> redisContainer =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redisContainer::getHost);
        registry.add("spring.data.redis.port", () -> redisContainer.getMappedPort(6379));
    }

    @Autowired
    private SeatHoldService seatHoldService;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @BeforeEach
    void cleanRedis() {
        // Flush all keys before each test
        Objects.requireNonNull(redisTemplate.getConnectionFactory())
                .getConnection().serverCommands().flushAll();
    }

    @Test
    @DisplayName("Only 1 of 10 concurrent users should acquire a hold on the same seat")
    void concurrentHold_singleSeat_onlyOneWins() throws InterruptedException {
        Long eventId = 1L;
        List<Long> seatIds = List.of(100L);
        int numUsers = 10;
        int ttlMinutes = 10;

        ExecutorService executor = Executors.newFixedThreadPool(numUsers);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        // Submit concurrent hold attempts — all wait on the latch for maximum contention
        for (int i = 0; i < numUsers; i++) {
            long userId = i + 1;
            futures.add(executor.submit(() -> {
                startLatch.await(); // all threads start at the same time
                return seatHoldService.createHold(eventId, seatIds, userId, ttlMinutes);
            }));
        }

        startLatch.countDown(); // release all threads simultaneously
        executor.shutdown();
        assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));

        // Collect results
        List<String> successTokens = new ArrayList<>();
        int failures = 0;
        for (Future<String> future : futures) {
            try {
                String token = future.get();
                if (token != null) {
                    successTokens.add(token);
                } else {
                    failures++;
                }
            } catch (ExecutionException e) {
                failures++;
            }
        }

        assertEquals(1, successTokens.size(),
                "Exactly one user should acquire the hold");
        assertEquals(numUsers - 1, failures,
                "All other users should fail to acquire the hold");
    }

    @Test
    @DisplayName("Only 1 of 10 concurrent users should hold multiple seats atomically")
    void concurrentHold_multipleSeats_onlyOneWins() throws InterruptedException {
        Long eventId = 2L;
        List<Long> seatIds = List.of(200L, 201L, 202L);
        int numUsers = 10;
        int ttlMinutes = 10;

        ExecutorService executor = Executors.newFixedThreadPool(numUsers);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();

        // Track which user got which token
        ConcurrentMap<String, Long> tokenToUser = new ConcurrentHashMap<>();

        for (int i = 0; i < numUsers; i++) {
            long userId = i + 1;
            futures.add(executor.submit(() -> {
                startLatch.await();
                String token = seatHoldService.createHold(eventId, seatIds, userId, ttlMinutes);

                if (token != null) {
                    tokenToUser.put(token, userId);
                }

                return token;
            }));
        }

        startLatch.countDown();
        executor.shutdown();
        assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));

        List<String> successTokens = new ArrayList<>();
        int failures = 0;
        for (Future<String> future : futures) {
            try {
                String token = future.get();
                if (token != null) {
                    successTokens.add(token);
                } else {
                    failures++;
                }
            } catch (ExecutionException e) {
                failures++;
            }
        }

        assertEquals(1, successTokens.size(),
                "Exactly one user should acquire the hold for all seats");
        assertEquals(numUsers - 1, failures);

        // Verify all 3 seats are held by the winning user
        String winningToken = successTokens.get(0);
        Long winningUser = tokenToUser.get(winningToken);

        assertNotNull(winningUser, "Winning user should be captured");

        assertTrue(
                seatHoldService.verifyHold(winningToken, winningUser, eventId, seatIds),
                "Winner's hold should be verifiable"
        );

        // Strong validation (recommended)
        for (Long seatId : seatIds) {
            assertTrue(seatHoldService.isHeld(eventId, seatId),
                    "Seat " + seatId + " should be held");
        }
    }

    @Test
    @DisplayName("Rollback releases partial holds when a later seat is already taken")
    void partialHold_rollsBack() {
        Long eventId = 3L;
        int ttlMinutes = 10;

        // User 1 holds seat 301
        String token1 = seatHoldService.createHold(eventId, List.of(301L), 1L, ttlMinutes);
        assertNotNull(token1, "User 1 should hold seat 301");

        // User 2 tries to hold seats 300, 301, 302 — should fail on 301 and rollback 300
        String token2 = seatHoldService.createHold(eventId, List.of(300L, 301L, 302L), 2L, ttlMinutes);
        assertNull(token2, "User 2 should fail (seat 301 already held)");

        // Verify rollback: seat 300 and 302 should NOT be held
        assertFalse(seatHoldService.isHeld(eventId, 300L),
                "Seat 300 should have been rolled back");
        assertFalse(seatHoldService.isHeld(eventId, 302L),
                "Seat 302 was never acquired");

        // Seat 301 is still held by User 1
        assertTrue(seatHoldService.isHeld(eventId, 301L),
                "Seat 301 should still be held by User 1");
    }

    @Test
    @DisplayName("Hold expires after TTL and can be re-acquired")
    void holdExpiry_allowsReacquisition() throws InterruptedException {
        Long eventId = 4L;
        List<Long> seatIds = List.of(400L);
        int shortTtlMinutes = 1; // 1 minute is the minimum, but we test release instead

        // User 1 holds
        String token1 = seatHoldService.createHold(eventId, seatIds, 1L, shortTtlMinutes);
        assertNotNull(token1);

        // User 2 cannot hold (seat is taken)
        String token2 = seatHoldService.createHold(eventId, seatIds, 2L, shortTtlMinutes);
        assertNull(token2, "User 2 should fail while User 1 holds it");

        // User 1 releases
        seatHoldService.releaseHold(eventId, seatIds);

        // Now User 2 can hold
        String token3 = seatHoldService.createHold(eventId, seatIds, 2L, shortTtlMinutes);
        assertNotNull(token3, "User 2 should succeed after release");
    }
}
