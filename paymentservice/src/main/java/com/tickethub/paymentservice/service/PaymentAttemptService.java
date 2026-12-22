package com.tickethub.paymentservice.service;

import com.tickethub.paymentservice.dto.PaymentAttemptResult;
import com.tickethub.paymentservice.entity.BookingPaymentLock;
import com.tickethub.paymentservice.entity.Payment;
import com.tickethub.paymentservice.entity.PaymentStatus;
import com.tickethub.paymentservice.repository.BookingPaymentLockRepository;
import com.tickethub.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentAttemptService {

    private final PaymentRepository paymentRepository;
    private final BookingPaymentLockRepository lockRepository;

    @Transactional
    public PaymentAttemptResult claimPaymentAttempt(
            Long bookingId,
            String idempotencyKey,
            BigDecimal amount) {

        var existingKeyPayment =
                paymentRepository.findByIdempotencyKey(idempotencyKey);

        if (existingKeyPayment.isPresent()) {
            Payment existing = existingKeyPayment.get();

            if (!existing.getBookingId().equals(bookingId)) {
                throw new IllegalArgumentException(
                        "Idempotency key already used for another booking");
            }

            return new PaymentAttemptResult(existing, false);
        }

        lockRepository.createLockIfNotExists(bookingId);

        BookingPaymentLock lock = lockRepository
                .findByBookingIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalStateException(
                        "Unable to acquire booking payment lock"));

        // Recheck after acquiring the lock.
        var paymentAfterLock =
                paymentRepository.findByIdempotencyKey(idempotencyKey);

        if (paymentAfterLock.isPresent()) {
            Payment existing = paymentAfterLock.get();

            if (!existing.getBookingId().equals(bookingId)) {
                throw new IllegalArgumentException(
                        "Idempotency key already used for another booking");
            }

            return new PaymentAttemptResult(existing, false);
        }

        var successfulPayment =
                paymentRepository
                        .findFirstByBookingIdAndStatusInOrderByCreatedAtDesc(
                                bookingId,
                                List.of(PaymentStatus.SUCCESS));

        if (successfulPayment.isPresent()) {
            return new PaymentAttemptResult(
                    successfulPayment.get(), false);
        }

        var activePayment =
                paymentRepository
                        .findFirstByBookingIdAndStatusInOrderByCreatedAtDesc(
                                bookingId,
                                List.of(
                                        PaymentStatus.CREATED,
                                        PaymentStatus.PENDING));

        if (activePayment.isPresent()) {
            throw new IllegalStateException(
                    "A payment attempt is already in progress for this booking");
        }

        Payment payment = Payment.builder()
                .bookingId(bookingId)
                .idempotencyKey(idempotencyKey)
                .amount(amount)
                .currency("INR")
                .provider("RAZORPAY")
                .status(PaymentStatus.CREATED)
                .build();

        Payment savedPayment = paymentRepository.saveAndFlush(payment);

        return new PaymentAttemptResult(savedPayment, true);
    }
    @Transactional
    public Payment attachProviderOrder(Long paymentId, String providerOrderId) {

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Payment not found: " + paymentId));

        if (payment.getStatus() != PaymentStatus.CREATED) {
            throw new IllegalStateException(
                    "Payment is not in CREATED status");
        }

        if (payment.getProviderOrderId() != null) {
            throw new IllegalStateException(
                    "Provider order is already associated with this payment");
        }

        payment.setProviderOrderId(providerOrderId);
        payment.setStatus(PaymentStatus.PENDING);

        return paymentRepository.save(payment);
    }
}