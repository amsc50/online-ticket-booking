package com.tickethub.paymentservice.dto;

import com.tickethub.paymentservice.entity.PaymentStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class PaymentOrderResponseDTO {

    private Long paymentId;
    private Long bookingId;
    private BigDecimal amount;
    private String currency;
    private PaymentStatus status;
    private String providerOrderId;
    private String razorpayKeyId;
}