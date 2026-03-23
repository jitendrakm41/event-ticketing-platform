package com.ticketing.hub.payment.event;

import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import com.ticketing.hub.payment.kafka.PaymentEventProducer;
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
public class PaymentEventBridge {

    private static final String TAG = "[PAYMENT][EVENT-BRIDGE]";
    private final PaymentEventProducer kafkaProducer;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("{} TX committed — publishing PaymentCompletedEvent to Kafka, bookingId={}",
                TAG, event.getBookingId());
        kafkaProducer.sendPaymentCompleted(event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPaymentFailed(PaymentFailedEvent event) {
        log.info("{} TX committed — publishing PaymentFailedEvent to Kafka, bookingId={}",
                TAG, event.getBookingId());
        kafkaProducer.sendPaymentFailed(event);
    }
}
