package com.fuzis.railbooking.booking.repository;

import com.fuzis.railbooking.booking.entity.Booking;
import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "insert into bookings (booking_id, ticket_id, last_status_id) values (:bookingId, :ticketId, :stateId) on conflict (ticket_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@org.springframework.data.repository.query.Param("bookingId") UUID bookingId, @org.springframework.data.repository.query.Param("ticketId") UUID ticketId, @org.springframework.data.repository.query.Param("stateId") Integer stateId);

    @Query(value = "select b.* from bookings b where b.last_status_id=2 and b.lock_expires_at <= now() order by b.lock_expires_at, b.ticket_id limit :batchSize for update skip locked", nativeQuery = true)
    List<Booking> findExpiredForUpdate(@Param("batchSize") int batchSize);
    @Query("select b from Booking b join fetch b.lastStatus where b.ticketId in :ticketIds order by b.ticketId")
    List<Booking> findAllByTicketIds(@Param("ticketIds") List<UUID> ticketIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.ticketId in :ticketIds order by b.ticketId")
    List<Booking> findAllByTicketIdsForUpdate(@Param("ticketIds") List<UUID> ticketIds);
}
