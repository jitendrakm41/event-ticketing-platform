package com.ticketing.hub.payment.service;

import com.ticketing.hub.payment.dto.PaymentRequest;
import com.ticketing.hub.payment.dto.PaymentResponse;

public interface PaymentService {

    PaymentResponse initiatePayment(Long bookingId, PaymentRequest request);

    PaymentResponse getPayment(Long id);

    PaymentResponse refundPayment(Long id);
}
