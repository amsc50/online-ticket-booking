
package com.tickethub.bookingservice.repository;

import com.tickethub.bookingservice.entity.ShowSeat;
import com.tickethub.bookingservice.entity.ShowSeatStatus;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShowSeatRepository
        extends JpaRepository<ShowSeat, Long> {

    List<ShowSeat> findAllByShow_Id(Long showId);

    List<ShowSeat> findAllByIdInAndShow_Id(
            Collection<Long> ids, Long showId);

    // Acquire an available seat or reclaim an expired hold
    @Modifying(flushAutomatically = true)
    @Query(value = """
        UPDATE show_seats ss
        LEFT JOIN bookings b
            ON b.id = ss.held_by_booking_id
        SET ss.status = 'HELD',
            ss.held_by_booking_id = :bookingId,
            ss.version = ss.version + 1
        WHERE ss.id = :showSeatId
          AND ss.show_id = :showId
          AND (
              ss.status = 'AVAILABLE'
              OR (
                  ss.status = 'HELD'
                  AND b.status = 'PENDING'
                  AND b.expires_at <= CURRENT_TIMESTAMP
              )
          )
        """, nativeQuery = true)
    int holdSeat(
            @Param("showSeatId") Long showSeatId,
            @Param("showId") Long showId,
            @Param("bookingId") Long bookingId
    );

    // Release seats still owned by an expired booking
    @Modifying(flushAutomatically = true)
    @Query(value = """
        UPDATE show_seats ss
        JOIN bookings b
            ON b.id = ss.held_by_booking_id
        SET ss.status = 'AVAILABLE',
            ss.held_by_booking_id = NULL,
            ss.version = ss.version + 1
        WHERE ss.held_by_booking_id = :bookingId
          AND ss.status = 'HELD'
          AND b.status = 'EXPIRED'
          AND b.expires_at <= CURRENT_TIMESTAMP
        """, nativeQuery = true)
    int releaseExpiredSeatsForBooking(
            @Param("bookingId") Long bookingId
    );

    @Modifying(flushAutomatically = true)
    @Query(value = """
    UPDATE show_seats
    SET status = 'BOOKED',
        held_by_booking_id = NULL,
        version = version + 1
    WHERE held_by_booking_id = :bookingId
      AND status = 'HELD'
    """, nativeQuery = true)
    int bookHeldSeats(
            @Param("bookingId") Long bookingId
    );

    // Release seats held by a booking whose payment failed.
    @Modifying(flushAutomatically = true)
    @Query(value = """
    UPDATE show_seats
    SET status = 'AVAILABLE',
        held_by_booking_id = NULL,
        version = version + 1
    WHERE held_by_booking_id = :bookingId
      AND status = 'HELD'
    """, nativeQuery = true)
    int releaseHeldSeatsForBooking(
            @Param("bookingId") Long bookingId
    );

    List<ShowSeat> findAllByShow_IdAndStatus(
            Long showId,
            ShowSeatStatus status
    );

    Optional<ShowSeat> findByShow_IdAndSeat_Id(
            Long showId,
            Long seatId
    );

    boolean existsByShow_Id(Long showId);

    boolean existsByShow_IdAndSeat_Id(
            Long showId,
            Long seatId
    );
    @EntityGraph(attributePaths = {"seat"})
    List<ShowSeat> findByShow_IdIn(Collection<Long> showIds);
}
