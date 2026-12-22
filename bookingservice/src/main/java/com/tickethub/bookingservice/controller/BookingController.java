
package com.tickethub.bookingservice.controller;

import com.tickethub.bookingservice.dto.BookingRequestDTO;
import com.tickethub.bookingservice.dto.BookingResponseDTO;
import com.tickethub.bookingservice.service.BookingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<BookingResponseDTO> createBooking(
            @Valid @RequestBody BookingRequestDTO request,
            Authentication authentication) {

        Long authenticatedUserId =
                Long.valueOf(authentication.getName());

        BookingResponseDTO response =
                bookingService.createBooking(
                        request,
                        authenticatedUserId
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/{bookingId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<BookingResponseDTO> getBookingById(
            @PathVariable Long bookingId,
            Authentication authentication) {

        Long authenticatedUserId =
                Long.valueOf(authentication.getName());
        BookingResponseDTO response =
                bookingService.getBookingById(
                        bookingId,
                        authenticatedUserId
                );

        return ResponseEntity.ok(response);
    }
    @GetMapping("/internal/{bookingId}")
    @PreAuthorize("hasAuthority('ROLE_SERVICE_PAYMENT')")
    public ResponseEntity<BookingResponseDTO> getBookingForPayment(
            @PathVariable Long bookingId) {

        BookingResponseDTO response =
                bookingService.getBookingForPayment(bookingId);

        return ResponseEntity.ok(response);
    }

    @PostMapping("/internal/{bookingId}/confirm")
    @PreAuthorize("hasAuthority('ROLE_SERVICE_PAYMENT')")
    public ResponseEntity<BookingResponseDTO> confirmBookingAfterPayment(
            @PathVariable Long bookingId) {

        BookingResponseDTO response =
                bookingService.confirmBookingAfterPayment(bookingId);

        return ResponseEntity.ok(response);
    }


    @PostMapping("/internal/{bookingId}/fail")
    @PreAuthorize("hasAuthority('ROLE_SERVICE_PAYMENT')")
    public ResponseEntity<BookingResponseDTO> failBookingAfterPaymentFailure(
            @PathVariable Long bookingId) {

        BookingResponseDTO response =
                bookingService.failBookingAndReleaseSeats(bookingId);

        return ResponseEntity.ok(response);
    }


}
