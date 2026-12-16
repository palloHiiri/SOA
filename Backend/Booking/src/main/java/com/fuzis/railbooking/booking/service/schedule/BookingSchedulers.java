package com.fuzis.railbooking.booking.service.schedule;

import com.fuzis.railbooking.booking.entity.Booking;
import com.fuzis.railbooking.booking.entity.BookingHistory;
import com.fuzis.railbooking.booking.repository.BookingHistoryRepository;
import com.fuzis.railbooking.booking.repository.BookingRepository;
import com.fuzis.railbooking.booking.repository.BookingStateRepository;
import com.fuzis.railbooking.booking.repository.ChangeReasonRepository;
import com.fuzis.railbooking.booking.repository.InboxClaim;
import com.fuzis.railbooking.booking.repository.InboxMessageRepository;
import com.fuzis.railbooking.booking.repository.OutboxClaim;
import com.fuzis.railbooking.booking.repository.OutboxMessageRepository;
import com.fuzis.railbooking.booking.service.BookingEventProcessor;
import com.fuzis.railbooking.booking.service.InvalidBookingEventException;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.PublishOptions;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BookingSchedulers {
    private static final Logger log = LoggerFactory.getLogger(BookingSchedulers.class);
    private final InboxMessageRepository inbox;
    private final OutboxMessageRepository outbox;
    private final BookingEventProcessor processor;
    private final BookingRepository bookings;
    private final BookingHistoryRepository histories;
    private final BookingStateRepository states;
    private final ChangeReasonRepository reasons;
    private final Connection nats;
    private final SerializableTransactionExecutor transactions;
    private final String workerId = UUID.randomUUID().toString();
    private final int inboxBatch, outboxBatch, expiredBatch;
    private final long inboxLeaseMillis, outboxLeaseMillis;
    private final boolean natsEnabled;

    public BookingSchedulers(InboxMessageRepository inbox, OutboxMessageRepository outbox,
            BookingEventProcessor processor, Connection nats, BookingRepository bookings,
            BookingHistoryRepository histories, BookingStateRepository states, ChangeReasonRepository reasons,
            SerializableTransactionExecutor transactions,
            @Value("${booking.scheduler.inbox.batch-size:100}") int inboxBatch,
            @Value("${booking.scheduler.outbox.batch-size:100}") int outboxBatch,
            @Value("${booking.scheduler.expired-bookings.batch-size:100}") int expiredBatch,
            @Value("${booking.scheduler.inbox.lock-timeout:60s}") java.time.Duration inboxLease,
            @Value("${booking.scheduler.outbox.lock-timeout:60s}") java.time.Duration outboxLease,
            @Value("${booking.nats.enabled:true}") boolean natsEnabled) {
        this.inbox=inbox; this.outbox=outbox; this.processor=processor; this.nats=nats;
        this.bookings=bookings; this.histories=histories; this.states=states; this.reasons=reasons;
        this.transactions=transactions; this.inboxBatch=inboxBatch; this.outboxBatch=outboxBatch;
        this.expiredBatch=expiredBatch; this.inboxLeaseMillis=inboxLease.toMillis();
        this.outboxLeaseMillis=outboxLease.toMillis(); this.natsEnabled=natsEnabled;
    }

    @Scheduled(fixedDelayString = "${booking.scheduler.inbox.interval:10s}")
    void processInbox() {
        List<InboxClaim> rows = transactions.execute(() -> {
            inbox.releaseExpiredClaims(inboxLeaseMillis);
            return inbox.claim(inboxBatch, workerId);
        });
        for (InboxClaim row : rows) {
            try { processor.process(row.getId(), row.getEventType(), row.getPayload()); }
            catch (Exception exception) {
                boolean terminal = exception instanceof InvalidBookingEventException || row.getAttempts() >= 10;
                int state = terminal ? 5 : 4;
                transactions.execute(() -> inbox.markFailedAttempt(row.getId(), state, truncate(exception.getMessage())));
                if (exception instanceof InvalidBookingEventException) {
                    log.warn("Inbox event {} was rejected: {}", row.getId(), exception.getMessage());
                } else if (terminal) {
                    log.error("Inbox event {} reached the retry limit: {}", row.getId(), exception.getMessage(), exception);
                } else {
                    log.warn("Inbox event {} processing failed; it will be retried (attempt {})",
                        row.getId(), row.getAttempts(), exception);
                }
            }
        }
    }

    @Scheduled(fixedDelayString = "${booking.scheduler.outbox.interval:10s}")
    void publishOutbox() {
        if (!natsEnabled) return;
        List<OutboxClaim> rows = transactions.execute(() -> {
            outbox.releaseExpiredClaims(outboxLeaseMillis);
            return outbox.claim(outboxBatch, workerId);
        });
        try {
            JetStream js=nats.jetStream();
            for (OutboxClaim row : rows) {
                try {
                    js.publish(row.getSubject(), row.getPayload().getBytes(StandardCharsets.UTF_8),
                        PublishOptions.builder().messageId(row.getEventId().toString()).build());
                    transactions.execute(() -> outbox.markPublished(row.getId()));
                } catch (Exception exception) {
                    int state=row.getAttempts() >= 10 ? 5 : 4;
                    transactions.execute(() -> outbox.markFailedAttempt(row.getId(), state, truncate(exception.getMessage())));
                    log.error("Outbox event {} publishing failed", row.getId(), exception);
                }
            }
        } catch (Exception exception) { log.error("Could not access NATS JetStream", exception); }
    }

    @Scheduled(fixedDelayString = "${booking.scheduler.expired-bookings.interval:10s}")
    void releaseExpiredLocks() {
        transactions.execute(() -> {
            List<Booking> expired=bookings.findExpiredForUpdate(expiredBatch);
            if (expired.isEmpty()) return null;

            var free=states.findByCode("FREE").orElse(null);
            var timeout=reasons.findByCode("LOCK_TIMEOUT").orElse(null);
            if (free == null || timeout == null) {
                log.warn("Cannot release {} expired booking locks: required reference data is missing (FREE={}, LOCK_TIMEOUT={})",
                    expired.size(), free != null, timeout != null);
                return null;
            }

            OffsetDateTime now=OffsetDateTime.now(ZoneOffset.UTC);
            for (Booking booking : expired) {
                if (!"LOCKED".equals(booking.getLastStatus().getCode()) || booking.getLockExpiresAt()==null || booking.getLockExpiresAt().isAfter(now)) continue;
                UUID orderId=histories.findFirstByBooking_IdAndReason_CodeOrderByChangeDateDescIdDesc(booking.getId(), "BOOKING_ORDER")
                    .map(BookingHistory::getOrderId).orElse(null);
                booking.setLastStatus(free); booking.setLockExpiresAt(null); booking.setUpdatedAt(now);
                histories.save(new BookingHistory(booking, free, timeout, now, orderId));
            }
            bookings.saveAll(expired);
            return null;
        });
    }

    private String truncate(String value) { if (value==null) return "Unknown error"; return value.length()>2000 ? value.substring(0,2000) : value; }
}
