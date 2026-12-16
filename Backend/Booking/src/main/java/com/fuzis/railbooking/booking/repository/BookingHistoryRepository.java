package com.fuzis.railbooking.booking.repository;

import com.fuzis.railbooking.booking.entity.BookingHistory;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingHistoryRepository extends JpaRepository<BookingHistory, UUID> {
    boolean existsByOrderIdAndBooking_IdAndReason_Code(UUID orderId, UUID bookingId, String reasonCode);
    Optional<BookingHistory> findFirstByBooking_IdAndReason_CodeOrderByChangeDateDescIdDesc(UUID bookingId, String reasonCode);
}
