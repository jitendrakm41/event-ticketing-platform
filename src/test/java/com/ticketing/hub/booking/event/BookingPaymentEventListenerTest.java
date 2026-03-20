package com.ticketing.hub.booking.event;

import com.ticketing.hub.booking.service.BookingService;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import com.ticketing.hub.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingPaymentEventListenerTest {

    @Mock
    private BookingService bookingService;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private BookingPaymentEventListener listener;

    @Test
    void handlePaymentCompleted_shouldConfirmBookingAndNotify() {
        PaymentCompletedEvent event = PaymentCompletedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-ABC").build();

        listener.handlePaymentCompleted(event);

        verify(bookingService).confirmBooking(1L);
        verify(notificationService).sendPaymentReceipt(1L, "TXN-ABC");
    }

    @Test
    void handlePaymentFailed_shouldFailBooking() {
        PaymentFailedEvent event = PaymentFailedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-FAIL").build();

        listener.handlePaymentFailed(event);

        verify(bookingService).failBooking(1L);
    }

    @Test
    void handlePaymentCompleted_shouldNotThrowOnError() {
        doThrow(new RuntimeException("DB error")).when(bookingService).confirmBooking(1L);

        PaymentCompletedEvent event = PaymentCompletedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-ERR").build();

        // Should not propagate exception
        listener.handlePaymentCompleted(event);

        verify(bookingService).confirmBooking(1L);
    }
}
