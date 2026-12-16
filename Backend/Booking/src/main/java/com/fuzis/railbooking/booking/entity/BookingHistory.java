package com.fuzis.railbooking.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "booking_histories")
public class BookingHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "booking_history_id")
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_status_id", nullable = false)
    private BookingState status;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "change_reason_id", nullable = false)
    private ChangeReason reason;
    @Column(name = "change_date", nullable = false)
    private OffsetDateTime changeDate;
    @Column(name = "booking_order_id")
    private UUID orderId;

    protected BookingHistory() {}

    public UUID getId() { return id; }
    public Booking getBooking() { return booking; }
    public OffsetDateTime getChangeDate() { return changeDate; }
    public UUID getOrderId() { return orderId; }
    public BookingHistory(Booking booking, BookingState status, ChangeReason reason, OffsetDateTime changeDate, UUID orderId) {
        this.booking = booking;
        this.status = status;
        this.reason = reason;
        this.changeDate = changeDate;
        this.orderId = orderId;
    }
}
