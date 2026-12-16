package com.fuzis.railbooking.orders.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name = "order_item_snapshots") @Getter @Setter @NoArgsConstructor
public class OrderItemSnapshot {
    @Id @Column(name = "order_item_id") private UUID orderItemId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "ticket_snapshot", nullable = false, columnDefinition = "jsonb") private JsonNode ticketSnapshot;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "pricing_snapshot", nullable = false, columnDefinition = "jsonb") private JsonNode pricingSnapshot;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
}
