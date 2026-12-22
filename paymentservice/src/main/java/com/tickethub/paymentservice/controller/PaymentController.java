package com.tickethub.paymentservice.controller;

import com.tickethub.paymentservice.dto.CreatePaymentOrderRequest;
import com.tickethub.paymentservice.dto.PaymentOrderResponseDTO;
import com.tickethub.paymentservice.dto.PaymentFailureRequest;
import com.tickethub.paymentservice.dto.VerifyPaymentRequest;
import com.tickethub.paymentservice.entity.Payment;
import com.tickethub.paymentservice.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @Value("${razorpay.key.id}")
    private String razorpayKeyId;

    @PostMapping("/create-order")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<PaymentOrderResponseDTO> createPaymentOrder(
            @Valid @RequestBody CreatePaymentOrderRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            Authentication authentication) {

        Long authenticatedUserId =
                Long.valueOf(authentication.getName());

        Payment payment = paymentService.createPaymentOrder(
                request.getBookingId(),
                authenticatedUserId,
                idempotencyKey
        );

        PaymentOrderResponseDTO response =
                PaymentOrderResponseDTO.builder()
                        .paymentId(payment.getId())
                        .bookingId(payment.getBookingId())
                        .amount(payment.getAmount())
                        .currency(payment.getCurrency())
                        .status(payment.getStatus())
                        .providerOrderId(payment.getProviderOrderId())
                        .razorpayKeyId(razorpayKeyId)
                        .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/verify")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<?> verifyPayment(
            @Valid @RequestBody VerifyPaymentRequest request,
            Authentication authentication) {

        Long authenticatedUserId =
                Long.valueOf(authentication.getName());

        Payment payment = paymentService.verifyPayment(
                request.razorpayOrderId(),
                request.razorpayPaymentId(),
                request.razorpaySignature(),
                authenticatedUserId
        );

        return ResponseEntity.ok(payment);
    }

    @PostMapping("/failure")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<PaymentOrderResponseDTO> handlePaymentFailure(
            @Valid @RequestBody PaymentFailureRequest request,
            Authentication authentication) {

        Long authenticatedUserId =
                Long.valueOf(authentication.getName());

        Payment payment = paymentService.handlePaymentFailure(
                request.razorpayOrderId(),
                request.razorpayPaymentId(),
                authenticatedUserId
        );

        PaymentOrderResponseDTO response =
                PaymentOrderResponseDTO.builder()
                        .paymentId(payment.getId())
                        .bookingId(payment.getBookingId())
                        .amount(payment.getAmount())
                        .currency(payment.getCurrency())
                        .status(payment.getStatus())
                        .providerOrderId(payment.getProviderOrderId())
                        .razorpayKeyId(razorpayKeyId)
                        .build();

        return ResponseEntity.ok(response);
    }

}