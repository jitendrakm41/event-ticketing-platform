package com.ticketing.hub.notification;

import com.ticketing.hub.notification.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;

class NotificationServiceTest {

    private NotificationServiceImpl notificationService;

    @BeforeEach
    void setUp() {
        notificationService = new NotificationServiceImpl();
    }

    @Test
    void sendBookingConfirmed_shouldNotThrow() {
        assertThatCode(() ->
                notificationService.sendBookingConfirmation(
                        1L,
                        "john@test.com",
                        "Concert",
                        new BigDecimal("500.00")
                )
        ).doesNotThrowAnyException();
    }

    @Test
    void sendBookingCancelled_shouldNotThrow() {
        assertThatCode(() ->
                notificationService.sendBookingCancellation(
                        1L,
                        "john@test.com",
                        "Concert"
                )
        ).doesNotThrowAnyException();
    }

    @Test
    void sendPaymentFailed_shouldNotThrow() {
        assertThatCode(() ->
                notificationService.sendPaymentFailed(
                        1L,
                        "john@test.com"
                )
        ).doesNotThrowAnyException();
    }

    @Test
    void sendPaymentReceipt_shouldNotThrow() {
        assertThatCode(() ->
                notificationService.sendPaymentReceipt(
                        1L,
                        "TXN-12345678"
                )
        ).doesNotThrowAnyException();
    }
}
