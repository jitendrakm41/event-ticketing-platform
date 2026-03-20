package com.ticketing.hub.notification.event;

import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private static final String TAG = "[NOTIFICATION][EVENT]";

    private final NotificationService notificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingConfirmed(BookingConfirmedEvent event) {

        log.info("{}[BOOKING_CONFIRMED] Received event → bookingId={}, user={}, event={}",
                TAG,
                event.getBookingId(),
                event.getUserEmail(),
                event.getEventName()
        );

        notificationService.sendBookingConfirmation(
                event.getBookingId(),
                event.getUserEmail(),
                event.getEventName(),
                event.getTotalAmount()
        );

        log.info("{}[BOOKING_CONFIRMED] Notification sent successfully → bookingId={}",
                TAG,
                event.getBookingId()
        );
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingFailed(BookingFailedEvent event) {

        log.info("{}[BOOKING_FAILED] Received event → bookingId={}, user={}",
                TAG,
                event.getBookingId(),
                event.getUserEmail()
        );

        notificationService.sendPaymentFailed(
                event.getBookingId(),
                event.getUserEmail()
        );

        log.info("{}[BOOKING_FAILED] Failure notification sent → bookingId={}",
                TAG,
                event.getBookingId()
        );
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleBookingCancelled(BookingCancelledEvent event) {

        log.info("{}[BOOKING_CANCELLED] Received event → bookingId={}, user={}, event={}",
                TAG,
                event.getBookingId(),
                event.getUserEmail(),
                event.getEventName()
        );

        notificationService.sendBookingCancellation(
                event.getBookingId(),
                event.getUserEmail(),
                event.getEventName()
        );

        log.info("{}[BOOKING_CANCELLED] Cancellation notification sent → bookingId={}",
                TAG,
                event.getBookingId()
        );
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePaymentCompleted(PaymentCompletedEvent event) {

        log.info("{}[PAYMENT_COMPLETED] Received event → bookingId={}, txnId={}",
                TAG,
                event.getBookingId(),
                event.getTransactionId()
        );

        try {
            notificationService.sendPaymentReceipt(
                    event.getBookingId(),
                    event.getTransactionId()
            );

        } catch (Exception e) {

            log.error("{}[PAYMENT_COMPLETED][ERROR] Failed → bookingId={}, error={}",
                    TAG,
                    event.getBookingId(),
                    e.getMessage(),
                    e
            );
        }
    }
}
