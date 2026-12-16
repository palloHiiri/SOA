package com.fuzis.railbooking.tickets.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "tickets")
public class Ticket {
    @Id
    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;

    @Column(name = "trip_id", nullable = false)
    private Long tripId;

    @Column(name = "carriage_id", nullable = false)
    private Long carriageId;

    @Column(name = "carriage_seat_id", nullable = false)
    private Integer carriageSeatId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_type_id", nullable = false)
    private TicketType ticketType;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Ticket() { }
    public Ticket(UUID ticketId, Long tripId, Long carriageId, Integer seatId, TicketType type) {
        this.ticketId=ticketId; this.tripId=tripId; this.carriageId=carriageId;
        this.carriageSeatId=seatId; this.ticketType=type;
    }

    public UUID getTicketId() { return ticketId; }
    public Long getTripId() { return tripId; }
    public Long getCarriageId() { return carriageId; }
    public Integer getCarriageSeatId() { return carriageSeatId; }
    public TicketType getTicketType() { return ticketType; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
