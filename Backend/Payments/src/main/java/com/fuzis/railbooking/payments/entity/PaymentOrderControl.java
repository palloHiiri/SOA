package com.fuzis.railbooking.payments.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "payment_order_controls") @Getter @Setter @NoArgsConstructor
public class PaymentOrderControl {
    @Id @Column(name = "order_id") private UUID orderId;
    @Column(name = "cancellation_event_id", unique = true) private UUID cancellationEventId;
    @Column(name = "cancelled_at") private OffsetDateTime cancelledAt;
}
