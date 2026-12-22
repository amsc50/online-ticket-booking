
package com.tickethub.bookingservice.service;

import com.tickethub.bookingservice.dto.BookedSeatResponseDTO;
import com.tickethub.bookingservice.dto.BookingRequestDTO;
import com.tickethub.bookingservice.dto.BookingResponseDTO;
import com.tickethub.bookingservice.entity.*;
import com.tickethub.bookingservice.exception.ResourceNotFoundException;
import com.tickethub.bookingservice.exception.SeatUnavailableException;
import com.tickethub.bookingservice.repository.*;

import lombok.RequiredArgsConstructor;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final ShowRepository showRepository;
    private final ShowSeatRepository showSeatRepository;
    private final BookingSeatRepository bookingSeatRepository;

    @Transactional
    public BookingResponseDTO createBooking(
            BookingRequestDTO request,
            Long authenticatedUserId) {

        // 1. Validate selected seat IDs
        List<Long> seatIds = request.getShowSeatIds();

        if (seatIds == null || seatIds.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please select at least one seat"
            );
        }

        Set<Long> uniqueSeatIds = new HashSet<>(seatIds);

        if (uniqueSeatIds.size() != seatIds.size()) {
            throw new IllegalArgumentException(
                    "Duplicate seat IDs are not allowed"
            );
        }

        // 2. Fetch and validate show
        Show show = showRepository.findById(request.getShowId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Show not found")
                );

        // 3. Validate show status
        if (show.getStatus() != ShowStatus.SCHEDULED) {
            throw new IllegalStateException(
                    "Booking is not available for this show"
            );
        }

        // 4. Validate show start time
        if (!show.getStartTime().isAfter(LocalDateTime.now())) {
            throw new IllegalStateException(
                    "Cannot book tickets for a show that has already started"
            );
        }

        // 5. Fetch selected seats belonging to this show
        List<ShowSeat> selectedSeats =
                showSeatRepository.findAllByIdInAndShow_Id(
                        seatIds,
                        show.getId()
                );

        if (selectedSeats.size() != seatIds.size()) {
            throw new IllegalArgumentException(
                    "One or more selected seats are invalid for this show"
            );
        }

        // 6. Calculate total amount using database prices
        BigDecimal totalAmount = selectedSeats.stream()
                .map(ShowSeat::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 7. Create pending booking
        Booking booking = new Booking();

        booking.setUserId(authenticatedUserId);
        booking.setShow(show);
        booking.setStatus(BookingStatus.PENDING);
        booking.setTotalAmount(totalAmount);
        booking.setExpiresAt(
                LocalDateTime.now().plusMinutes(5)
        );

        // 8. Save booking before holding seats
        Booking savedBooking =
                bookingRepository.saveAndFlush(booking);

        // 9. Atomically hold selected seats
        for (ShowSeat seat : selectedSeats) {

            int updatedRows = showSeatRepository.holdSeat(
                    seat.getId(),
                    show.getId(),
                    savedBooking.getId()
            );

            if (updatedRows != 1) {
                throw new SeatUnavailableException(
                        "Seat " + seat.getSeat().getSeatNumber()
                                + " is no longer available"
                );
            }
        }

        // 10. Create BookingSeat records
        List<BookingSeat> bookingSeats = new ArrayList<>();

        for (ShowSeat seat : selectedSeats) {

            BookingSeat bookingSeat = new BookingSeat();

            bookingSeat.setBooking(savedBooking);
            bookingSeat.setShowSeat(seat);

            // Preserve the price at the time of booking
            bookingSeat.setPriceAtBooking(seat.getPrice());

            bookingSeats.add(bookingSeat);
        }

        savedBooking.getBookingSeats().addAll(bookingSeats);

        bookingSeatRepository.saveAll(bookingSeats);

        // 11. Return booking response
        return mapToBookingResponseDTO(savedBooking);
    }

    @Transactional(readOnly = true)
    public BookingResponseDTO getBookingById(
            Long bookingId,
            Long authenticatedUserId) {

        Booking booking = bookingRepository
                .findById(bookingId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Booking not found with id: " + bookingId
                        )
                );

        // Customer can access only their own booking
        if (!booking.getUserId().equals(authenticatedUserId)) {
            throw new AccessDeniedException(
                    "You are not authorized to access this booking"
            );
        }

        return mapToBookingResponseDTO(booking);
    }

    @Transactional(readOnly = true)
    public BookingResponseDTO getBookingForPayment(Long bookingId) {

        Booking booking = bookingRepository
                .findById(bookingId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Booking not found with id: " + bookingId
                        )
                );

        return mapToBookingResponseDTO(booking);
    }

    @Transactional
    public BookingResponseDTO confirmBookingAfterPayment(Long bookingId) {

        // 1. Fetch booking with pessimistic write lock
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() ->
                        new RuntimeException("Booking not found: " + bookingId));

        // 2. Idempotency: duplicate confirmation should not book seats again
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            return mapToBookingResponseDTO(booking);
        }

        // 3. Only PENDING bookings can be confirmed
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "Cannot confirm booking with status: " + booking.getStatus());
        }

        // 4. Validate expiry using database time
        Integer isValid = bookingRepository.isBookingStillValid(bookingId);

        if (!Integer.valueOf(1).equals(isValid)) {
            throw new IllegalStateException(
                    "Booking has expired. Payment cannot confirm this booking.");
        }

        // 5. Validate expected seat count
        int expectedSeatCount = booking.getBookingSeats().size();

        if (expectedSeatCount == 0) {
            throw new IllegalStateException("No seats found for this booking.");
        }

        // 6. Change all held seats to BOOKED
        int updatedSeatCount = showSeatRepository.bookHeldSeats(bookingId);

        // 7. Ensure every seat was successfully booked
        if (updatedSeatCount != expectedSeatCount) {
            throw new IllegalStateException(
                    "Seat confirmation failed. Expected: " + expectedSeatCount
                            + ", Updated: " + updatedSeatCount);
        }

        // 8. Update booking status
        booking.setStatus(BookingStatus.CONFIRMED);

        return mapToBookingResponseDTO(booking);
    }


    @Transactional
    public BookingResponseDTO failBookingAndReleaseSeats(Long bookingId) {

        // 1. Lock the booking to prevent concurrent confirmation/compensation.
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Booking not found: " + bookingId));

        // 2. Idempotency: repeated compensation is safe.
        if (booking.getStatus() == BookingStatus.FAILED) {
            return mapToBookingResponseDTO(booking);
        }

        // 3. Only PENDING bookings can be failed.
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "Cannot fail booking with status: " + booking.getStatus());
        }

        // 4. Check that the booking has not expired.
        Integer isValid = bookingRepository.isBookingStillValid(bookingId);

        if (!Integer.valueOf(1).equals(isValid)) {
            throw new IllegalStateException(
                    "Booking has expired. Expiry process will release its seats.");
        }

        // 5. Find how many seats should be released.
        int expectedSeatCount = booking.getBookingSeats().size();

        if (expectedSeatCount == 0) {
            throw new IllegalStateException(
                    "No seats found for this booking.");
        }

        // 6. Release only seats held by this booking.
        int releasedSeatCount =
                showSeatRepository.releaseHeldSeatsForBooking(bookingId);

        // 7. Ensure every seat was released successfully.
        if (releasedSeatCount != expectedSeatCount) {
            throw new IllegalStateException(
                    "Seat release failed. Expected: " + expectedSeatCount
                            + ", Released: " + releasedSeatCount);
        }

        // 8. Update booking status.
        booking.setStatus(BookingStatus.FAILED);

        return mapToBookingResponseDTO(booking);
    }


    private BookingResponseDTO mapToBookingResponseDTO(
            Booking booking) {

        BookingResponseDTO response = new BookingResponseDTO();

        response.setBookingId(booking.getId());
        response.setUserId(booking.getUserId());
        response.setShowId(booking.getShow().getId());
        response.setTotalAmount(booking.getTotalAmount());
        response.setStatus(booking.getStatus());
        response.setExpiresAt(booking.getExpiresAt());

        List<BookedSeatResponseDTO> seats =
                booking.getBookingSeats()
                        .stream()
                        .map(bookingSeat -> {

                            ShowSeat showSeat =
                                    bookingSeat.getShowSeat();

                            BookedSeatResponseDTO seatDTO =
                                    new BookedSeatResponseDTO();

                            seatDTO.setShowSeatId(showSeat.getId());

                            seatDTO.setSeatNumber(
                                    showSeat.getSeat().getSeatNumber()
                            );

                            seatDTO.setPrice(
                                    bookingSeat.getPriceAtBooking()
                            );

                            return seatDTO;
                        })
                        .toList();

        response.setSeats(seats);

        return response;
    }
}
