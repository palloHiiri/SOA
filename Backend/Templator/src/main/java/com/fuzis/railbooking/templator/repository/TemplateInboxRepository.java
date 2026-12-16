package com.fuzis.railbooking.templator.repository;

import com.fuzis.railbooking.templator.entity.TemplateInbox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TemplateInboxRepository extends JpaRepository<TemplateInbox, UUID> {
    interface StoredMessage { UUID getId(); Integer getProcessingStateId(); Integer getAttempts(); String getPayload(); }
    @Query(value = "select inbox_id as id, processing_state_id as \"processingStateId\", attempts, payload::text as payload from inbox_messages where event_id=:eventId", nativeQuery = true)
    Optional<StoredMessage> findMessageByEventId(@Param("eventId") UUID eventId);
    @Modifying @Query(value = "insert into inbox_messages (inbox_id,event_id,event_type,payload,processing_state_id) values (:id,:eventId,:eventType,cast(:payload as jsonb),1) on conflict (event_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("eventId") UUID eventId, @Param("eventType") String eventType, @Param("payload") String payload);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=2,locked_at=now(),locked_by=:worker,attempts=attempts+1 where inbox_id=:id and next_attempt_at<=now() and (processing_state_id in (1,4) or (processing_state_id=2 and locked_at<now()-interval '240 seconds'))", nativeQuery = true)
    int claim(@Param("id") UUID id, @Param("worker") String worker);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=3,processed_at=now(),locked_at=null,locked_by=null,last_error=null where inbox_id=:id", nativeQuery = true)
    int markProcessed(@Param("id") UUID id);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=:state,next_attempt_at=now()+(:delaySeconds * interval '1 second'),locked_at=null,locked_by=null,last_error=:error where inbox_id=:id", nativeQuery = true)
    int markRetry(@Param("id") UUID id, @Param("state") int state, @Param("delaySeconds") long delaySeconds, @Param("error") String error);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=5,processed_at=now(),locked_at=null,locked_by=null,last_error=:error where inbox_id=:id", nativeQuery = true)
    int markFailed(@Param("id") UUID id, @Param("error") String error);
    @Modifying @Query(value = "update inbox_messages set processing_state_id=4,locked_at=null,locked_by=null,next_attempt_at=now() where processing_state_id=2 and locked_at < now()-interval '240 seconds'", nativeQuery = true)
    int releaseStaleClaims();
    @Query(value = "with picked as (select inbox_id from inbox_messages where processing_state_id in (1,4) and next_attempt_at<=now() order by received_at limit :limit for update skip locked) update inbox_messages i set processing_state_id=2,locked_at=now(),locked_by=:worker,attempts=attempts+1 from picked where i.inbox_id=picked.inbox_id returning i.inbox_id as id,i.event_id as \"eventId\",i.payload::text as payload,i.attempts as attempts", nativeQuery = true)
    List<TemplateInboxClaim> claim(@Param("limit") int limit, @Param("worker") String worker);
}
