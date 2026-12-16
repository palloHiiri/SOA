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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "rate_plan_versions")
@Getter
@Setter
@NoArgsConstructor
public class RatePlanVersion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "version_id")
    private Integer versionId;

    @Column(name = "rtpl_id", nullable = false)
    private Integer ratePlanId;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ticket_type_pricing", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> ticketTypePricing;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "benefit_type_pricing", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> benefitTypePricing;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "changed_by", nullable = false, length = 255)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt;
}
