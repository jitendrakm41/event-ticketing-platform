package com.ticketing.hub.payment;

import com.ticketing.hub.booking.entity.Booking;
import com.ticketing.hub.booking.entity.BookingStatus;
import com.ticketing.hub.booking.service.impl.BookingServiceImpl;
import com.ticketing.hub.common.event.PaymentCompletedEvent;
import com.ticketing.hub.common.exception.BadRequestException;
import com.ticketing.hub.common.exception.ResourceNotFoundException;
import com.ticketing.hub.event.entity.Event;
import com.ticketing.hub.payment.dto.PaymentRequest;
import com.ticketing.hub.payment.dto.PaymentResponse;
import com.ticketing.hub.payment.entity.Payment;
import com.ticketing.hub.payment.entity.PaymentStatus;
import com.ticketing.hub.payment.repository.PaymentRepository;
import com.ticketing.hub.payment.service.impl.PaymentServiceImpl;
import com.ticketing.hub.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private BookingServiceImpl bookingService;
    @Mock private ApplicationEventPublisher applicationEventPublisher;

    @InjectMocks private PaymentServiceImpl paymentService;

    private User user;
    private Booking booking;
    private Payment payment;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).name("John").email("john@test.com").build();
        User organizer = User.builder().id(2L).name("Org").build();
        Event event = Event.builder().id(1L).name("Concert").organizer(organizer).build();

        booking = Booking.builder()
                .id(1L).user(user).event(event).status(BookingStatus.PENDING)
                .totalAmount(new BigDecimal("500.00")).finalAmount(new BigDecimal("500.00"))
                .items(new ArrayList<>())
                .bookingTime(LocalDateTime.now()).build();

        payment = Payment.builder()
                .id(1L).booking(booking).user(user).amount(new BigDecimal("500.00"))
                .status(PaymentStatus.SUCCESS).paymentMethod("CARD")
                .stripePaymentId("TXN-12345678").createdAt(LocalDateTime.now()).build();
    }

    @Test
    void initiatePayment_shouldSucceedAndPublishEvent() {
        when(bookingService.getBookingEntity(1L)).thenReturn(booking);
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);

        PaymentRequest request = PaymentRequest.builder().paymentMethod("CARD").build();

        PaymentResponse response = paymentService.initiatePayment(1L, request);

        assertThat(response.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(response.getStripePaymentId()).isNotNull();

        // Verify event published instead of direct call
        ArgumentCaptor<PaymentCompletedEvent> captor = ArgumentCaptor.forClass(PaymentCompletedEvent.class);
        verify(applicationEventPublisher).publishEvent(captor.capture());
        // verify(paymentEventProducer).sendPaymentCompleted(captor.capture());
        assertThat(captor.getValue().getBookingId()).isEqualTo(1L);
        verify(bookingService, never()).confirmBooking(anyLong());
    }

    @Test
    void initiatePayment_shouldThrowForNonPendingBooking() {
        booking.setStatus(BookingStatus.CONFIRMED);
        when(bookingService.getBookingEntity(1L)).thenReturn(booking);

        PaymentRequest request = PaymentRequest.builder().paymentMethod("CARD").build();

        assertThatThrownBy(() -> paymentService.initiatePayment(1L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PENDING");
    }

    @Test
    void getPayment_shouldReturnPayment() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));

        PaymentResponse response = paymentService.getPayment(1L);

        assertThat(response.getId()).isEqualTo(1L);
        assertThat(response.getAmount()).isEqualByComparingTo(new BigDecimal("500.00"));
    }

    @Test
    void getPayment_shouldThrowWhenNotFound() {
        when(paymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPayment(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void refundPayment_shouldRefundSuccessfulPayment() {
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));
        Payment refunded = Payment.builder().id(1L).booking(booking).user(user)
                .amount(new BigDecimal("500.00")).status(PaymentStatus.REFUNDED)
                .paymentMethod("CARD").stripePaymentId("TXN-12345678")
                .createdAt(LocalDateTime.now()).build();
        when(paymentRepository.save(any(Payment.class))).thenReturn(refunded);

        PaymentResponse response = paymentService.refundPayment(1L);

        assertThat(response.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
    }

    @Test
    void refundPayment_shouldThrowForNonSuccessfulPayment() {
        payment.setStatus(PaymentStatus.FAILED);
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.refundPayment(1L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Only successful payments");
    }
}
