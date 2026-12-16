package com.fuzis.railbooking.clients.entity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fuzis.railbooking.clients.entity.DocumentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;

@Entity
@Table(name = "passenger_document")
public class PassengerDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "passenger_id", nullable = false, unique = true)
    private Passenger passenger;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_type_id", nullable = false)
    private DocumentType documentType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "document_data", nullable = false, columnDefinition = "jsonb")
    private JsonNode documentData;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected PassengerDocument() { }
    public PassengerDocument(Passenger passenger, DocumentType documentType, JsonNode documentData) {
        this.passenger = passenger;
        this.documentType = documentType;
        this.documentData = documentData;
    }
    public void replace(DocumentType documentType, JsonNode documentData) {
        this.documentType = documentType;
        this.documentData = documentData;
    }
    public Long getId() { return id; }
    public Passenger getPassenger() { return passenger; }
    public DocumentType getDocumentType() { return documentType; }
    public JsonNode getDocumentData() { return documentData; }
}
