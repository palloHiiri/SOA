package com.fuzis.railbooking.templator.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.templator.entity.TemplateOutbox;
import com.fuzis.railbooking.templator.repository.TemplateInboxRepository;
import com.fuzis.railbooking.templator.repository.TemplateInboxRepository.StoredMessage;
import com.fuzis.railbooking.templator.repository.TemplateOutboxRepository;
import com.fuzis.railbooking.templator.entity.TicketDocument;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.JetStreamSubscription;
import io.nats.client.Message;
import io.nats.client.PullSubscribeOptions;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TemplateNatsWorker {
    private static final Logger log = LoggerFactory.getLogger(TemplateNatsWorker.class);
    private final Connection connection;
    private final TemplateDocumentService documents;
    private final TemplateInboxRepository inbox;
    private final TemplateOutboxRepository outbox;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;
    private final boolean enabled;
    private final List<JetStreamSubscription> subscriptions = new ArrayList<>();
    private final String worker = UUID.randomUUID().toString();

    public TemplateNatsWorker(Connection connection, TemplateDocumentService documents, TemplateInboxRepository inbox,
            TemplateOutboxRepository outbox, SerializableTransactionExecutor transactions, ObjectMapper mapper,
            @Value("${templator.nats.enabled:true}") boolean enabled) {
        this.connection = connection; this.documents = documents; this.inbox = inbox; this.outbox = outbox;
        this.transactions = transactions; this.mapper = mapper; this.enabled = enabled;
    }

    @PostConstruct
    void bind() {
        if (!enabled) return;
        try {
            JetStream js = connection.jetStream();
            subscriptions.add(js.subscribe(null, PullSubscribeOptions.bind("RAILWAY_EVENTS", "TEMPLATE_FULFILLMENT_REQUESTS")));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not bind Templator JetStream consumer TEMPLATE_FULFILLMENT_REQUESTS", exception);
        }
    }

    @Scheduled(fixedDelayString = "${templator.scheduler.inbox-interval:2s}")
    void receive() {
        if (!enabled || subscriptions.isEmpty()) return;
        for (JetStreamSubscription subscription : subscriptions) {
            try {
                for (Message message : subscription.fetch(5, Duration.ofMillis(300))) process(message);
            } catch (Exception exception) {
                log.warn("Could not receive Templator NATS messages", exception);
            }
        }
    }

    private long retryDelaySeconds(int attempts) {
        return Math.min(300L, 5L * (1L << Math.max(0, Math.min(attempts - 1, 6))));
    }

    private void process(Message message) {
        JsonNode envelope;
        UUID eventId;
        String eventType;
        String raw = new String(message.getData(), StandardCharsets.UTF_8);
        try {
            envelope = mapper.readTree(message.getData());
            eventId = UUID.fromString(envelope.path("eventId").asText());
            eventType = envelope.path("eventType").asText();
            if (!"GenerateTicketDocuments".equals(eventType) || !envelope.path("payload").isObject()
                    || envelope.path("workflowInstanceId").asText().isBlank()) {
                throw new IllegalArgumentException("Invalid Templator command envelope");
            }
        } catch (Exception invalid) {
            log.warn("Discarding invalid Templator command: {}", invalid.getMessage());
            message.ack();
            return;
        }

        StoredMessage stored;
        try {
            UUID incomingEventId = eventId;
            transactions.execute(() -> inbox.insertIfAbsent(UUID.randomUUID(), incomingEventId, eventType, raw));
            stored = transactions.execute(() -> inbox.findMessageByEventId(incomingEventId).orElseThrow());
        } catch (Exception exception) {
            log.error("Could not persist Templator Inbox message {}; it will be redelivered", eventId, exception);
            return;
        }
        if (stored.getProcessingStateId() == 3 || stored.getProcessingStateId() == 5) {
            message.ack();
            return;
        }
        UUID inboxId = stored.getId();
        int claimed = transactions.execute(() -> inbox.claim(inboxId, worker));
        if (claimed == 0) return;
        StoredMessage processing = transactions.execute(() -> inbox.findMessageByEventId(eventId).orElseThrow());

        try {
            JsonNode command = mapper.readTree(processing.getPayload());
            JsonNode payload = command.path("payload");
            validate(payload);
            TicketDocument document = documents.generate(payload);
            transactions.execute(() -> {
                saveResult(command, true, List.of(document.getId().toString()), null);
                inbox.markProcessed(inboxId);
                return null;
            });
            message.ack();
        } catch (IllegalArgumentException invalid) {
            try {
                transactions.execute(() -> {
                    saveResult(envelope, false, List.of(), "INVALID_FULFILLMENT_REQUEST");
                    inbox.markFailed(inboxId, "INVALID_FULFILLMENT_REQUEST");
                    return null;
                });
                message.ack();
            } catch (Exception exception) {
                log.error("Could not persist Templator rejection for event {}", eventId, exception);
            }
        } catch (Exception exception) {
            try {
                int attempts = processing.getAttempts() == null ? 1 : processing.getAttempts();
                if (attempts >= 10) {
                    transactions.execute(() -> {
                        saveResult(envelope, false, List.of(), "TEMPLATE_GENERATION_FAILED");
                        inbox.markFailed(inboxId, "TEMPLATE_GENERATION_FAILED");
                        return null;
                    });
                    message.ack();
                } else {
                    long delay = retryDelaySeconds(attempts);
                    transactions.execute(() -> inbox.markRetry(inboxId, 4, delay, exception.getClass().getSimpleName()));
                    message.nakWithDelay(Duration.ofSeconds(delay + 1));
                }
            } catch (Exception persistException) {
                log.error("Could not update Templator Inbox after processing failure {}", eventId, persistException);
            }
            log.error("Templator command {} failed", eventId, exception);
        }
    }

    private void validate(JsonNode payload) {
        try { UUID.fromString(payload.path("orderId").asText()); }
        catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid orderId", exception); }
        if (!payload.path("ticketSnapshots").isArray() || payload.path("ticketSnapshots").isEmpty()
                || payload.path("ticketSnapshots").size() > 100 || !payload.path("passengerSnapshots").isArray()
                || payload.path("passengerSnapshots").isEmpty() || payload.path("passengerSnapshots").size() > 100
                || payload.path("taskRefName").asText().isBlank()) {
            throw new IllegalArgumentException("Incomplete ticket or passenger snapshots");
        }
    }

    private void saveResult(JsonNode command, boolean success, List<String> documentIds, String reason) {
        UUID incomingEventId = UUID.fromString(command.path("eventId").asText());
        UUID resultEventId = UUID.nameUUIDFromBytes((incomingEventId + ":TemplateFulfillmentCompleted").getBytes(StandardCharsets.UTF_8));
        if (outbox.existsByEventId(resultEventId)) return;
        String orderId = command.path("payload").path("orderId").asText();
        ObjectNode payload = mapper.createObjectNode();
        payload.put("orderId", orderId); payload.put("success", success);
        ArrayNode ids = payload.putArray("documentIds"); documentIds.forEach(ids::add);
        if (reason != null) payload.put("reason", reason);

        ObjectNode event = mapper.createObjectNode();
        event.put("eventId", resultEventId.toString()); event.put("eventType", "TemplateFulfillmentCompleted");
        event.put("schemaVersion", 1); event.put("occurredAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        event.put("correlationId", command.path("correlationId").asText(orderId));
        event.put("workflowId", command.path("workflowInstanceId").asText());
        event.put("taskRefName", command.path("payload").path("taskRefName").asText());
        event.set("payload", payload);

        TemplateOutbox row = new TemplateOutbox(); row.setId(UUID.randomUUID()); row.setEventId(resultEventId);
        row.setSubject("railway.template.orders.fulfillment.completed"); row.setEventType("TemplateFulfillmentCompleted");
        row.setPayload(event); row.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC)); row.setProcessingStateId(1);
        row.setAttempts(0); row.setNextAttemptAt(OffsetDateTime.now(ZoneOffset.UTC));
        outbox.save(row);
    }
}
