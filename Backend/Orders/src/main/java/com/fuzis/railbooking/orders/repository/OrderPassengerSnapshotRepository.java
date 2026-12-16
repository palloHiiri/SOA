package com.fuzis.railbooking.orders.repository;

import com.fuzis.railbooking.orders.entity.OrderPassengerSnapshot;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderPassengerSnapshotRepository extends JpaRepository<OrderPassengerSnapshot, UUID> {
    List<OrderPassengerSnapshot> findAllByOrderId(UUID orderId);
}
