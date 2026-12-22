package com.tickethub.paymentservice.gateway;

import com.razorpay.*;
import lombok.RequiredArgsConstructor;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RazorpayPaymentGateway implements PaymentGateway {

    @Value("${razorpay.key.secret}")
    private String razorpayKeySecret;
    private final RazorpayClient razorpayClient;

    @Override
    public GatewayOrderResponse createOrder(
            Long amountInPaise,
            String currency,
            String receipt,
            Long bookingId
    ) {

        try {
            JSONObject orderRequest = new JSONObject();

            orderRequest.put("amount", amountInPaise);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", receipt);
            orderRequest.put("partial_payment", false);

            JSONObject notes = new JSONObject();
            notes.put("booking_id", bookingId);

            orderRequest.put("notes", notes);

            Order order = razorpayClient.orders.create(orderRequest);

            return new GatewayOrderResponse(
                    order.get("id"),
                    ((Number) order.get("amount")).longValue(),
                    order.get("currency"),
                    order.get("status")
            );

        } catch (RazorpayException exception) {
            throw new IllegalStateException(
                    "Failed to create Razorpay order: " + exception.getMessage(),
                    exception
            );
        }
    }
    @Override
    public boolean verifyPaymentSignature(
            String orderId,
            String paymentId,
            String signature) {

        try {
            JSONObject options = new JSONObject();

            options.put("razorpay_order_id", orderId);
            options.put("razorpay_payment_id", paymentId);
            options.put("razorpay_signature", signature);

            return Utils.verifyPaymentSignature(
                    options,
                    razorpayKeySecret
            );

        } catch (Exception exception) {
            return false;
        }
    }

    @Override
    public GatewayPaymentResponse fetchPayment(String paymentId) {

        try {
            Payment payment = razorpayClient.payments.fetch(paymentId);

            return new GatewayPaymentResponse(
                    payment.get("id"),
                    payment.get("order_id"),
                    ((Number) payment.get("amount")).longValue(),
                    payment.get("currency"),
                    payment.get("status"),
                    Boolean.TRUE.equals(payment.get("captured"))
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to fetch Razorpay payment details",
                    exception
            );
        }
    }
}