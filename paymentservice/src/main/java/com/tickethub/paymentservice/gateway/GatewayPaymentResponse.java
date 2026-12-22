
package com.tickethub.paymentservice.gateway;

public record GatewayPaymentResponse(
        String paymentId,
        String orderId,
        Long amountInPaise,
        String currency,
        String status,
        boolean captured
) {
}
