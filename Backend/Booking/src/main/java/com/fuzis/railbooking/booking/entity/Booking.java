package com.fuzis.railbooking.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    @Column(name = "booking_id")
    private UUID id;
    @Column(name = "ticket_id", nullable = false, unique = true)
    private UUID ticketId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_status_id", nullable = false)
    private BookingState lastStatus;
    @Column(name = "lock_expires_at")
    private OffsetDateTime lockExpiresAt;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Booking() {}

    public Booking(UUID id, UUID ticketId, BookingState lastStatus, OffsetDateTime now) {
        this.id = id;
        this.ticketId = ticketId;
        this.lastStatus = lastStatus;
        this.createdAt = now;
        this.updatedAt = now;
    }
    public UUID getId() { return id; }
    public UUID getTicketId() { return ticketId; }
    public BookingState getLastStatus() { return lastStatus; }
    public OffsetDateTime getLockExpiresAt() { return lockExpiresAt; }
    public void setLastStatus(BookingState state) { lastStatus = state; }
    public void setLockExpiresAt(OffsetDateTime value) { lockExpiresAt = value; }
    public void setUpdatedAt(OffsetDateTime value) { updatedAt = value; }
}
