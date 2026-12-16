package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentOutbox;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentOutboxRepository extends JpaRepository<PaymentOutbox, UUID> {
    @Modifying @Query(value = "update outbox_messages set processing_state_id=4, locked_at=null, locked_by=null where processing_state_id=2 and locked_at < now()-(:leaseMillis * interval '1 millisecond')", nativeQuery = true)
    int releaseExpiredClaims(@Param("leaseMillis") long leaseMillis);
    @Query(value = "with picked as (select outbox_id from outbox_messages where processing_state_id in (1,4) and next_attempt_at <= now() order by created_at limit :limit for update skip locked) update outbox_messages o set processing_state_id=2, locked_at=now(), locked_by=:worker, attempts=attempts+1 from picked where o.outbox_id=picked.outbox_id returning o.outbox_id as id, o.event_id as \"eventId\", o.subject as subject, o.payload::text as payload, o.attempts as attempts", nativeQuery = true)
    List<PaymentOutboxClaim> claim(@Param("limit") int limit, @Param("worker") String worker);
    @Modifying @Query(value = "update outbox_messages set processing_state_id=3, published_at=now(), locked_at=null, locked_by=null, last_error=null where outbox_id=:id", nativeQuery = true)
    int markPublished(@Param("id") UUID id);
    @Modifying @Query(value = "update outbox_messages set processing_state_id=:state, next_attempt_at=now()+interval '30 seconds', locked_at=null, locked_by=null, last_error=:error where outbox_id=:id", nativeQuery = true)
    int markFailedAttempt(@Param("id") UUID id, @Param("state") int state, @Param("error") String error);

    /**
     * Releases a claimed result event without consuming a retry attempt while its
     * Conductor async-completion target has not been scheduled yet.
     */
    @Modifying @Query(value = "update outbox_messages set processing_state_id=4, attempts=greatest(attempts-1, 0), next_attempt_at=now()+interval '2 seconds', locked_at=null, locked_by=null, last_error='Waiting for Conductor async task to become active' where outbox_id=:id", nativeQuery = true)
    int deferUntilConductorTaskReady(@Param("id") UUID id);
}
