package com.fuzis.railbooking.orders.repository;

import com.fuzis.railbooking.orders.entity.OrderOutbox;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderOutboxRepository extends JpaRepository<OrderOutbox, UUID> {
    java.util.Optional<OrderOutbox> findByEventId(UUID eventId);
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(value = "update outbox_messages set processing_state_id=4, locked_at=null, locked_by=null, next_attempt_at=now() where processing_state_id=2 and locked_at < now() - interval '60 seconds'", nativeQuery = true)
    int releaseStaleClaims();
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from OrderOutbox m where m.processingStateId in (1,4) and m.nextAttemptAt <= :now order by m.createdAt")
    List<OrderOutbox> claim(@Param("now") OffsetDateTime now, org.springframework.data.domain.Pageable pageable);
}
