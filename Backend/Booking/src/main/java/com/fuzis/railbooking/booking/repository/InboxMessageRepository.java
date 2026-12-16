package com.fuzis.railbooking.booking.repository;

import com.fuzis.railbooking.booking.entity.InboxMessage;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InboxMessageRepository extends JpaRepository<InboxMessage, UUID> {
    @Modifying
    @Query(value = "insert into inbox_messages (inbox_id, event_id, event_type, payload, processing_state_id) values (:id, :eventId, :eventType, cast(:payload as jsonb), 1) on conflict (event_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("eventId") UUID eventId, @Param("eventType") String eventType, @Param("payload") String payload);

    @Modifying @Query(value = "update inbox_messages set processing_state_id = 4, locked_at = null, locked_by = null where processing_state_id = 2 and locked_at < now() - (:leaseMillis * interval '1 millisecond')", nativeQuery = true)
    int releaseExpiredClaims(@Param("leaseMillis") long leaseMillis);

    @Query(value = """
        with picked as (
          select inbox_id from inbox_messages
          where processing_state_id in (1,4) and next_attempt_at <= now()
          order by received_at limit :batchSize for update skip locked
        )
        update inbox_messages i set processing_state_id=2, locked_at=now(), locked_by=:worker, attempts=attempts+1
        from picked where i.inbox_id=picked.inbox_id
        returning i.inbox_id as id, i.event_type as "eventType", i.payload::text as payload, i.attempts as attempts
        """, nativeQuery = true)
    List<InboxClaim> claim(@Param("batchSize") int batchSize, @Param("worker") String worker);

    @Modifying @Query(value = "update inbox_messages set processing_state_id=3, processed_at=now(), locked_at=null, locked_by=null, last_error=null where inbox_id=:id", nativeQuery = true)
    int markProcessed(@Param("id") UUID id);

    @Modifying @Query(value = "update inbox_messages set processing_state_id=:state, next_attempt_at=now()+interval '30 seconds', locked_at=null, locked_by=null, last_error=:error where inbox_id=:id and processing_state_id=2", nativeQuery = true)
    int markFailedAttempt(@Param("id") UUID id, @Param("state") int state, @Param("error") String error);
}
