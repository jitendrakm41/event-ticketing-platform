package com.ticketing.hub.notification.service;

import java.math.BigDecimal;

public interface NotificationService {

    void sendBookingConfirmation(Long bookingId, String email, String eventName, BigDecimal totalAmount);

    void sendBookingCancellation(Long bookingId, String email, String eventName);

    void sendPaymentFailed(Long bookingId, String email);

    void sendPaymentReceipt(Long bookingId, String transactionId);
}
