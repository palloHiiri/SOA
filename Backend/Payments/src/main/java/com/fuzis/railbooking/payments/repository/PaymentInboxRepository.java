package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentInbox;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentInboxRepository extends JpaRepository<PaymentInbox, UUID> {
    Optional<PaymentInbox> findByEventId(UUID eventId);
    @Query(value = "select inbox_id as id, processing_state_id as \"processingStateId\", attempts as attempts, payload::text as payload from inbox_messages where event_id=:eventId", nativeQuery = true)
    Optional<PaymentInboxMessage> findMessageByEventId(@Param("eventId") UUID eventId);
    @Modifying @Query(value = "insert into inbox_messages (inbox_id, event_id, event_type, payload, processing_state_id) values (:id, :eventId, :eventType, cast(:payload as jsonb), 1) on conflict (event_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("eventId") UUID eventId, @Param("eventType") String eventType, @Param("payload") String payload);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=3, processed_at=now(), locked_at=null, locked_by=null, last_error=null where inbox_id=:id", nativeQuery = true)
    int markProcessed(@Param("id") UUID id);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=:state, attempts=attempts+1, next_attempt_at=now()+interval '30 seconds', locked_at=null, locked_by=null, last_error=:error where inbox_id=:id", nativeQuery = true)
    int markFailedAttempt(@Param("id") UUID id, @Param("state") int state, @Param("error") String error);
}
