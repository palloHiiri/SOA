package com.fuzis.railbooking.orders.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "order_cart_items") @Getter @Setter @NoArgsConstructor
public class OrderCartItem {
    @Id @Column(name = "order_cart_item_id") private UUID id;
    @Column(name = "cart_item_id", nullable = false) private UUID cartItemId;
    @Column(name = "cart_item_position", nullable = false) private Integer cartItemPosition;
    @Column(name = "order_id", nullable = false) private UUID orderId;
    @Column(name = "ticket_id", nullable = false) private UUID ticketId;
    @Column(name = "passenger_id", nullable = false) private Long passengerId;
    @Column(name = "original_created_at", nullable = false) private OffsetDateTime originalCreatedAt;
    @Column(name = "removed_by_checkout", nullable = false) private boolean removedByCheckout;
    @Column(name = "removed_position") private Integer removedPosition;
    @Column(name = "restored_at") private OffsetDateTime restoredAt;
}
