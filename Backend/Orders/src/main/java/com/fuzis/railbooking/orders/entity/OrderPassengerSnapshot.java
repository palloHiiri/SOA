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

@Entity @Table(name = "order_passenger_snapshots") @Getter @Setter @NoArgsConstructor
public class OrderPassengerSnapshot {
    @Id @Column(name = "passenger_snapshot_id") private UUID id;
    @Column(name = "order_id", nullable = false) private UUID orderId;
    @Column(name = "source_passenger_id", nullable = false) private Long sourcePassengerId;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "passenger_data", nullable = false, columnDefinition = "jsonb") private JsonNode passengerData;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "document_data", nullable = false, columnDefinition = "jsonb") private JsonNode documentData;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
}
