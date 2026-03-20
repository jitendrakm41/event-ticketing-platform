package com.ticketing.hub.booking.service;

import com.ticketing.hub.booking.dto.BookingItemResponse;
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
import com.ticketing.hub.event.service.EventService;
import com.ticketing.hub.notification.service.NotificationService;
import com.ticketing.hub.promotion.dto.OfferValidationRequest;
import com.ticketing.hub.promotion.dto.OfferValidationResponse;
import com.ticketing.hub.promotion.entity.Offer;
import com.ticketing.hub.promotion.service.OfferService;
import com.ticketing.hub.seat.entity.Seat;
import com.ticketing.hub.seat.entity.SeatStatus;
import com.ticketing.hub.seat.service.SeatHoldService;
import com.ticketing.hub.seat.service.SeatService;
import com.ticketing.hub.user.entity.User;
import com.ticketing.hub.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private static final String IDEMPOTENCY_PREFIX = "booking-idem:";
    private static final int IDEMPOTENCY_TTL_MINUTES = 30;

    private final BookingRepository bookingRepository;
    private final UserService userService;
    private final EventService eventService;
    private final SeatService seatService;
    private final SeatHoldService seatHoldService;
    private final OfferService offerService;
    private final NotificationService notificationService;
    private final RedisTemplate<String, String> redisTemplate;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public BookingResponse createBooking(BookingRequest request) {
        User user = userService.getUserEntity(request.getUserId());
        Event event = eventService.getEventEntity(request.getEventId());

        // Idempotency check — prevent duplicate booking submissions
        String idempotencyKey = IDEMPOTENCY_PREFIX + request.getHoldToken();
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(
                idempotencyKey, "PROCESSING", Duration.ofMinutes(IDEMPOTENCY_TTL_MINUTES));
        if (!Boolean.TRUE.equals(isNew)) {
            throw new DuplicateBookingException(
                    "A booking with this hold token is already being processed or has been completed.");
        }

        try {
            return doCreateBooking(request, user, event, idempotencyKey);
        } catch (Exception ex) {
            // Clean up idempotency key on ANY failure so the user can retry
            redisTemplate.delete(idempotencyKey);
            throw ex;
        }
    }

    private BookingResponse doCreateBooking(BookingRequest request, User user, Event event, String idempotencyKey) {
        // Step 1: Validate Hold : Verify hold is still valid in Redis
        boolean holdValid = seatHoldService.verifyHold(request.getHoldToken(), request.getUserId(), event.getId(), request.getSeatIds());
        if (!holdValid) {
            throw new SeatNotAvailableException(
                    "Hold has expired or is invalid. Please hold the seats again before booking.");
        }

        // Step 2: Validate Ownership : Verify seat ownership — holdToken must belong to the requesting user
        /*for (Long seatId : request.getSeatIds()) {
            seatHoldService.getHoldUserId(event.getId(), seatId).ifPresent(holdUserId -> {
                if (!holdUserId.equals(request.getUserId())) {
                    throw new BadRequestException(
                            "Seat " + seatId + " is held by a different user. You cannot book seats held by someone else.");
                }
            });
        }*/

        // Step 3: Validate DB State: Validate all seats are in HELD state in DB
        List<Seat> seats = request.getSeatIds().stream()
                .map(seatService::getSeatEntity)
                .collect(Collectors.toList());

        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.HELD) {
                throw new SeatNotAvailableException(
                        "Seat " + seat.getId() + " must be in HELD state to create a booking. Current: " + seat.getStatus());
            }
            if (!seat.getEvent().getId().equals(event.getId())) {
                throw new BadRequestException("Seat " + seat.getId() + " does not belong to event " + event.getId());
            }
        }

        // Step 4: Prevent Double Booking: Check no active booking already contains these seats
        /*List<Long> alreadyBookedSeatIds = bookingRepository.findActiveBookingSeatIds(
                request.getSeatIds(), List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED));
        if (!alreadyBookedSeatIds.isEmpty()) {
            throw new SeatNotAvailableException(
                    "Seats " + alreadyBookedSeatIds + " are already in an active booking.");
        }*/

        // Calculate total (price is from pricing tier)
        BigDecimal totalAmount = seats.stream()
                .map(s -> s.getPricingTier().getBasePrice())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal finalAmount = totalAmount;

        BigDecimal discountAmount = BigDecimal.ZERO;
        Long offerId = request.getOfferId();
        Offer offer = null;

        // Apply offer if provided (treat 0 as no offer)
        if (offerId != null && offerId > 0) {
            offer = offerService.getOfferEntity(offerId);
            OfferValidationResponse offerResult = offerService.validate(
                    OfferValidationRequest.builder()
                            .code(offer.getCode())
                            .eventId(event.getId())
                            .originalAmount(totalAmount)
                            .build());
            if (offerResult.isValid()) {
                discountAmount = offerResult.getDiscountAmount();
                finalAmount = offerResult.getFinalAmount();
                offerService.applyUsage(offer.getCode(), event.getId());
            }
        }

        // Create booking
        Booking booking = Booking.builder()
                .user(user)
                .event(event)
                .offer(offer)
                .status(BookingStatus.PENDING)
                .totalAmount(totalAmount)
                .discountAmount(discountAmount)
                .finalAmount(finalAmount)
                .idempotencyKey(request.getHoldToken())
                .build();

        // Add booking items
        List<BookingItem> items = seats.stream()
                .map(seat -> BookingItem.builder()
                        .booking(booking)
                        .event(event)
                        .seat(seat)
                        .price(seat.getPricingTier().getBasePrice())
                        .build())
                .collect(Collectors.toList());
        booking.setItems(items);

        try {
            Booking saved = bookingRepository.saveAndFlush(booking);
            log.info("Booking created: id={}, status=PENDING, userId={}, eventId={}",
                    saved.getId(), user.getId(), event.getId());
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Optional: check if it's specifically constraint violation

            log.warn("Seat already booked conflict for eventId={}, seats={}",
                    event.getId(), request.getSeatIds(), ex);

            throw new SeatNotAvailableException(
                    "One or more selected seats are already booked. Please try different seats.");
        }
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(Long id) {
        Booking booking = getBookingEntity(id);
        return toResponse(booking);
    }

    @Transactional
    public BookingResponse cancelBooking(Long id) {
        Booking booking = getBookingEntity(id);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BadRequestException("Booking is already cancelled");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        Booking saved = bookingRepository.save(booking);

        List<Long> seatIds = booking.getItems().stream()
                .map(item -> item.getSeat().getId())
                .collect(Collectors.toList());

        // Publish event
        eventPublisher.publishEvent(
                new BookingCancelledEvent(
                        saved.getId(),
                        seatIds,
                        saved.getUser().getEmail(),
                        saved.getEvent().getName()
                )
        );

        log.info("Booking cancelled: id={}", id);
        return toResponse(saved);
    }

    @Transactional
    public void confirmBooking(Long id) {
        Booking booking = getBookingEntity(id);
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BadRequestException("Only PENDING bookings can be confirmed");
        }

        booking.setStatus(BookingStatus.CONFIRMED);
        bookingRepository.save(booking);

        // Book the seats
        List<Long> seatIds = booking.getItems().stream()
                .map(item -> item.getSeat().getId())
                .collect(Collectors.toList());

        eventPublisher.publishEvent(
                new BookingConfirmedEvent(
                        booking.getId(),
                        seatIds,
                        booking.getUser().getEmail(),
                        booking.getEvent().getName(),
                        booking.getTotalAmount()
                )
        );

        log.info("Booking confirmed: id={}", id);
    }

    @Transactional
    public void failBooking(Long id) {
        Booking booking = getBookingEntity(id);

        booking.setStatus(BookingStatus.FAILED);
        bookingRepository.save(booking);

        // Release held seats
        List<Long> seatIds = booking.getItems().stream()
                .map(item -> item.getSeat().getId())
                .collect(Collectors.toList());


        eventPublisher.publishEvent(
                new BookingFailedEvent(
                        booking.getId(),
                        seatIds,
                        booking.getUser().getEmail(),
                        booking.getEvent().getName()
                )
        );

        log.info("Booking failed: id={}", id);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getUserBookings(Long userId) {
        return bookingRepository.findByUserId(userId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public Booking getBookingEntity(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
    }

    private BookingResponse toResponse(Booking booking) {
        List<BookingItemResponse> itemResponses = booking.getItems().stream()
                .map(item -> {
                    var seat = item.getSeat();
                    var tier = seat.getPricingTier();
                    return BookingItemResponse.builder()
                            .seatId(seat.getId())
                            .tierName(tier.getName())
                            .seatRow(seat.getSeatRow())
                            .seatNumber(seat.getSeatNumber())
                            .seatType(seat.getSeatType())
                            .price(item.getPrice())
                            .build();
                })
                .collect(Collectors.toList());

        return BookingResponse.builder()
                .id(booking.getId())
                .userId(booking.getUser().getId())
                .userName(booking.getUser().getName())
                .eventId(booking.getEvent().getId())
                .eventName(booking.getEvent().getName())
                .status(booking.getStatus())
                .totalAmount(booking.getTotalAmount())
                .discountAmount(booking.getDiscountAmount())
                .finalAmount(booking.getFinalAmount())
                .offerId(booking.getOffer() != null ? booking.getOffer().getId() : null)
                .items(itemResponses)
                .bookingTime(booking.getBookingTime())
                .build();
    }
}
