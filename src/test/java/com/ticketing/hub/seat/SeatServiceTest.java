package com.ticketing.hub.seat;

import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.service.impl.EventServiceImpl;
import com.ticketing.hub.seat.dto.SeatCreateRequest;
import com.ticketing.hub.seat.dto.SeatHoldRequest;
import com.ticketing.hub.seat.dto.SeatHoldResponse;
import com.ticketing.hub.seat.dto.SeatResponse;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.event.service.impl.PricingTierServiceImpl;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.impl.SeatServiceImpl;
import com.ticketing.hub.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatServiceTest {

    @Mock
    private SeatRepository seatRepository;

    @Mock
    private EventServiceImpl eventService;

    @Mock
    private SeatHoldService seatHoldService;

    @Mock
    private PricingTierServiceImpl pricingTierService;

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private SeatServiceImpl seatService;

    private Event event;
    private PricingTier vipTier;
    private Seat seat;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(seatService, "holdTtlMinutes", 10);

        User organizer = User.builder().id(1L).name("Org").build();
        event = Event.builder().id(1L).name("Concert").status(EventStatus.PUBLISHED)
                .organizer(organizer).build();

        vipTier = PricingTier.builder()
                .id(1L).event(event).name("VIP")
                .basePrice(new BigDecimal("500.00")).build();

        seat = Seat.builder()
                .id(1L).event(event).pricingTier(vipTier).seatRow("1").seatNumber("1")
                .seatType(SeatType.STANDARD).status(SeatStatus.AVAILABLE).build();
    }

    @Test
    void createSeats_shouldCreateSeats() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(pricingTierService.getTierEntity(1L)).thenReturn(vipTier);
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        List<SeatCreateRequest> requests = List.of(
                SeatCreateRequest.builder().tierId(1L).seatRow("1").seatNumber("1")
                        .seatType(SeatType.STANDARD).build()
        );

        List<SeatResponse> responses = seatService.createSeats(1L, requests);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getTierName()).isEqualTo("VIP");
    }

    @Test
    void getAvailableSeats_shouldReturnAvailableSeats() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(any())).thenReturn(null); // cache miss
        when(valueOperations.setIfAbsent(any(), any(), any()))
                .thenReturn(true);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatRepository.findByEventIdAndStatus(1L, SeatStatus.AVAILABLE))
                .thenReturn(List.of(seat));

        List<SeatResponse> responses = seatService.getAvailableSeats(1L);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void holdSeats_shouldHoldAvailableSeats() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatRepository.findByIdInAndEventId(List.of(1L), 1L)).thenReturn(List.of(seat));
        when(seatHoldService.createHold(eq(1L), eq(List.of(1L)), eq(1L), anyInt())).thenReturn("test-token");
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        SeatHoldRequest request = SeatHoldRequest.builder()
                .seatIds(List.of(1L)).userId(1L).build();

        SeatHoldResponse response = seatService.holdSeats(1L, request);

        assertThat(response.getHeldSeatIds()).contains(1L);
        assertThat(response.getHoldToken()).isEqualTo("test-token");
        assertThat(response.getHoldExpiresAt()).isNotNull();
        verify(seatHoldService).createHold(eq(1L), eq(List.of(1L)), eq(1L), anyInt());
    }

    @Test
    void holdSeats_shouldThrowWhenRedisHoldFails() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatRepository.findByIdInAndEventId(List.of(1L), 1L)).thenReturn(List.of(seat));
        when(seatHoldService.createHold(eq(1L), eq(List.of(1L)), eq(1L), anyInt())).thenReturn(null);

        SeatHoldRequest request = SeatHoldRequest.builder()
                .seatIds(List.of(1L)).userId(1L).build();

        assertThatThrownBy(() -> seatService.holdSeats(1L, request))
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("currently being held by another user");
    }

    @Test
    void holdSeats_shouldThrowWhenSeatNotAvailable() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        seat.setStatus(SeatStatus.HELD);
        when(seatRepository.findByIdInAndEventId(List.of(1L), 1L)).thenReturn(List.of(seat));

        SeatHoldRequest request = SeatHoldRequest.builder()
                .seatIds(List.of(1L)).userId(1L).build();

        assertThatThrownBy(() -> seatService.holdSeats(1L, request))
                .isInstanceOf(SeatNotAvailableException.class);
    }

    @Test
    void holdSeats_shouldThrowWhenSeatNotFound() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatRepository.findByIdInAndEventId(List.of(1L, 2L), 1L)).thenReturn(List.of(seat));

        SeatHoldRequest request = SeatHoldRequest.builder()
                .seatIds(List.of(1L, 2L)).userId(1L).build();

        assertThatThrownBy(() -> seatService.holdSeats(1L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void bookSeats_shouldBookHeldSeats() {
        seat.setStatus(SeatStatus.HELD);
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(seat));
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        seatService.bookSeats(List.of(1L));

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.BOOKED);
        verify(seatHoldService).releaseHold(1L, List.of(1L));
    }

    @Test
    void bookSeats_shouldThrowWhenNotHeld() {
        seat.setStatus(SeatStatus.AVAILABLE);
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(seat));

        assertThatThrownBy(() -> seatService.bookSeats(List.of(1L)))
                .isInstanceOf(SeatNotAvailableException.class);
    }

    @Test
    void releaseSeats_shouldReleaseHeldSeats() {
        seat.setStatus(SeatStatus.HELD);
        when(seatRepository.findAllById(List.of(1L))).thenReturn(List.of(seat));
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        seatService.releaseSeats(List.of(1L));

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        verify(seatHoldService).releaseHold(1L, List.of(1L));
    }

    @Test
    void releaseExpiredHolds_shouldReleaseWhenRedisExpired() {
        seat.setStatus(SeatStatus.HELD);
        when(seatRepository.findByStatus(SeatStatus.HELD)).thenReturn(List.of(seat));
        when(seatHoldService.isHeld(1L, 1L)).thenReturn(false);
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        seatService.releaseExpiredHolds();

        assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void releaseExpiredHolds_shouldDoNothingWhenNoExpired() {
        when(seatRepository.findByStatus(SeatStatus.HELD)).thenReturn(Collections.emptyList());

        seatService.releaseExpiredHolds();

        verify(seatRepository, never()).saveAll(anyList());
    }

    @Test
    void getAllSeats_shouldReturnAll() {
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatRepository.findByEventId(1L)).thenReturn(List.of(seat));

        List<SeatResponse> responses = seatService.getAllSeats(1L);

        assertThat(responses).hasSize(1);
    }

    @Test
    void getSeatEntity_shouldReturnSeat() {
        when(seatRepository.findById(1L)).thenReturn(Optional.of(seat));

        Seat result = seatService.getSeatEntity(1L);

        assertThat(result.getId()).isEqualTo(1L);
    }

    @Test
    void getSeatEntity_shouldThrowWhenNotFound() {
        when(seatRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> seatService.getSeatEntity(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
