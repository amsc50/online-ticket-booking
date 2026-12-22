
package com.tickethub.paymentservice.client;

import com.tickethub.paymentservice.config.FeignClientConfig;
import com.tickethub.paymentservice.dto.BookingDetailsResponseDTO;

import com.tickethub.paymentservice.dto.BookingResponseDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(
        name = "booking-service",
        configuration = FeignClientConfig.class
)
public interface BookingServiceClient {

    @GetMapping("/api/bookings/internal/{bookingId}")
    BookingDetailsResponseDTO getBookingForPayment(
            @PathVariable("bookingId") Long bookingId
    );

    @PostMapping("/api/bookings/internal/{bookingId}/confirm")
    BookingResponseDTO confirmBookingAfterPayment(
            @PathVariable("bookingId") Long bookingId
    );

    @PostMapping("/api/bookings/internal/{bookingId}/fail")
    BookingResponseDTO failBookingAfterPaymentFailure(
            @PathVariable("bookingId") Long bookingId
    );

}
