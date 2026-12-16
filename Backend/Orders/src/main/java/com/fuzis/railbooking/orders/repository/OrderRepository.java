package com.fuzis.railbooking.orders.repository;

import com.fuzis.railbooking.orders.entity.Order;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByClientIdAndIdempotencyKey(Long clientId, String idempotencyKey);
    Optional<Order> findByClientSubjectAndIdempotencyKey(String clientSubject, String idempotencyKey);
    Page<Order> findByClientSubject(String clientSubject, Pageable pageable);
    List<Order> findByStatusAndCreatedAtBefore(String status, OffsetDateTime createdAt, Pageable pageable);
}
