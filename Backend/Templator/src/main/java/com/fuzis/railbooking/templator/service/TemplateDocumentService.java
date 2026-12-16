package com.fuzis.railbooking.templator.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.templator.entity.TicketDocument;
import com.fuzis.railbooking.templator.repository.TicketDocumentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class TemplateDocumentService {
    private final TicketDocumentRepository documents;
    private final SerializableTransactionExecutor transactions;
    private final TicketPdfGenerator generator;

    public TemplateDocumentService(TicketDocumentRepository documents, SerializableTransactionExecutor transactions,
            TicketPdfGenerator generator) {
        this.documents = documents;
        this.transactions = transactions;
        this.generator = generator;
    }

    public TicketDocument generate(JsonNode payload) {
        UUID orderId = parseOrderId(payload);
        TicketDocument existing = transactions.execute(() -> documents.findByOrderId(orderId).orElse(null));
        if (existing != null) return existing;

        byte[] content = generator.generate(payload);
        UUID documentId = UUID.nameUUIDFromBytes(("railbooking-ticket-pdf:" + orderId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        try {
            return transactions.execute(() -> {
                TicketDocument current = documents.findByOrderId(orderId).orElse(null);
                if (current != null) return current;
                TicketDocument document = new TicketDocument();
                document.setId(documentId);
                document.setOrderId(orderId);
                document.setFileName("order-" + orderId + "-tickets.pdf");
                document.setContentType("application/pdf");
                document.setContent(content);
                document.setTicketCount(payload.path("ticketSnapshots").size());
                document.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
                return documents.saveAndFlush(document);
            });
        } catch (DataIntegrityViolationException exception) {
            return transactions.execute(() -> documents.findByOrderId(orderId).orElseThrow(() -> exception));
        }
    }

    public TicketDocument get(UUID documentId) {
        return transactions.execute(() -> documents.findById(documentId).orElseThrow(() -> new java.util.NoSuchElementException("Document not found")));
    }

    private UUID parseOrderId(JsonNode payload) {
        try { return UUID.fromString(payload.path("orderId").asText()); }
        catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid orderId", exception); }
    }
}
