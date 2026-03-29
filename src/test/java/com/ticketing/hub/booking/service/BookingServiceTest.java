package com.ticketing.hub.booking.service;

import com.ticketing.hub.booking.dto.BookingRequest;
import com.ticketing.hub.booking.dto.BookingResponse;
import com.ticketing.hub.booking.entity.Booking;
import com.ticketing.hub.booking.entity.BookingItem;
import com.ticketing.hub.booking.entity.BookingStatus;
import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import com.ticketing.hub.booking.repository.BookingRepository;
import com.ticketing.hub.booking.service.impl.BookingServiceImpl;
import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.DuplicateBookingException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.repository.EventRepository;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.Offer;
import com.ticketing.hub.promotion.service.impl.OfferServiceImpl;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.dto.SeatValidationProjection;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.repository.SeatRepository;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.user.entity.User;
import com.ticketing.hub.user.entity.UserRole;
import com.ticketing.hub.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private SeatHoldService seatHoldService;
    @Mock private OfferServiceImpl offerService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;
    @Mock private ApplicationEventPublisher applicationEventPublisher;

    @Mock private UserRepository userRepository;
    @Mock private EventRepository eventRepository;
    @Mock private SeatRepository seatRepository;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private User user;
    private Event event;
    private PricingTier vipTier;
    private Seat seat;
    private Booking booking;

    private static final Long USER_ID = 1L;
    private static final Long EVENT_ID = 1L;
    private static final Long SEAT_ID = 1L;
    private static final String HOLD_TOKEN = "hold-token";

    @BeforeEach
    void setUp() {
        user = User.builder().id(USER_ID).name("John").email("john@test.com")
                .passwordHash("pass").role(UserRole.CUSTOMER).build();

        User organizer = User.builder().id(2L).name("Org").build();

        event = Event.builder().id(EVENT_ID).name("Concert")
                .status(EventStatus.PUBLISHED)
                .organizer(organizer).build();

        vipTier = PricingTier.builder()
                .id(1L).event(event).name("VIP")
                .basePrice(new BigDecimal("500.00")).build();

        seat = Seat.builder()
                .id(SEAT_ID)
                .event(event)
                .pricingTier(vipTier)
                .seatRow("1")
                .seatNumber("1")
                .seatType(SeatType.STANDARD)
                .status(SeatStatus.HELD)
                .build();

        BookingItem item = BookingItem.builder()
                .id(1L)
                .seat(seat)
                .event(event)
                .price(new BigDecimal("500.00"))
                .build();

        booking = Booking.builder()
                .id(1L)
                .user(user)
                .event(event)
                .status(BookingStatus.PENDING)
                .totalAmount(new BigDecimal("500.00"))
                .discountAmount(BigDecimal.ZERO)
                .finalAmount(new BigDecimal("500.00"))
                .items(new ArrayList<>(List.of(item)))
                .bookingTime(LocalDateTime.now())
                .build();

        item.setBooking(booking);
    }

    @Test
    @DisplayName("Should create booking successfully with PENDING status")
    void shouldCreateBookingSuccessfully() {
        mockIdempotency(true);
        mockCommonFlow(true);
        mockSeat(new BigDecimal("500.00"), SeatStatus.HELD);
        mockBookingSave();

        BookingResponse response = bookingService.createBooking(request());

        assertThat(response).isNotNull();
        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(response.getTotalAmount()).isEqualByComparingTo("500.00");

        verify(seatHoldService).verifyHold(HOLD_TOKEN, USER_ID, EVENT_ID, List.of(SEAT_ID));
        verify(bookingRepository).saveAndFlush(any());
    }

    @Test
    @DisplayName("Should throw DuplicateBookingException when idempotency fails")
    void shouldThrowDuplicateBookingException_whenIdempotencyFails() {
        mockIdempotency(false);

        when(userRepository.getReferenceById(USER_ID)).thenReturn(user);
        when(eventRepository.getReferenceById(EVENT_ID)).thenReturn(event);

        assertThatThrownBy(() -> bookingService.createBooking(request()))
                .isInstanceOf(DuplicateBookingException.class);

        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Should throw SeatNotAvailableException when hold validation fails")
    void shouldThrowException_whenHoldValidationFails() {
        mockIdempotency(true);
        mockCommonFlow(false);

        assertThatThrownBy(() -> bookingService.createBooking(request()))
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("Hold");

        verify(seatRepository, never()).findSeatsForValidation(any(), any());
    }

    @Test
    @DisplayName("Should throw SeatNotAvailableException when seat is not in HELD state")
    void shouldThrowException_whenSeatNotHeld() {
        mockIdempotency(true);
        mockCommonFlow(true);

        SeatValidationProjection projection = mockSeatStatusOnly(SeatStatus.AVAILABLE);

        when(seatRepository.findSeatsForValidation(List.of(SEAT_ID), EVENT_ID))
                .thenReturn(List.of(projection));

        assertThatThrownBy(() -> bookingService.createBooking(request()))
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("HELD");
    }

    @Test
    @DisplayName("Should apply offer and calculate discounted final amount")
    void shouldApplyOfferSuccessfully() {
        mockIdempotency(true);
        mockCommonFlow(true);
        mockSeat(new BigDecimal("500.00"), SeatStatus.HELD);

        Offer offer = Offer.builder().id(1L).code("SAVE10").build();

        when(offerService.getOfferEntity(1L)).thenReturn(offer);
        when(offerService.validate(any()))
                .thenReturn(OfferValidationResponse.builder()
                        .valid(true)
                        .discountAmount(new BigDecimal("50.00"))
                        .finalAmount(new BigDecimal("450.00"))
                        .build());

        mockBookingSave();

        BookingResponse response = bookingService.createBooking(
                request().toBuilder().offerId(1L).build()
        );

        assertThat(response.getFinalAmount()).isEqualByComparingTo("450.00");

        verify(offerService).applyUsage("SAVE10", USER_ID);
    }

    @Test
    @DisplayName("Should return booking when booking exists")
    void shouldReturnBooking_whenExists() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.getBooking(1L);

        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Should throw ResourceNotFoundException when booking not found")
    void shouldThrowException_whenBookingNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getBooking(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should cancel booking successfully when status is PENDING")
    void shouldCancelBookingSuccessfully() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenReturn(booking);

        bookingService.cancelBooking(1L);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        verify(applicationEventPublisher).publishEvent(any(BookingCancelledEvent.class));
    }

    @Test
    @DisplayName("Should throw exception when cancelling already cancelled booking")
    void shouldThrowException_whenAlreadyCancelled() {
        booking.setStatus(BookingStatus.CANCELLED);

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(1L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Should confirm booking and publish event")
    void shouldConfirmBookingSuccessfully() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenReturn(booking);

        bookingService.confirmBooking(1L);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(bookingRepository).save(booking);
        verify(applicationEventPublisher).publishEvent(any(BookingConfirmedEvent.class));
    }

    @Test
    @DisplayName("Should throw exception when confirming non-pending booking")
    void shouldThrowException_whenConfirmingNonPending() {
        booking.setStatus(BookingStatus.CONFIRMED);

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.confirmBooking(1L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Should mark booking as FAILED and publish event")
    void shouldFailBookingSuccessfully() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any())).thenReturn(booking);

        bookingService.failBooking(1L);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.FAILED);
        verify(applicationEventPublisher).publishEvent(any(BookingFailedEvent.class));
    }

    @Test
    @DisplayName("Should return all bookings for a user")
    void shouldReturnUserBookings() {
        when(bookingRepository.findByUserId(USER_ID)).thenReturn(List.of(booking));

        List<BookingResponse> responses = bookingService.getUserBookings(USER_ID);

        assertThat(responses).hasSize(1);
    }

    private void mockIdempotency(boolean success) {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("PROCESSING"), any(Duration.class)))
                .thenReturn(success);
    }

    private void mockCommonFlow(boolean holdValid) {
        when(userRepository.getReferenceById(USER_ID)).thenReturn(user);
        when(eventRepository.getReferenceById(EVENT_ID)).thenReturn(event);
        when(seatHoldService.verifyHold(HOLD_TOKEN, USER_ID, EVENT_ID, List.of(SEAT_ID)))
                .thenReturn(holdValid);
    }

    private void mockSeat(BigDecimal price, SeatStatus status) {
        SeatValidationProjection projection = mock(SeatValidationProjection.class);
        when(projection.getId()).thenReturn(SEAT_ID);
        when(projection.getPrice()).thenReturn(price);
        when(projection.getStatus()).thenReturn(status);

        when(seatRepository.findSeatsForValidation(List.of(SEAT_ID), EVENT_ID))
                .thenReturn(List.of(projection));

        when(seatRepository.getReferenceById(SEAT_ID)).thenReturn(seat);
    }

    private void mockBookingSave() {
        when(bookingRepository.saveAndFlush(any()))
                .thenAnswer(inv -> {
                    Booking b = inv.getArgument(0);
                    b.setId(1L);
                    return b;
                });
    }

    private BookingRequest request() {
        return BookingRequest.builder()
                .userId(USER_ID)
                .eventId(EVENT_ID)
                .seatIds(List.of(SEAT_ID))
                .holdToken(HOLD_TOKEN)
                .build();
    }

    private SeatValidationProjection mockSeatStatusOnly(SeatStatus status) {
        SeatValidationProjection projection = mock(SeatValidationProjection.class);
        when(projection.getStatus()).thenReturn(status);
        return projection;
    }
}
