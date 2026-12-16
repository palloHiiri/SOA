package com.fuzis.railbooking.payments.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "payment_sessions")
public class PaymentSession {
    @Id @Column(name = "payment_session_id") private UUID id;
    @Column(name = "order_id", nullable = false, unique = true) private UUID orderId;
    @Column(name = "client_id", nullable = false) private Long clientId;
    @Column(name = "client_subject", length = 255) private String clientSubject;
    @Column(name = "workflow_id", length = 100) private String workflowId;
    @Column(name = "task_ref_name", length = 100) private String taskRefName;
    @Column(name = "payment_task_ref_name", length = 100) private String paymentTaskRefName;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal amount;
    @Column(name = "currency_code", nullable = false, length = 3) private String currencyCode;
    @Column(nullable = false, length = 32) private String status;
    @Column(name = "expires_at", nullable = false) private OffsetDateTime expiresAt;
    @Column(name = "cancel_requested_at") private OffsetDateTime cancelRequestedAt;
    @Column(name = "cancelled_at") private OffsetDateTime cancelledAt;
    @Column(name = "expired_at") private OffsetDateTime expiredAt;
    @Column(name = "paid_at") private OffsetDateTime paidAt;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false) private OffsetDateTime updatedAt;
    @Version private long version;
    protected PaymentSession() { }
    public PaymentSession(UUID orderId, Long clientId, String clientSubject, String workflowId, String taskRefName, String paymentTaskRefName, BigDecimal amount, String currencyCode) {
        this.id = UUID.randomUUID(); this.orderId = orderId; this.clientId = clientId; this.clientSubject = clientSubject; this.workflowId = workflowId; this.taskRefName = taskRefName; this.paymentTaskRefName = paymentTaskRefName; this.amount = amount;
        this.currencyCode = currencyCode; this.status = "OPEN"; this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        this.updatedAt = this.createdAt; this.expiresAt = this.createdAt.plusMinutes(20);
    }
    public void paid(OffsetDateTime now) { status = "PAID"; paidAt = now; updatedAt = now; }
    public void cancelling(OffsetDateTime now) { status = "CANCELLING"; cancelRequestedAt = now; updatedAt = now; }
    public void cancelled(OffsetDateTime now) { status = "CANCELLED"; cancelledAt = now; expiredAt = null; updatedAt = now; }
    public void refunded(OffsetDateTime now) { status = "REFUNDED"; cancelledAt = now; updatedAt = now; }
    public void expired(OffsetDateTime now) { status = "EXPIRED"; expiredAt = now; updatedAt = now; }
    public UUID getId() { return id; } public UUID getOrderId() { return orderId; } public Long getClientId() { return clientId; } public String getClientSubject() { return clientSubject; } public String getWorkflowId() { return workflowId; } public String getTaskRefName() { return taskRefName; } public String getPaymentTaskRefName() { return paymentTaskRefName; }
    public BigDecimal getAmount() { return amount; } public String getCurrencyCode() { return currencyCode; }
    public String getStatus() { return status; } public OffsetDateTime getExpiresAt() { return expiresAt; }
    public OffsetDateTime getPaidAt() { return paidAt; }
}
