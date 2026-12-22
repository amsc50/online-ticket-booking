package com.tickethub.paymentservice.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentFailureRequest(

        @NotBlank
        String razorpayOrderId,

        @NotBlank
        String razorpayPaymentId

) {
}