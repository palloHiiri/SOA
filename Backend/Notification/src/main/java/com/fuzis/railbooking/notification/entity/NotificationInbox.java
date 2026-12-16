package com.fuzis.railbooking.notification.entity;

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

@Entity @Table(name = "inbox_messages") @Getter @Setter @NoArgsConstructor
public class NotificationInbox {
    @Id @Column(name = "inbox_id") private UUID id;
    @Column(name = "event_id", nullable = false, unique = true) private UUID eventId;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @JdbcTypeCode(SqlTypes.JSON) @Column(nullable = false, columnDefinition = "jsonb") private JsonNode payload;
    @Column(name = "received_at", nullable = false) private OffsetDateTime receivedAt;
    @Column(name = "processing_state_id", nullable = false) private Integer processingStateId;
    @Column(nullable = false) private Integer attempts;
    @Column(name = "next_attempt_at", nullable = false) private OffsetDateTime nextAttemptAt;
    @Column(name = "locked_at") private OffsetDateTime lockedAt;
    @Column(name = "locked_by", length = 100) private String lockedBy;
    @Column(name = "processed_at") private OffsetDateTime processedAt;
    @Column(name = "last_error") private String lastError;
}
