package com.ticketing.hub.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketing.hub.payment.controller.PaymentController;
import com.ticketing.hub.payment.dto.PaymentRequest;
import com.ticketing.hub.payment.dto.PaymentResponse;
import com.ticketing.hub.payment.entity.PaymentStatus;
import com.ticketing.hub.payment.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    private MockMvc mockMvc;
    @Mock private PaymentServiceImpl paymentService;
    @InjectMocks private PaymentController paymentController;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(paymentController).build();
    }

    @Test
    void initiatePayment_shouldReturn201() throws Exception {
        PaymentResponse response = PaymentResponse.builder()
                .id(1L).bookingId(1L).amount(new BigDecimal("500.00"))
                .status(PaymentStatus.SUCCESS).paymentMethod("CARD")
                .stripePaymentId("TXN-12345678").createdAt(LocalDateTime.now()).build();
        when(paymentService.initiatePayment(eq(1L), any(PaymentRequest.class))).thenReturn(response);

        PaymentRequest request = PaymentRequest.builder().paymentMethod("CARD").build();

        mockMvc.perform(post("/api/v1/bookings/1/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"));
    }

    @Test
    void getPayment_shouldReturn200() throws Exception {
        PaymentResponse response = PaymentResponse.builder()
                .id(1L).bookingId(1L).amount(new BigDecimal("500.00"))
                .status(PaymentStatus.SUCCESS).build();
        when(paymentService.getPayment(1L)).thenReturn(response);

        mockMvc.perform(get("/api/v1/payments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void refund_shouldReturn200() throws Exception {
        PaymentResponse response = PaymentResponse.builder()
                .id(1L).bookingId(1L).amount(new BigDecimal("500.00"))
                .status(PaymentStatus.REFUNDED).build();
        when(paymentService.refundPayment(1L)).thenReturn(response);

        mockMvc.perform(post("/api/v1/payments/1/refund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REFUNDED"));
    }
}
