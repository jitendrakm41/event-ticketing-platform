package com.ticketing.hub.seat;

import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.entity.*;
import com.ticketing.hub.seat.dto.*;
import com.ticketing.hub.seat.entity.*;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatCacheService;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.impl.SeatServiceImpl;
import com.ticketing.hub.user.entity.User;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatServiceTest {

    private static final Long EVENT_ID = 1L;
    private static final Long USER_ID = 1L;
    private static final Long SEAT_ID = 1L;

    @Mock private SeatRepository seatRepository;
    @Mock private SeatCacheService seatCacheService;
    @Mock private SeatHoldService seatHoldService;

    @InjectMocks private SeatServiceImpl seatService;

    private Event event;
    private PricingTier vipTier;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(seatService, "holdTtlMinutes", 10);

        User organizer = User.builder().id(USER_ID).name("Org").build();

        event = Event.builder()
                .id(EVENT_ID)
                .name("Concert")
                .status(EventStatus.PUBLISHED)
                .organizer(organizer)
                .build();

        vipTier = PricingTier.builder()
                .id(1L)
                .event(event)
                .name("VIP")
                .basePrice(new BigDecimal("500.00"))
                .build();
    }

    // ------------------ Test Data Builders ------------------

    private Seat createSeat(SeatStatus status) {
        return Seat.builder()
                .id(SEAT_ID)
                .event(event)
                .pricingTier(vipTier)
                .seatRow("1")
                .seatNumber("1")
                .seatType(SeatType.STANDARD)
                .status(status)
                .build();
    }

    private SeatHoldRequest createHoldRequest(List<Long> seatIds) {
        return SeatHoldRequest.builder()
                .seatIds(seatIds)
                .userId(USER_ID)
                .build();
    }

    private SeatResponse createSeatResponse() {
        return SeatResponse.builder()
                .id(SEAT_ID)
                .status(SeatStatus.AVAILABLE)
                .build();
    }

    // ------------------ Mock Helpers ------------------

    private void mockSeatFetch(List<Long> seatIds, Seat seat) {
        when(seatRepository.findByIdInAndEventId(seatIds, EVENT_ID))
                .thenReturn(List.of(seat));
    }

    private void mockSeatSave(Seat seat) {
        when(seatRepository.saveAll(anyList()))
                .thenReturn(List.of(seat));
    }

    // ------------------ Tests ------------------

    @Test
    @DisplayName("Should return available seats when cache miss occurs")
    void shouldReturnAvailableSeats_whenCacheMissOccurs() {

        String cacheKey = "seat-avail:" + EVENT_ID;

        when(seatCacheService.readFromCache(cacheKey)).thenReturn(null);
        when(seatCacheService.loadSeatsWithLock(cacheKey, EVENT_ID))
                .thenReturn(List.of(createSeatResponse()));

        List<SeatResponse> result = seatService.getAvailableSeats(EVENT_ID);

        assertThat(result)
                .as("Should return available seats from cache service")
                .hasSize(1)
                .extracting(SeatResponse::getStatus)
                .containsExactly(SeatStatus.AVAILABLE);
    }

    @Test
    @DisplayName("Should hold seats successfully when seats are available")
    void shouldHoldSeatsSuccessfully_whenSeatsAreAvailable() {

        List<Long> seatIds = List.of(SEAT_ID);
        Seat seat = createSeat(SeatStatus.AVAILABLE);

        mockSeatFetch(seatIds, seat);
        mockSeatSave(seat);

        when(seatHoldService.createHold(EVENT_ID, seatIds, USER_ID, 10))
                .thenReturn("test-token");

        SeatHoldRequest request = createHoldRequest(seatIds);

        SeatHoldResponse response = seatService.holdSeats(EVENT_ID, request);

        assertThat(response.getHeldSeatIds())
                .as("Held seat IDs should match requested IDs")
                .containsExactly(SEAT_ID);

        assertThat(response.getHoldToken())
                .as("Hold token should be generated")
                .isEqualTo("test-token");

        assertThat(response.getHoldExpiresAt())
                .as("Hold expiry time should be set")
                .isNotNull();
    }

    @Test
    @DisplayName("Should throw exception when Redis hold creation fails")
    void shouldThrowException_whenRedisHoldFails() {

        List<Long> seatIds = List.of(SEAT_ID);
        Seat seat = createSeat(SeatStatus.AVAILABLE);

        mockSeatFetch(seatIds, seat);

        when(seatHoldService.createHold(anyLong(), anyList(), anyLong(), anyInt()))
                .thenReturn(null);

        SeatHoldRequest request = createHoldRequest(seatIds);

        assertThatThrownBy(() -> seatService.holdSeats(EVENT_ID, request))
                .as("Should fail when Redis cannot create hold")
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("held by another user");
    }

    @Test
    @DisplayName("Should throw exception when seat is already held")
    void shouldThrowException_whenSeatAlreadyHeld() {

        Seat seat = createSeat(SeatStatus.HELD);
        List<Long> seatIds = List.of(SEAT_ID);

        mockSeatFetch(seatIds, seat);

        SeatHoldRequest request = createHoldRequest(seatIds);

        assertThatThrownBy(() -> seatService.holdSeats(EVENT_ID, request))
                .as("Should not allow holding already held seat")
                .isInstanceOf(SeatNotAvailableException.class);
    }

    @Test
    @DisplayName("Should throw exception when some seats are not found")
    void shouldThrowException_whenSeatsNotFound() {

        List<Long> seatIds = List.of(1L, 2L);
        Seat seat = createSeat(SeatStatus.AVAILABLE);

        when(seatRepository.findByIdInAndEventId(seatIds, EVENT_ID))
                .thenReturn(List.of(seat));

        SeatHoldRequest request = createHoldRequest(seatIds);

        assertThatThrownBy(() -> seatService.holdSeats(EVENT_ID, request))
                .as("Should fail when some requested seats are not found")
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should book seats when seats are held")
    void shouldBookSeatsSuccessfully() {

        Seat seat = createSeat(SeatStatus.HELD);

        when(seatRepository.findAllById(List.of(SEAT_ID))).thenReturn(List.of(seat));
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        seatService.bookSeats(List.of(SEAT_ID));

        assertThat(seat.getStatus())
                .as("Seat status should be BOOKED after booking")
                .isEqualTo(SeatStatus.BOOKED);

        verify(seatHoldService).releaseHold(EVENT_ID, List.of(SEAT_ID));
    }

    @Test
    @DisplayName("Should throw exception when booking seat not held")
    void shouldThrowException_whenBookingNotHeldSeat() {

        Seat seat = createSeat(SeatStatus.AVAILABLE);

        when(seatRepository.findAllById(List.of(SEAT_ID))).thenReturn(List.of(seat));

        assertThatThrownBy(() -> seatService.bookSeats(List.of(SEAT_ID)))
                .as("Should not allow booking of non-held seat")
                .isInstanceOf(SeatNotAvailableException.class);
    }

    @Test
    @DisplayName("Should release expired held seats")
    void shouldReleaseExpiredHolds() {

        Seat seat = createSeat(SeatStatus.HELD);

        when(seatRepository.findByStatus(SeatStatus.HELD)).thenReturn(List.of(seat));
        when(seatHoldService.isHeld(EVENT_ID, SEAT_ID)).thenReturn(false);
        when(seatRepository.saveAll(anyList())).thenReturn(List.of(seat));

        seatService.releaseExpiredHolds();

        assertThat(seat.getStatus())
                .as("Expired held seat should be marked as AVAILABLE")
                .isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    @DisplayName("Should return all seats for an event")
    void shouldReturnAllSeats() {

        Seat seat = createSeat(SeatStatus.AVAILABLE);

        when(seatRepository.findByEventId(EVENT_ID)).thenReturn(List.of(seat));
        when(seatCacheService.toResponse(any()))
                .thenReturn(createSeatResponse());

        List<SeatResponse> result = seatService.getAllSeats(EVENT_ID);

        assertThat(result)
                .as("Should return all seats for given event")
                .hasSize(1)
                .extracting(SeatResponse::getId)
                .containsExactly(SEAT_ID);
    }

    @Test
    @DisplayName("Should return seat entity when seat exists")
    void shouldReturnSeatEntity() {

        Seat seat = createSeat(SeatStatus.AVAILABLE);

        when(seatRepository.findById(SEAT_ID)).thenReturn(Optional.of(seat));

        Seat result = seatService.getSeatEntity(SEAT_ID);

        assertThat(result.getId())
                .as("Returned seat ID should match requested ID")
                .isEqualTo(SEAT_ID);
    }

    @Test
    @DisplayName("Should throw exception when seat not found")
    void shouldThrowException_whenSeatNotFound() {

        when(seatRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> seatService.getSeatEntity(99L))
                .as("Should throw exception when seat is not found")
                .isInstanceOf(ResourceNotFoundException.class);
    }
}