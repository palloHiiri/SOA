package com.fuzis.railbooking.templator.entity;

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

@Entity @Table(name = "ticket_documents") @Getter @Setter @NoArgsConstructor
public class TicketDocument {
    @Id @Column(name = "document_id") private UUID id;
    @Column(name = "order_id", nullable = false, unique = true) private UUID orderId;
    @Column(name = "file_name", nullable = false, length = 180) private String fileName;
    @Column(name = "content_type", nullable = false, length = 80) private String contentType;
    @JdbcTypeCode(SqlTypes.VARBINARY) @Column(name = "content", nullable = false, columnDefinition = "bytea") private byte[] content;
    @Column(name = "ticket_count", nullable = false) private Integer ticketCount;
    @Column(name = "created_at", nullable = false) private OffsetDateTime createdAt;
}
