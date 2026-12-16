package com.fuzis.railbooking.booking.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "outbox_messages")
public class OutboxMessage {
    @Id @Column(name = "outbox_id") private UUID id;
    @Column(name = "event_id", nullable = false, unique = true) private UUID eventId;
    @Column(name = "subject", nullable = false) private String subject;
    @Column(name = "event_type", nullable = false) private String eventType;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "payload", nullable = false, columnDefinition = "jsonb") private JsonNode payload;
    @Column(name = "created_at") private OffsetDateTime createdAt;
    @Column(name = "processing_state_id") private Integer processingStateId;
    @Column(name = "attempts") private Integer attempts;
    @Column(name = "next_attempt_at") private OffsetDateTime nextAttemptAt;
    @Column(name = "locked_at") private OffsetDateTime lockedAt;
    @Column(name = "locked_by") private String lockedBy;
    @Column(name = "published_at") private OffsetDateTime publishedAt;
    @Column(name = "last_error") private String lastError;
    protected OutboxMessage() {}
    public OutboxMessage(UUID id, UUID eventId, String subject, String eventType, JsonNode payload) {
        this.id=id; this.eventId=eventId; this.subject=subject; this.eventType=eventType;
        this.payload=payload; this.processingStateId=1; this.attempts=0;
        this.createdAt=OffsetDateTime.now(); this.nextAttemptAt=this.createdAt;
    }
}
