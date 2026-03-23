package com.ticketing.hub.booking.event;

import com.ticketing.hub.booking.kafka.BookingEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges Spring application events to Kafka.
 * Methods fire only AFTER the DB transaction commits successfully,
 * preventing ghost events when a transaction rolls back.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingEventBridge {

    private static final String TAG = "[BOOKING][EVENT-BRIDGE]";
    private final BookingEventProducer kafkaProducer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingConfirmed(BookingConfirmedEvent event) {
        log.info("{} TX committed — publishing BookingConfirmedEvent to Kafka, bookingId={}",
                TAG, event.getBookingId());
        kafkaProducer.sendBookingConfirmed(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingCancelled(BookingCancelledEvent event) {
        log.info("{} TX committed — publishing BookingCancelledEvent to Kafka, bookingId={}",
                TAG, event.getBookingId());
        kafkaProducer.sendBookingCancelled(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onBookingFailed(BookingFailedEvent event) {
        log.info("{} TX committed — publishing BookingFailedEvent to Kafka, bookingId={}",
                TAG, event.getBookingId());
        kafkaProducer.sendBookingFailed(event);
    }
}
