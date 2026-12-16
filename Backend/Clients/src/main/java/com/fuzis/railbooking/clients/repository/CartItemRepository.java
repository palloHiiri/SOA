package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.CartItem;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItem, UUID> {
    List<CartItem> findAllByClientIdOrderByCreatedAtDesc(Long clientId);
    Optional<CartItem> findByCartItemIdAndClientId(UUID cartItemId, Long clientId);
    List<CartItem> findAllByClientIdAndCartItemIdIn(Long clientId, List<UUID> cartItemIds);
    boolean existsByClientIdAndTicketIdAndPassengerId(Long clientId, UUID ticketId, Long passengerId);
}
