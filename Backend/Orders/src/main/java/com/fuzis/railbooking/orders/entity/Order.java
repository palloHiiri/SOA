package com.fuzis.railbooking.orders.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
public class Order {
    @Id @Column(name = "order_id") private UUID id;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "client_subject", nullable = false, length = 255) private String clientSubject;
    @Column(name = "notification_email", nullable = false, length = 254) private String notificationEmail;
    @Column(nullable = false, length = 32) private String status;
    @Column(name = "fulfillment_status", nullable = false, length = 32) private String fulfillmentStatus;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "client_snapshot", nullable = false, columnDefinition = "jsonb") private JsonNode clientSnapshot;
    @JdbcTypeCode(SqlTypes.JSON) @Column(name = "fulfillment_data", nullable = false, columnDefinition = "jsonb") private JsonNode fulfillmentData;
    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4) private BigDecimal totalAmount;
    @Column(name = "currency_code", nullable = false, length = 3) private String currencyCode;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "request_hash", nullable = false, length = 64) private String requestHash;
    @Column(name = "workflow_id", length = 100) private String workflowId;
    @Column(name = "fulfillment_workflow_id", length = 100) private String fulfillmentWorkflowId;
    @Column(name = "payment_session_id") private UUID paymentSessionId;
    @Column(name = "failure_code", length = 80) private String failureCode;
    @Column(name = "failure_description", length = 500) private String failureDescription;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false) private OffsetDateTime updatedAt;
    @Column(name = "booking_success_at") private OffsetDateTime bookingSuccessAt;
    @Column(name = "completed_at") private OffsetDateTime completedAt;
    @Version @Column(nullable = false) private Long version;
}
