package com.ticketing.hub.payment.controller;

import com.ticketing.hub.common.dto.ApiResponse;
import com.ticketing.hub.payment.dto.PaymentRequest;
import com.ticketing.hub.payment.dto.PaymentResponse;
import com.ticketing.hub.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Payment", description = "Payment management APIs")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/bookings/{bookingId}/payments")
    @Operation(summary = "Initiate payment for a booking")
    public ResponseEntity<ApiResponse<PaymentResponse>> initiatePayment(
            @PathVariable Long bookingId,
            @Valid @RequestBody PaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Payment initiated", paymentService.initiatePayment(bookingId, request)));
    }

    @GetMapping("/payments/{id}")
    @Operation(summary = "Get payment details")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPayment(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getPayment(id)));
    }

    @PostMapping("/payments/{id}/refund")
    @Operation(summary = "Refund a payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> refund(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok("Payment refunded", paymentService.refundPayment(id)));
    }
}
