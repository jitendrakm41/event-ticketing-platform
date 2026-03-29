package com.ticketing.hub.booking.kafka;

import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import static com.ticketing.hub.common.costants.Constants.BOOKING_CONFIRM_TOPIC;
import static com.ticketing.hub.common.costants.Constants.BOOKING_CANCEL_TOPIC;
import static com.ticketing.hub.common.costants.Constants.BOOKING_FAILED_TOPIC;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingEventProducer {

    private static final String TAG = "[BOOKING][EVENT][PRODUCER]";
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void sendBookingConfirmed(BookingConfirmedEvent event) {
        kafkaTemplate.send(BOOKING_CONFIRM_TOPIC, event.getBookingId().toString(), event);
        log.info("{}Sent BookingConfirmedEvent for bookingId={}", TAG, event.getBookingId());
    }

    public void sendBookingCancelled(BookingCancelledEvent event) {
        kafkaTemplate.send(BOOKING_CANCEL_TOPIC, event.getBookingId().toString(), event);
        log.info("{}Sent BookingCancelledEvent for bookingId={}", TAG, event.getBookingId());
    }

    public void sendBookingFailed(BookingFailedEvent event) {
        kafkaTemplate.send(BOOKING_FAILED_TOPIC, event.getBookingId().toString(), event);
        log.info("{}Sent BookingFailedEvent for bookingId={}", TAG, event.getBookingId());
    }

}
