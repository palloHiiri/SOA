package com.fuzis.railbooking.payments.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_messages")
public class PaymentOutbox {
    @Id @Column(name = "outbox_id") private UUID id;
    @Column(name = "event_id", nullable = false, unique = true) private UUID eventId;
    @Column(nullable = false, length = 200) private String subject;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private JsonNode payload;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "processing_state_id", nullable = false) private Integer state = 1;
    protected PaymentOutbox() { }
    public PaymentOutbox(UUID eventId, String subject, String eventType, JsonNode payload) {
        this.id = UUID.randomUUID(); this.eventId = eventId; this.subject = subject; this.eventType = eventType;
        this.payload = payload; this.createdAt = OffsetDateTime.now();
    }
}
