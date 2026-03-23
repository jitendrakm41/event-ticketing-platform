package com.ticketing.hub.payment.service.impl;

import com.ticketing.hub.booking.entity.Booking;
import com.ticketing.hub.booking.entity.BookingStatus;
import com.ticketing.hub.booking.service.BookingService;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.payment.dto.PaymentRequest;
import com.ticketing.hub.payment.dto.PaymentResponse;
import com.ticketing.hub.payment.entity.Payment;
import com.ticketing.hub.payment.entity.PaymentStatus;
import com.ticketing.hub.payment.repository.PaymentRepository;
import com.ticketing.hub.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {
    private static final String TAG = "[PAYMENT][SERVICE]";
    private final PaymentRepository paymentRepository;
    private final BookingService bookingService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public PaymentResponse initiatePayment(Long bookingId, PaymentRequest request) {
        Booking booking = bookingService.getBookingEntity(bookingId);

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BadRequestException("Payment can only be initiated for PENDING bookings. Current: " + booking.getStatus());
        }

        // Simulate payment gateway
        String transactionId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        boolean paymentSuccess = simulatePaymentGateway(request.getPaymentMethod());

        Payment payment = Payment.builder()
                .booking(booking)
                .user(booking.getUser())
                .amount(booking.getFinalAmount())
                .paymentMethod(request.getPaymentMethod())
                .stripePaymentId(transactionId)
                .status(paymentSuccess ? PaymentStatus.SUCCESS : PaymentStatus.FAILED)
                .build();

        Payment saved = paymentRepository.save(payment);

        // Publish Spring event — Kafka send happens AFTER_COMMIT via PaymentEventBridge
        if (paymentSuccess) {
            eventPublisher.publishEvent(PaymentCompletedEvent.builder()
                    .bookingId(bookingId)
                    .paymentId(saved.getId())
                    .transactionId(transactionId)
                    .build());
            log.info("{} Payment successful: txnId={}, bookingId={}", TAG, transactionId, bookingId);
        } else {
            eventPublisher.publishEvent(PaymentFailedEvent.builder()
                    .bookingId(bookingId)
                    .paymentId(saved.getId())
                    .transactionId(transactionId)
                    .build());
            log.warn("{} Payment failed: txnId={}, bookingId={}", TAG, transactionId, bookingId);
        }

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", id));
        return toResponse(payment);
    }

    @Override
    @Transactional
    public PaymentResponse refundPayment(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", id));

        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new BadRequestException("Only successful payments can be refunded");
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        Payment saved = paymentRepository.save(payment);
        log.info("{} Payment refunded: id={}, txnId={}", TAG, id, payment.getStripePaymentId());
        return toResponse(saved);
    }

    /**
     * Simulates a payment gateway call. Always returns true for this monolith version.
     */
    private boolean simulatePaymentGateway(String paymentMethod) {
        log.info("{} Simulating payment via {}", TAG, paymentMethod);
        return true;
    }

    private PaymentResponse toResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .bookingId(payment.getBooking().getId())
                .userId(payment.getUser().getId())
                .stripePaymentId(payment.getStripePaymentId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .paymentMethod(payment.getPaymentMethod())
                .createdAt(payment.getCreatedAt())
                .build();
    }
}
