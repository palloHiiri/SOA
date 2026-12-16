package com.fuzis.railbooking.clients.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "client_cart")
public class CartItem {
    @Id
    @Column(name = "cart_item_id", nullable = false)
    private UUID cartItemId;
    @Column(name = "client_id", nullable = false)
    private Long clientId;
    @Column(name = "ticket_id", nullable = false)
    private UUID ticketId;
    @Column(name = "passenger_id", nullable = false)
    private Long passengerId;
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
    protected CartItem() { }
    public CartItem(Long clientId, UUID ticketId, Long passengerId) {
        this(clientId, ticketId, passengerId, UUID.randomUUID(), null);
    }
    public CartItem(Long clientId, UUID ticketId, Long passengerId, UUID cartItemId, OffsetDateTime createdAt) {
        this.clientId = clientId;
        this.ticketId = ticketId;
        this.passengerId = passengerId;
        this.cartItemId = cartItemId;
        this.createdAt = createdAt;
    }
    @PrePersist
    void assignDefaults() {
        if (cartItemId == null) cartItemId = UUID.randomUUID();
        if (createdAt == null) createdAt = OffsetDateTime.now();
    }
    public UUID getCartItemId() { return cartItemId; }
    public Long getClientId() { return clientId; }
    public UUID getTicketId() { return ticketId; }
    public Long getPassengerId() { return passengerId; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
