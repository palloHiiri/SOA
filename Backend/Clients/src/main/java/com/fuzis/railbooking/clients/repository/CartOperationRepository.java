package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.CartOperation;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartOperationRepository extends JpaRepository<CartOperation, UUID> {
    Optional<CartOperation> findByClientIdAndOrderIdAndOperationType(Long clientId, UUID orderId, String operationType);
}
