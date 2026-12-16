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
@Table(name = "inbox_messages")
public class PaymentInbox {
    @Id @Column(name = "inbox_id") private UUID id;
    @Column(name = "event_id", nullable = false, unique = true) private UUID eventId;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private JsonNode payload;
    @Column(name = "received_at") private OffsetDateTime receivedAt;
    @Column(name = "processing_state_id") private Integer processingStateId;
    @Column(name = "attempts") private Integer attempts;
    @Column(name = "next_attempt_at") private OffsetDateTime nextAttemptAt;
    @Column(name = "locked_at") private OffsetDateTime lockedAt;
    @Column(name = "locked_by", length = 100) private String lockedBy;
    @Column(name = "processed_at") private OffsetDateTime processedAt;
    @Column(name = "last_error") private String lastError;
    protected PaymentInbox() { }
    public UUID getId() { return id; }
    public Integer getProcessingStateId() { return processingStateId; }
    public Integer getAttempts() { return attempts; }
    public String getEventType() { return eventType; }
}
