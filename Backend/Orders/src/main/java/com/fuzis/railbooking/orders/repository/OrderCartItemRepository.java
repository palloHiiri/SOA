package com.fuzis.railbooking.orders.repository;

import com.fuzis.railbooking.orders.entity.OrderCartItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderCartItemRepository extends JpaRepository<OrderCartItem, UUID> {
    List<OrderCartItem> findAllByOrderId(UUID orderId);
}
