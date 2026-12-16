package com.fuzis.railbooking.orders.repository;

import com.fuzis.railbooking.orders.entity.OrderItemSnapshot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemSnapshotRepository extends JpaRepository<OrderItemSnapshot, UUID> {
    List<OrderItemSnapshot> findAllByOrderItemIdIn(List<UUID> orderItemIds);
}
