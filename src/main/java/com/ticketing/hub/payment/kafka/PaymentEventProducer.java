package com.ticketing.hub.payment.kafka;

import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentEventProducer {

    private static final String TAG = "[PAYMENT][KAFKA][PRODUCER]";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String PAYMENT_COMPLETED_TOPIC = "payment-completed-topic";
    private static final String PAYMENT_FAILED_TOPIC = "payment-failed-topic";

    public void sendPaymentCompleted(PaymentCompletedEvent event) {
        kafkaTemplate.send(PAYMENT_COMPLETED_TOPIC, event.getBookingId().toString(), event);
        log.info(TAG+" Sent PaymentCompletedEvent → bookingId={}",
                event.getBookingId());
    }

    public void sendPaymentFailed(PaymentFailedEvent event) {
        kafkaTemplate.send(PAYMENT_FAILED_TOPIC, event.getBookingId().toString(), event);
        log.info(TAG+" Sent PaymentFailedEvent → bookingId={}",
                event.getBookingId());
    }
}
