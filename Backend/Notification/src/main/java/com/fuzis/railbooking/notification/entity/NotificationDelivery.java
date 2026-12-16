package com.fuzis.railbooking.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "notification_deliveries") @Getter @Setter @NoArgsConstructor
public class NotificationDelivery {
    @Id @Column(name = "delivery_id") private UUID id;
    @Column(name = "order_id", nullable = false, unique = true) private UUID orderId;
    @Column(nullable = false, length = 254) private String recipient;
    @Column(name = "document_id", nullable = false) private UUID documentId;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "attempt_count", nullable = false) private Integer attemptCount;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "sent_at") private OffsetDateTime sentAt;
    @Column(name = "last_error") private String lastError;
}
