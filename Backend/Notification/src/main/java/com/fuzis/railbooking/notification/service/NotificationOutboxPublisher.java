package com.fuzis.railbooking.notification.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.notification.repository.NotificationOutboxRepository;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.PublishOptions;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationOutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxPublisher.class);
    private final Connection connection;
    private final NotificationOutboxRepository outbox;
    private final SerializableTransactionExecutor transactions;
    private final boolean enabled;
    private final String worker = UUID.randomUUID().toString();

    public NotificationOutboxPublisher(Connection connection, NotificationOutboxRepository outbox,
            SerializableTransactionExecutor transactions, @Value("${notification.nats.enabled:true}") boolean enabled) {
        this.connection = connection; this.outbox = outbox; this.transactions = transactions; this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${notification.scheduler.outbox-interval:2s}")
    void publish() {
        if (!enabled) return;
        List<NotificationOutboxRepository.Claim> rows = transactions.execute(() -> {
            outbox.releaseStaleClaims();
            return outbox.claim(50, worker);
        });
        try {
            JetStream js = connection.jetStream();
            for (NotificationOutboxRepository.Claim row : rows) {
                try {
                    js.publish(row.getSubject(), row.getPayload().getBytes(StandardCharsets.UTF_8),
                        PublishOptions.builder().messageId(row.getEventId().toString()).build());
                    transactions.execute(() -> outbox.markPublished(row.getId()));
                } catch (Exception exception) {
                    int attempts = row.getAttempts() == null ? 1 : row.getAttempts();
                    int state = attempts >= 12 ? 5 : 4;
                    transactions.execute(() -> outbox.markFailedAttempt(row.getId(), state,
                        Math.min(300, attempts * 5L), exception.getClass().getSimpleName()));
                    log.error("Could not publish Notification result event {}", row.getEventId(), exception);
                }
            }
        } catch (Exception exception) {
            log.error("Could not access Notification JetStream", exception);
        }
    }
}
