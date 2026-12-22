package com.tickethub.paymentservice.dto;

import com.tickethub.paymentservice.entity.BookingStatus;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
public class BookingResponseDTO {

    private Long bookingId;
    private Long userId;
    private Long showId;
    private List<BookedSeatResponseDTO> seats;
    private BigDecimal totalAmount;
    private BookingStatus status;
    private LocalDateTime expiresAt;
}