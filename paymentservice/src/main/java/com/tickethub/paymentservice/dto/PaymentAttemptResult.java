package com.tickethub.paymentservice.dto;

import com.tickethub.paymentservice.entity.Payment;

public record PaymentAttemptResult(
        Payment payment,
        boolean newlyCreated
) {
}