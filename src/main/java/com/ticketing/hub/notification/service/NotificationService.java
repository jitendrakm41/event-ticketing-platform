package com.ticketing.hub.notification.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Notification service with retry support.
 * Methods are retryable up to 3 times with exponential backoff
 * to handle transient failures (e.g. email gateway down).
 */
@Service
@Slf4j
public class NotificationService {

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendBookingConfirmation(Long bookingId, String email, String eventName, BigDecimal totalAmount) {

        log.info("[NOTIFICATION] Booking CONFIRMED — bookingId={}, user={}, event={}, totalAmount={}",
                bookingId, email, eventName, totalAmount);

        // In production: send email/SMS via external service
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendBookingCancellation(Long bookingId, String email, String eventName) {

        log.info("[NOTIFICATION] Booking CANCELLED — bookingId={}, user={}, event={}",
                bookingId, email, eventName);

        // In production: send email/SMS via external service
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendPaymentFailed(Long bookingId, String email) {

        log.info("[NOTIFICATION] Payment FAILED — bookingId={}, user={}",
                bookingId, email);
    }

    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendPaymentReceipt(Long bookingId, String transactionId) {
        log.info("[NOTIFICATION] Payment receipt — bookingId={}, txnId={}",
                bookingId, transactionId);
        // In production: send email with receipt
    }
}
