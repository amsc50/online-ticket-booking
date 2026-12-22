
package com.tickethub.paymentservice.service;

import com.tickethub.paymentservice.client.BookingServiceClient;
import com.tickethub.paymentservice.dto.BookingDetailsResponseDTO;
import com.tickethub.paymentservice.dto.BookingResponseDTO;
import com.tickethub.paymentservice.entity.BookingStatus;

import com.tickethub.paymentservice.dto.PaymentAttemptResult;
import com.tickethub.paymentservice.entity.Payment;
import com.tickethub.paymentservice.entity.PaymentStatus;
import com.tickethub.paymentservice.gateway.GatewayOrderResponse;
import com.tickethub.paymentservice.gateway.GatewayPaymentResponse;
import com.tickethub.paymentservice.gateway.PaymentGateway;
import com.tickethub.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.math.RoundingMode;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final BookingServiceClient bookingServiceClient;
    private final PaymentAttemptService paymentAttemptService;
    private final PaymentGateway paymentGateway;
    private final PaymentRepository paymentRepository;

    public BookingDetailsResponseDTO validateBookingForPayment(
            Long bookingId,
            Long authenticatedUserId) {

        // Fetch authoritative booking details from Booking Service
        BookingDetailsResponseDTO booking =
                bookingServiceClient.getBookingForPayment(bookingId);

        // Verify booking ownership
        if (!booking.getUserId().equals(authenticatedUserId)) {
            throw new AccessDeniedException(
                    "You are not authorized to pay for this booking"
            );
        }

        // Only pending bookings can be paid
        if (!"PENDING".equals(booking.getStatus())) {
            throw new IllegalStateException(
                    "Booking is not in PENDING status"
            );
        }

        // Verify booking expiry
        if (booking.getExpiresAt() == null ||
                !booking.getExpiresAt().isAfter(LocalDateTime.now())) {

            throw new IllegalStateException(
                    "Booking has expired. Please create a new booking"
            );
        }

        // Validate authoritative booking amount
        if (booking.getTotalAmount() == null ||
                booking.getTotalAmount().signum() <= 0) {

            throw new IllegalStateException(
                    "Invalid booking amount"
            );
        }

        return booking;
    }
    public Payment createPaymentOrder(
            Long bookingId,
            Long authenticatedUserId,
            String idempotencyKey) {

        // 1. Validate booking ownership, status, expiry and amount.
        BookingDetailsResponseDTO booking =
                validateBookingForPayment(bookingId, authenticatedUserId);

        // 2. Claim a payment attempt.
        PaymentAttemptResult result =
                paymentAttemptService.claimPaymentAttempt(
                        bookingId,
                        idempotencyKey,
                        booking.getTotalAmount());

        Payment payment = result.payment();

        // 3. Handle an existing payment attempt.
        if (!result.newlyCreated()) {

            if (payment.getStatus() == PaymentStatus.SUCCESS) {
                return payment;
            }

            if (payment.getStatus() == PaymentStatus.PENDING
                    && payment.getProviderOrderId() != null) {
                return payment;
            }

            throw new IllegalStateException(
                    "Payment attempt requires reconciliation. Please try again later.");
        }

        // 4. Convert INR amount into paise without floating-point errors.
        long amountInPaise = booking.getTotalAmount()
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact();

        // 5. Create Razorpay order.
        GatewayOrderResponse orderResponse =
                paymentGateway.createOrder(
                        amountInPaise,
                        "INR",
                        "payment_" + payment.getId(),
                        bookingId);

        // 6. Save Razorpay order ID and update payment status.
        return paymentAttemptService.attachProviderOrder(
                payment.getId(),
                orderResponse.orderId());
    }

    @Transactional
    public Payment verifyPayment(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature,
            Long authenticatedUserId) {

        // 1. Find the local payment using Razorpay order ID.
        Payment payment = paymentRepository
                .findByProviderOrderId(razorpayOrderId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Payment order not found"));

        // 2. Fetch booking details and verify ownership.
        // Do not validate PENDING/expiry here because duplicate verification
        // may happen after the booking has already been confirmed.
        BookingDetailsResponseDTO booking =
                bookingServiceClient.getBookingForPayment(
                        payment.getBookingId());

        if (!Objects.equals(booking.getUserId(), authenticatedUserId)) {
            throw new AccessDeniedException(
                    "You are not authorized to verify this payment");
        }

        // 3. Verify the submitted order ID matches our stored order.
        if (!Objects.equals(payment.getProviderOrderId(), razorpayOrderId)) {
            throw new IllegalArgumentException("Invalid order ID");
        }

        // 4. Handle duplicate verification.
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            if (!Objects.equals(
                    payment.getProviderPaymentId(), razorpayPaymentId)) {
                throw new IllegalStateException(
                        "Payment already completed using another payment ID");
            }
            return payment;
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException(
                    "Payment is not in a verifiable state");
        }

        // 5. Verify Razorpay signature.
        boolean signatureValid =
                paymentGateway.verifyPaymentSignature(
                        razorpayOrderId,
                        razorpayPaymentId,
                        razorpaySignature);

        if (!signatureValid) {
            throw new IllegalArgumentException(
                    "Invalid Razorpay payment signature");
        }

        // 6. Fetch authoritative payment details from Razorpay.
        GatewayPaymentResponse gatewayPayment =
                paymentGateway.fetchPayment(razorpayPaymentId);

        // 7. Validate order association, amount and currency.
        if (!Objects.equals(
                gatewayPayment.orderId(), payment.getProviderOrderId())) {
            throw new IllegalArgumentException(
                    "Payment does not belong to this order");
        }

        long expectedAmountInPaise = payment.getAmount()
                .movePointRight(2)
                .longValueExact();

        if (!Objects.equals(
                gatewayPayment.amountInPaise(), expectedAmountInPaise)
                || !Objects.equals(
                gatewayPayment.currency(), payment.getCurrency())) {
            throw new IllegalArgumentException(
                    "Payment amount or currency mismatch");
        }

        // 8. Only captured payments can proceed.
        if (!gatewayPayment.captured()
                || !"captured".equalsIgnoreCase(gatewayPayment.status())) {
            throw new IllegalStateException(
                    "Payment has not been captured yet");
        }

        // 9. Ask Booking Service to confirm the booking.
        // Booking Service performs its own expiry check and atomically
        // converts HELD seats into BOOKED seats.
        BookingResponseDTO confirmedBooking =
                bookingServiceClient.confirmBookingAfterPayment(
                        payment.getBookingId());

        if (confirmedBooking.getStatus() == null
                || !"CONFIRMED".equals(
                confirmedBooking.getStatus().name())) {
            throw new IllegalStateException(
                    "Booking confirmation failed");
        }

        // 10. Mark payment successful only after booking confirmation.
        payment.setProviderPaymentId(gatewayPayment.paymentId());
        payment.setStatus(PaymentStatus.SUCCESS);

        return payment;
    }

    @Transactional
    public Payment handlePaymentFailure(
            String razorpayOrderId,
            String razorpayPaymentId,
            Long authenticatedUserId) {

        // 1. Find the local payment using Razorpay order ID.
        Payment payment = paymentRepository
                .findByProviderOrderId(razorpayOrderId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Payment order not found"));

        // 2. Verify booking ownership.
        BookingDetailsResponseDTO booking =
                bookingServiceClient.getBookingForPayment(
                        payment.getBookingId());

        if (!Objects.equals(booking.getUserId(), authenticatedUserId)) {
            throw new AccessDeniedException(
                    "You are not authorized to report this payment");
        }

        // 3. Validate the stored order ID.
        if (!Objects.equals(payment.getProviderOrderId(), razorpayOrderId)) {
            throw new IllegalArgumentException("Invalid order ID");
        }

        // 4. Handle duplicate failure requests.
        if (payment.getStatus() == PaymentStatus.FAILED) {
            return payment;
        }

        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException(
                    "Payment is not in a valid state for failure handling");
        }

        // 5. Fetch authoritative payment details from Razorpay.
        GatewayPaymentResponse gatewayPayment =
                paymentGateway.fetchPayment(razorpayPaymentId);

        // 6. Validate payment association, amount and currency.
        if (!Objects.equals(
                gatewayPayment.orderId(), payment.getProviderOrderId())) {
            throw new IllegalArgumentException(
                    "Payment does not belong to this order");
        }

        long expectedAmountInPaise = payment.getAmount()
                .movePointRight(2)
                .longValueExact();

        if (!Objects.equals(
                gatewayPayment.amountInPaise(), expectedAmountInPaise)
                || !Objects.equals(
                gatewayPayment.currency(), payment.getCurrency())) {
            throw new IllegalArgumentException(
                    "Payment amount or currency mismatch");
        }

        // 7. Only a definitive failed status can trigger compensation.
        if (!"failed".equalsIgnoreCase(gatewayPayment.status())
                || gatewayPayment.captured()) {
            throw new IllegalStateException(
                    "Razorpay has not confirmed a failed payment");
        }

        // 8. Mark local payment as FAILED.
        payment.setProviderPaymentId(gatewayPayment.paymentId());
        payment.setStatus(PaymentStatus.FAILED);

        // 9. Release held seats and fail the booking.
        BookingResponseDTO failedBooking =
                bookingServiceClient.failBookingAfterPaymentFailure(
                        payment.getBookingId());

        if (failedBooking.getStatus() == null
                || failedBooking.getStatus() != BookingStatus.FAILED) {
            throw new IllegalStateException(
                    "Booking failure compensation was unsuccessful");
        }

        return payment;
    }


}
