package com.fuzis.railbooking.templator.repository;

import com.fuzis.railbooking.templator.entity.TicketDocument;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketDocumentRepository extends JpaRepository<TicketDocument, UUID> {
    Optional<TicketDocument> findByOrderId(UUID orderId);
}
