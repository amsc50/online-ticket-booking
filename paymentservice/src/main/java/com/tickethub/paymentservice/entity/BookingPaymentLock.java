
package com.tickethub.paymentservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "booking_payment_locks")
@Getter
@Setter
@NoArgsConstructor
public class BookingPaymentLock {

    @Id
    @Column(name = "booking_id")
    private Long bookingId;
}
