package com.fuzis.railbooking.clients.entity;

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
@Table(name = "cart_operations")
public class CartOperation {
    @Id
    @Column(name = "cart_operation_id")
    private UUID id;
    @Column(name = "client_id", nullable = false)
    private Long clientId;
    @Column(name = "order_id", nullable = false)
    private UUID orderId;
    @Column(name = "operation_type", nullable = false, length = 32)
    private String operationType;
    @Column(nullable = false, length = 20)
    private String status;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "request_payload", nullable = false, columnDefinition = "jsonb")
    private JsonNode requestPayload;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_payload", nullable = false, columnDefinition = "jsonb")
    private JsonNode resultPayload;
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
    @Column(name = "completed_at", nullable = false)
    private OffsetDateTime completedAt;
    protected CartOperation() { }
    public CartOperation(Long clientId, UUID orderId, String operationType, JsonNode request, JsonNode result) {
        this.id = UUID.randomUUID();
        this.clientId = clientId;
        this.orderId = orderId;
        this.operationType = operationType;
        this.status = "COMPLETED";
        this.requestPayload = request;
        this.resultPayload = result;
        this.createdAt = OffsetDateTime.now();
        this.completedAt = this.createdAt;
    }
    public JsonNode getRequestPayload() { return requestPayload; }
    public JsonNode getResultPayload() { return resultPayload; }
}
