package com.ticketing.hub.notification.event;

import com.ticketing.hub.booking.event.BookingCancelledEvent;
import com.ticketing.hub.booking.event.BookingConfirmedEvent;
import com.ticketing.hub.booking.event.BookingFailedEvent;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

import static com.ticketing.hub.common.costants.Constants.BOOKING_CONFIRM_TOPIC;
import static com.ticketing.hub.common.costants.Constants.BOOKING_FAILED_TOPIC;
import static com.ticketing.hub.common.costants.Constants.BOOKING_CANCEL_TOPIC;
import static com.ticketing.hub.common.costants.Constants.PAYMENT_COMPLETED_TOPIC;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private static final String TAG = "[NOTIFICATION][EVENT-LISTENER]";
    private static final String NOTIFICATION_SERVICE_GROUP = "notification-service-group";

    private final NotificationService notificationService;

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_CONFIRM_TOPIC, groupId = NOTIFICATION_SERVICE_GROUP)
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

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_FAILED_TOPIC, groupId = NOTIFICATION_SERVICE_GROUP)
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

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = BOOKING_CANCEL_TOPIC, groupId = NOTIFICATION_SERVICE_GROUP)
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

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 2000),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(topics = PAYMENT_COMPLETED_TOPIC, groupId = NOTIFICATION_SERVICE_GROUP)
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
