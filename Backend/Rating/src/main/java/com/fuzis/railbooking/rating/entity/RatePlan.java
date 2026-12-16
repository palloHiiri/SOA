package com.fuzis.railbooking.rating.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "rate_plan")
@Getter
@Setter
@NoArgsConstructor
public class RatePlan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "rtpl_id")
    private Integer ratePlanId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ticket_type_pricing", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> ticketTypePricing;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "benefit_type_pricing", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> benefitTypePricing;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
