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
@Table(name = "payment_transactions")
public class PaymentTransaction {
    @Id @Column(name = "payment_transaction_id") private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "payment_session_id") private PaymentSession session;
    @Column(name = "attempt_number", nullable = false) private int attemptNumber;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "provider_code", nullable = false, length = 40) private String providerCode = "SIMULATOR";
    @Column(name = "provider_transaction_id", length = 150) private String providerTransactionId;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal amount;
    @Column(name = "currency_code", nullable = false) private String currencyCode;
    @Column(nullable = false, length = 24) private String status;
    @Column(name = "failure_code", length = 80) private String failureCode;
    @Column(name = "failure_description", length = 500) private String failureDescription;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
    @Column(name = "completed_at") private OffsetDateTime completedAt;
    protected PaymentTransaction() { }
    public PaymentTransaction(PaymentSession session, int attemptNumber, String key, boolean success) {
        this.id = UUID.randomUUID(); this.session = session; this.attemptNumber = attemptNumber; this.idempotencyKey = key;
        this.amount = session.getAmount(); this.currencyCode = session.getCurrencyCode(); this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        this.status = success ? "SUCCEEDED" : "FAILED"; this.completedAt = this.createdAt;
        this.providerTransactionId = UUID.randomUUID().toString();
        if (!success) { this.failureCode = "SIMULATED_FAILURE"; this.failureDescription = "Платёж отклонён симулятором"; }
    }
    public UUID getId() { return id; }
    public BigDecimal getAmount() { return amount; }
    public boolean isSucceeded() { return "SUCCEEDED".equals(status); }
}
