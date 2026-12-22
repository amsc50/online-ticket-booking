
package com.tickethub.paymentservice.repository;

import com.tickethub.paymentservice.entity.BookingPaymentLock;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public interface BookingPaymentLockRepository
        extends JpaRepository<BookingPaymentLock, Long> {

    @Modifying
    @Transactional
    @Query(
            value = """
            INSERT IGNORE INTO booking_payment_locks (booking_id)
            VALUES (:bookingId)
            """,
            nativeQuery = true
    )
    void createLockIfNotExists(
            @Param("bookingId") Long bookingId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT b
        FROM BookingPaymentLock b
        WHERE b.bookingId = :bookingId
        """)
    Optional<BookingPaymentLock> findByBookingIdForUpdate(
            @Param("bookingId") Long bookingId
    );
}
