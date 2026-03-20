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
import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.DuplicateBookingException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.common.exception.SeatNotAvailableException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.event.entity.EventStatus;
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.DiscountType;
import com.ticketing.hub.promotion.entity.Offer;
import com.ticketing.hub.promotion.service.OfferService;
import com.ticketing.hub.event.entity.PricingTier;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.entity.SeatType;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.SeatService;
import com.ticketing.hub.user.entity.User;
import com.ticketing.hub.user.entity.UserRole;
import com.ticketing.hub.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
    @Mock private UserService userService;
    @Mock private EventService eventService;
    @Mock private SeatService seatService;
    @Mock private SeatHoldService seatHoldService;
    @Mock private OfferService offerService;
    @Mock private RedisTemplate<String, String> redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private BookingService bookingService;

    private User user;
    private Event event;
    private PricingTier vipTier;
    private Seat seat;
    private Booking booking;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).name("John").email("john@test.com")
                .passwordHash("pass").role(UserRole.CUSTOMER).build();

        User organizer = User.builder().id(2L).name("Org").build();
        event = Event.builder().id(1L).name("Concert").status(EventStatus.PUBLISHED)
                .organizer(organizer).build();

        vipTier = PricingTier.builder()
                .id(1L).event(event).name("VIP")
                .basePrice(new BigDecimal("500.00")).build();

        seat = Seat.builder().id(1L).event(event).pricingTier(vipTier).seatRow("1").seatNumber("1")
                .seatType(SeatType.STANDARD).status(SeatStatus.HELD).build();

        BookingItem item = BookingItem.builder().id(1L).seat(seat).event(event)
                .price(new BigDecimal("500.00")).build();
        booking = Booking.builder()
                .id(1L).user(user).event(event).status(BookingStatus.PENDING)
                .totalAmount(new BigDecimal("500.00")).discountAmount(BigDecimal.ZERO)
                .finalAmount(new BigDecimal("500.00"))
                .items(new ArrayList<>(List.of(item))).bookingTime(LocalDateTime.now()).build();
        item.setBooking(booking);
    }

    private void mockIdempotencySuccess() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("PROCESSING"), any(Duration.class))).thenReturn(true);
    }

    @Test
    void createBooking_shouldCreatePendingBooking() {
        mockIdempotencySuccess();
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatHoldService.verifyHold("hold-token", 1L,1L, List.of(1L))).thenReturn(true);
        when(seatService.getSeatEntity(1L)).thenReturn(seat);
        when(bookingRepository.saveAndFlush(any(Booking.class)))
                .thenAnswer(invocation -> {
                    Booking b = invocation.getArgument(0);
                    b.setId(1L);
                    return b;
                });

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("hold-token").build();

        BookingResponse response = bookingService.createBooking(request);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(response.getTotalAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
        verify(seatHoldService).verifyHold("hold-token", 1L, 1L, List.of(1L));
    }

    @Test
    void createBooking_shouldThrowWhenHoldExpired() {
        mockIdempotencySuccess();
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatHoldService.verifyHold("expired-token", 1L, 1L, List.of(1L))).thenReturn(false);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("expired-token").build();

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("Hold has expired");
    }

    @Test
    void createBooking_shouldThrowWhenDuplicateBooking() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("PROCESSING"), any(Duration.class))).thenReturn(false);
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("dup-token").build();

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(DuplicateBookingException.class);
    }

    @Test
    void createBooking_shouldThrowWhenSeatNotHeld() {
        mockIdempotencySuccess();
        seat.setStatus(SeatStatus.AVAILABLE);
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatHoldService.verifyHold("hold-token", 1L, 1L, List.of(1L))).thenReturn(true);
        when(seatService.getSeatEntity(1L)).thenReturn(seat);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("hold-token").build();

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(SeatNotAvailableException.class);
    }

    @Test
    void createBooking_shouldApplyOffer() {
        mockIdempotencySuccess();
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatHoldService.verifyHold("hold-token", 1L, 1L, List.of(1L))).thenReturn(true);
        when(seatService.getSeatEntity(1L)).thenReturn(seat);

        Offer offer = Offer.builder().id(1L).code("SAVE10")
                .discountType(DiscountType.PERCENTAGE).discountValue(new BigDecimal("10.00"))
                .event(event).maxUsage(100).currentUsage(0).build();
        when(offerService.getOfferEntity(1L)).thenReturn(offer);

        OfferValidationResponse offerResp = OfferValidationResponse.builder()
                .valid(true).discountAmount(new BigDecimal("50.00"))
                .finalAmount(new BigDecimal("450.00")).build();
        when(offerService.validate(any())).thenReturn(offerResp);
        doNothing().when(offerService).applyUsage(any(), any());

        Booking savedBooking = Booking.builder()
                .id(1L).user(user).event(event).status(BookingStatus.PENDING)
                .totalAmount(new BigDecimal("500.00")).discountAmount(new BigDecimal("50.00"))
                .finalAmount(new BigDecimal("450.00")).offer(offer)
                .items(new ArrayList<>(List.of(BookingItem.builder().id(1L).seat(seat).event(event)
                        .price(new BigDecimal("500.00")).build())))
                .bookingTime(LocalDateTime.now()).build();
        when(bookingRepository.saveAndFlush(any(Booking.class)))
                .thenReturn(savedBooking);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("hold-token").offerId(1L).build();

        BookingResponse response = bookingService.createBooking(request);

        assertThat(response.getTotalAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
        assertThat(response.getFinalAmount()).isEqualByComparingTo(new BigDecimal("450.00"));
        verify(offerService).applyUsage("SAVE10", 1L);
    }

    @Test
    void getBooking_shouldReturnBooking() {
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        BookingResponse response = bookingService.getBooking(1L);

        assertThat(response.getId()).isEqualTo(1L);
    }

    @Test
    void getBooking_shouldThrowWhenNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getBooking(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cancelBooking_shouldCancelPendingBooking() {

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);

        bookingService.cancelBooking(1L);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(captor.capture());

        BookingCancelledEvent event = (BookingCancelledEvent) captor.getValue();

        assertThat(event.getBookingId()).isEqualTo(1L);
    }

    @Test
    void cancelBooking_shouldThrowForAlreadyCancelled() {
        booking.setStatus(BookingStatus.CANCELLED);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancelBooking(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already cancelled");
    }

    @Test
    void confirmBooking_shouldPublishCorrectEvent() {

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);

        bookingService.confirmBooking(1L);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(captor.capture());

        BookingConfirmedEvent event = (BookingConfirmedEvent) captor.getValue();

        assertThat(event.getBookingId()).isEqualTo(1L);
        assertThat(event.getSeatIds()).hasSize(booking.getItems().size());
        assertThat(event.getUserEmail()).isEqualTo(booking.getUser().getEmail());
    }

    @Test
    void confirmBooking_shouldThrowForNonPendingBooking() {
        booking.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.confirmBooking(1L))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void failBooking_shouldPublishEvent() {

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);

        bookingService.failBooking(1L);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.FAILED);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);

        verify(eventPublisher).publishEvent(captor.capture());

        BookingFailedEvent event = (BookingFailedEvent) captor.getValue();

        assertThat(event.getBookingId()).isEqualTo(1L);
        assertThat(event.getUserEmail()).isEqualTo(booking.getUser().getEmail());
    }

    @Test
    void getUserBookings_shouldReturnBookings() {
        when(bookingRepository.findByUserId(1L)).thenReturn(List.of(booking));

        List<BookingResponse> responses = bookingService.getUserBookings(1L);

        assertThat(responses).hasSize(1);
    }

    @Test
    void createBooking_shouldThrowWhenSeatBelongsToDifferentEvent() {
        mockIdempotencySuccess();
        Event otherEvent = Event.builder().id(2L).name("Other").organizer(User.builder().id(2L).name("O").build()).build();
        PricingTier regularTier = PricingTier.builder()
                .id(2L).event(otherEvent).name("Regular")
                .basePrice(new BigDecimal("100.00")).build();
        Seat wrongSeat = Seat.builder().id(2L).event(otherEvent).pricingTier(regularTier).seatRow("1").seatNumber("1")
                .seatType(SeatType.STANDARD).status(SeatStatus.HELD).build();

        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);
        when(seatHoldService.verifyHold("hold-token", 1L, 1L, List.of(2L))).thenReturn(true);
        when(seatService.getSeatEntity(2L)).thenReturn(wrongSeat);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(2L)).holdToken("hold-token").build();

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not belong to event");
    }

    @Test
    void createBooking_shouldThrowWhenHoldValidationFails() {
        mockIdempotencySuccess();
        when(userService.getUserEntity(1L)).thenReturn(user);
        when(eventService.getEventEntity(1L)).thenReturn(event);

        // Ownership + token validation handled here
        when(seatHoldService.verifyHold("hold-token", 1L, 1L, List.of(1L)))
                .thenReturn(false);

        BookingRequest request = BookingRequest.builder()
                .userId(1L).eventId(1L).seatIds(List.of(1L)).holdToken("hold-token").build();

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(SeatNotAvailableException.class)
                .hasMessageContaining("Hold");
    }
}
