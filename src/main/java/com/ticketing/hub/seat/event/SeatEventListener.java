package com.ticketing.hub.seat.event;

import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import com.ticketing.hub.seat.service.SeatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeatEventListener {

    private static final String TAG = "[SEAT][EVENT][BOOKING]";
    private static final String SEAT_SERVICE_GROUP = "seat-service-group";
    private static final String BOOKING_CONFIRM_TOPIC = "booking-confirmed-topic";
    private static final String BOOKING_CANCEL_TOPIC = "booking-cancelled-event";
    private static final String BOOKING_FAILED_TOPIC = "booking-failed-event";
    private final SeatService seatService;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_CONFIRM_TOPIC, groupId = SEAT_SERVICE_GROUP)
    public void handleBookingConfirmed(BookingConfirmedEvent event) {
        log.info("{}[CONFIRMED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );

        seatService.bookSeats(event.getSeatIds());
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_FAILED_TOPIC, groupId = SEAT_SERVICE_GROUP)
    public void handleBookingFailed(BookingFailedEvent event) {
        log.info("{}[FAILED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );
        seatService.releaseSeats(event.getSeatIds());
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_CANCEL_TOPIC, groupId = SEAT_SERVICE_GROUP)
    public void handleBookingCancelled(BookingCancelledEvent event) {
        log.info("{}[CANCELLED] Received → bookingId={}, seats={}",
                TAG,
                event.getBookingId(),
                event.getSeatIds()
        );
        seatService.releaseSeats(event.getSeatIds());
    }
}
