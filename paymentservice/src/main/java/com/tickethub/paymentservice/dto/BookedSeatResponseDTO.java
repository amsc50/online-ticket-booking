
package com.tickethub.paymentservice.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class BookedSeatResponseDTO {

    private Long showSeatId;
    private String seatNumber;
    private BigDecimal price;
}
