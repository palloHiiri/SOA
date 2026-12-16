package com.fuzis.railbooking.booking.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingCancellationRepository extends JpaRepository<BookingCancellation, UUID> {
    @Modifying
    @Query(value = "insert into booking_order_cancellations (order_id, cancellation_event_id) values (:orderId, :eventId) on conflict (order_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("orderId") UUID orderId, @Param("eventId") UUID eventId);
}
