
package com.tickethub.paymentservice.repository;

import com.tickethub.paymentservice.entity.Payment;
import com.tickethub.paymentservice.entity.PaymentStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByProviderOrderId(String providerOrderId);

    Optional<Payment> findByProviderPaymentId(String providerPaymentId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findByBookingIdAndIdempotencyKey(
            Long bookingId,
            String idempotencyKey
    );

    List<Payment> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    Optional<Payment> findFirstByBookingIdAndStatusInOrderByCreatedAtDesc(
            Long bookingId,
            List<PaymentStatus> statuses
    );
}
