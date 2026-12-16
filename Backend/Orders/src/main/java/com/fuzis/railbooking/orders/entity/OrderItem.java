package com.fuzis.railbooking.orders.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "order_items") @Getter @Setter @NoArgsConstructor
public class OrderItem {
    @Id @Column(name = "order_item_id") private UUID id;
    @Column(name = "order_id", nullable = false) private UUID orderId;
    @Column(name = "ticket_id", nullable = false) private UUID ticketId;
    @Column(name = "source_passenger_id", nullable = false) private Long sourcePassengerId;
    @Column(name = "passenger_snapshot_id", nullable = false) private UUID passengerSnapshotId;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal price;
    @Column(name = "currency_code", nullable = false, length = 3) private String currencyCode;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
}
