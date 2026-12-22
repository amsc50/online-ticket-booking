package com.tickethub.paymentservice.gateway;

public interface PaymentGateway {

    GatewayOrderResponse createOrder(
            Long amountInPaise,
            String currency,
            String receipt,
            Long bookingId
    );
    boolean verifyPaymentSignature(
            String orderId,
            String paymentId,
            String signature
    );

    GatewayPaymentResponse fetchPayment(String paymentId);
}