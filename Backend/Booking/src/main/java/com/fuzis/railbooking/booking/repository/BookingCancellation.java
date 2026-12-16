package com.fuzis.railbooking.booking.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "booking_order_cancellations")
public class BookingCancellation {
    @Id
    @Column(name = "order_id")
    private UUID orderId;
    protected BookingCancellation() { }
}
