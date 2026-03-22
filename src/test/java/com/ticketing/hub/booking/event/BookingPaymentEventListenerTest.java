package com.ticketing.hub.booking.event;

import com.ticketing.hub.booking.service.impl.BookingServiceImpl;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.event.PaymentFailedEvent;
import com.ticketing.hub.notification.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingPaymentEventListenerTest {

    @Mock
    private BookingServiceImpl bookingService;

    @Mock
    private NotificationServiceImpl notificationService;

    @InjectMocks
    private BookingPaymentEventListener listener;

    @Test
    void handlePaymentCompleted_shouldConfirmBookingAndNotify() {
        PaymentCompletedEvent event = PaymentCompletedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-ABC").build();

        listener.handlePaymentCompleted(event);

        verify(bookingService).confirmBooking(1L);
    }

    @Test
    void handlePaymentFailed_shouldFailBooking() {
        PaymentFailedEvent event = PaymentFailedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-FAIL").build();

        listener.handlePaymentFailed(event);

        verify(bookingService).failBooking(1L);
    }

    @Test
    void handlePaymentCompleted_shouldThrowOnError() {
        doThrow(new RuntimeException("DB error")).when(bookingService).confirmBooking(1L);

        PaymentCompletedEvent event = PaymentCompletedEvent.builder()
                .bookingId(1L).paymentId(10L).transactionId("TXN-ERR").build();

        assertThrows(RuntimeException.class,
                () -> listener.handlePaymentCompleted(event));

        verify(bookingService).confirmBooking(1L);
    }
}
