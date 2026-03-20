package com.ticketing.hub.booking.event;

import com.ticketing.hub.booking.service.BookingService;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listens for payment domain events and handles downstream actions
 * (booking state transitions, notifications) asynchronously.
 * Events are processed AFTER the payment transaction commits.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class BookingPaymentEventListener {

    private static final String TAG = "[BOOKING][EVENT][PAYMENT]";

    private final BookingService bookingService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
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

            // Future: publish to DLQ / retry mechanism
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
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
        }
    }
}
