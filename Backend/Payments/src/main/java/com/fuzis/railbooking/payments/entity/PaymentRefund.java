package com.fuzis.railbooking.payments.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(name = "payment_refunds")
public class PaymentRefund {
    @Id @Column(name = "payment_refund_id") private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "payment_transaction_id") private PaymentTransaction transaction;
    @Column(name = "provider_refund_id", length = 150) private String providerRefundId;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal amount;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(nullable = false, length = 24) private String status;
    @Column(nullable = false, length = 255) private String reason;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "completed_at") private OffsetDateTime completedAt;
    protected PaymentRefund() { }
    public PaymentRefund(PaymentTransaction transaction, String reason) {
        this.id = UUID.randomUUID(); this.transaction = transaction; this.amount = transaction.getAmount();
        this.idempotencyKey = "cancel-" + transaction.getId(); this.status = "SUCCEEDED"; this.reason = reason;
        this.providerRefundId = UUID.randomUUID().toString(); this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        this.completedAt = this.createdAt;
    }
}
