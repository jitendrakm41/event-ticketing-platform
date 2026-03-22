package com.ticketing.hub.notification.service.impl;

import com.ticketing.hub.notification.service.NotificationService;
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
public class NotificationServiceImpl implements NotificationService {
    private static final String TAG = "[NOTIFICATION][SERVICE]";

    @Override
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendBookingConfirmation(Long bookingId, String email, String eventName, BigDecimal totalAmount) {

        log.info("{} Booking CONFIRMED — bookingId={}, user={}, event={}, totalAmount={}",
                TAG, bookingId, email, eventName, totalAmount);

        // In production: send email/SMS via external service
    }

    @Override
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendBookingCancellation(Long bookingId, String email, String eventName) {

        log.info("{}  Booking CANCELLED — bookingId={}, user={}, event={}",
                TAG, bookingId, email, eventName);

        // In production: send email/SMS via external service
    }

    @Override
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendPaymentFailed(Long bookingId, String email) {

        log.info("{} Payment FAILED — bookingId={}, user={}",
                TAG, bookingId, email);
    }

    @Override
    @Retryable(maxAttempts = 3, backoff = @Backoff(delay = 1000, multiplier = 2))
    public void sendPaymentReceipt(Long bookingId, String transactionId) {
        log.info("{} Payment receipt — bookingId={}, txnId={}",
                TAG, bookingId, transactionId);
        // In production: send email with receipt
    }
}
