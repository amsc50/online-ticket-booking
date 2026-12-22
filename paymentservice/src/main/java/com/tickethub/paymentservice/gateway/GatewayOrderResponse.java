package com.tickethub.paymentservice.gateway;

public record GatewayOrderResponse(
        String orderId,
        Long amount,
        String currency,
        String status
) {
}