package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentOrderControl;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOrderControlRepository extends JpaRepository<PaymentOrderControl, UUID> {
    @Modifying
    @Query(value = "insert into payment_order_controls (order_id) values (:orderId) on conflict (order_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("orderId") UUID orderId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PaymentOrderControl c where c.orderId = :orderId")
    Optional<PaymentOrderControl> findForUpdate(@Param("orderId") UUID orderId);
}
