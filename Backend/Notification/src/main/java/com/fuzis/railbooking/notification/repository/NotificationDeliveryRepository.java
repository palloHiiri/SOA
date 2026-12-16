package com.fuzis.railbooking.notification.repository;

import com.fuzis.railbooking.notification.entity.NotificationDelivery;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, UUID> {
    Optional<NotificationDelivery> findByOrderId(UUID orderId);
}
