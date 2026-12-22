
package com.tickethub.bookingservice.repository;

import com.tickethub.bookingservice.entity.Booking;
import com.tickethub.bookingservice.entity.BookingStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BookingRepository
        extends JpaRepository<Booking, Long> {


    @Query("""
    SELECT b.id
    FROM Booking b
    WHERE b.status = :status
      AND b.expiresAt IS NOT NULL
      AND b.expiresAt <= CURRENT_TIMESTAMP
    """)
    List<Long> findExpiredBookingIds(
            @Param("status") BookingStatus status
    );

    @Modifying(flushAutomatically = true)
    @Query("""
    UPDATE Booking b
    SET b.status = :expiredStatus
    WHERE b.id = :bookingId
      AND b.status = :pendingStatus
      AND b.expiresAt <= CURRENT_TIMESTAMP
    """)
    int expireBookingIfEligible(
            @Param("bookingId") Long bookingId,
            @Param("pendingStatus") BookingStatus pendingStatus,
            @Param("expiredStatus") BookingStatus expiredStatus
    );

    @Query(value = """
    SELECT CASE
        WHEN expires_at IS NOT NULL
         AND expires_at > CURRENT_TIMESTAMP THEN 1
        ELSE 0
    END
    FROM bookings
    WHERE id = :bookingId
    """, nativeQuery = true)
    Integer isBookingStillValid(
            @Param("bookingId") Long bookingId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :bookingId")
    Optional<Booking> findByIdForUpdate(
            @Param("bookingId") Long bookingId
    );

}
