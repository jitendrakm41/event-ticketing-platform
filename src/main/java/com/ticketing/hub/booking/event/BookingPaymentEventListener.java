package com.ticketing.hub.booking.event;

import com.ticketing.hub.booking.service.BookingService;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

import static com.ticketing.hub.common.costants.Constants.PAYMENT_COMPLETED_TOPIC;
import static com.ticketing.hub.common.costants.Constants.BOOKING_SERVICE_GROUP;
import static com.ticketing.hub.common.costants.Constants.PAYMENT_FAILED_TOPIC;

/**
 * Listens for payment domain events and handles downstream actions
 * (booking state transitions, notifications) asynchronously.
 * Events are processed AFTER the payment transaction commits.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingPaymentEventListener {

    private static final String TAG = "[BOOKING][EVENT-LISTENER]";

    private final BookingService bookingService;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = PAYMENT_COMPLETED_TOPIC, groupId = BOOKING_SERVICE_GROUP)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {
        log.info("{}[COMPLETED] Received → bookingId={}, txnId={}",
                TAG,
                event.getBookingId(),
                event.getTransactionId()
        );

        try {
            bookingService.confirmBooking(event.getBookingId());
        } catch (Exception e) {
            log.error("{}[COMPLETED][ERROR] Failed → bookingId={}, error={}",
                    TAG,
                    event.getBookingId(),
                    e.getMessage(),
                    e
            );

            throw e;
        }
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = PAYMENT_FAILED_TOPIC, groupId = BOOKING_SERVICE_GROUP)
    public void handlePaymentFailed(PaymentFailedEvent event) {
        log.info("{}[FAILED] Received → bookingId={}, txnId={}",
                TAG,
                event.getBookingId(),
                event.getTransactionId()
        );

        try {
            bookingService.failBooking(event.getBookingId());
        } catch (Exception e) {
            log.error("{}[FAILED][ERROR] Failed → bookingId={}, error={}",
                    TAG,
                    event.getBookingId(),
                    e.getMessage(),
                    e
            );

            throw e;
        }
    }
}
