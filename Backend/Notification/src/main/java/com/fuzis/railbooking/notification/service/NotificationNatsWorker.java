package com.fuzis.railbooking.notification.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.notification.repository.NotificationDeliveryRepository;
import com.fuzis.railbooking.notification.repository.NotificationInboxRepository;
import com.fuzis.railbooking.notification.repository.NotificationInboxRepository.StoredMessage;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.JetStreamSubscription;
import io.nats.client.Message;
import io.nats.client.PullSubscribeOptions;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationNatsWorker {
    private static final Logger log = LoggerFactory.getLogger(NotificationNatsWorker.class);
    private static final int MAX_ATTEMPTS = 10;
    private final Connection connection;
    private final NotificationInboxRepository inbox;
    private final NotificationDeliveryRepository deliveries;
    private final NotificationDeliveryService deliveryService;
    private final NotificationMailService mail;
    private final NotificationResultOutbox resultOutbox;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;
    private final RestClient templator;
    private final boolean enabled;
    private final List<JetStreamSubscription> subscriptions = new ArrayList<>();
    private final String worker = UUID.randomUUID().toString();

    public NotificationNatsWorker(Connection connection, NotificationInboxRepository inbox,
            NotificationDeliveryRepository deliveries, NotificationDeliveryService deliveryService,
            NotificationMailService mail, NotificationResultOutbox resultOutbox,
            SerializableTransactionExecutor transactions, ObjectMapper mapper, RestClient templator,
            @Value("${notification.nats.enabled:true}") boolean enabled) {
        this.connection = connection;
        this.inbox = inbox;
        this.deliveries = deliveries;
        this.deliveryService = deliveryService;
        this.mail = mail;
        this.resultOutbox = resultOutbox;
        this.transactions = transactions;
        this.mapper = mapper;
        this.templator = templator;
        this.enabled = enabled;
    }

    @PostConstruct
    void bind() {
        if (!enabled) return;
        try {
            JetStream js = connection.jetStream();
            subscriptions.add(js.subscribe(null, PullSubscribeOptions.bind("RAILWAY_EVENTS", "NOTIFICATION_DELIVERY_REQUESTS")));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not bind Notification JetStream consumer NOTIFICATION_DELIVERY_REQUESTS", exception);
        }
    }

    @Scheduled(fixedDelayString = "${notification.scheduler.inbox-interval:2s}")
    void receive() {
        if (!enabled || subscriptions.isEmpty()) return;
        for (JetStreamSubscription subscription : subscriptions) {
            try {
                for (Message message : subscription.fetch(5, Duration.ofMillis(300))) process(message);
            } catch (Exception exception) {
                log.warn("Could not receive Notification NATS messages", exception);
            }
        }
    }

    private long retryDelaySeconds(int attempts) {
        return Math.min(300L, 5L * (1L << Math.max(0, Math.min(attempts - 1, 6))));
    }

    private void process(Message message) {
        String raw = new String(message.getData(), StandardCharsets.UTF_8);
        JsonNode envelope;
        UUID eventId;
        try {
            envelope = mapper.readTree(message.getData());
            eventId = UUID.fromString(envelope.path("eventId").asText());
            if (!"DeliverTicketDocuments".equals(envelope.path("eventType").asText())
                    || !envelope.path("payload").isObject()
                    || envelope.path("workflowInstanceId").asText().isBlank()) {
                throw new IllegalArgumentException("Invalid Notification command envelope");
            }
        } catch (Exception invalid) {
            log.warn("Discarding invalid Notification command: {}", invalid.getMessage());
            message.ack();
            return;
        }

        StoredMessage stored;
        try {
            UUID incomingEventId = eventId;
            transactions.execute(() -> inbox.insertIfAbsent(UUID.randomUUID(), incomingEventId,
                envelope.path("eventType").asText(), raw));
            stored = transactions.execute(() -> inbox.findMessageByEventId(incomingEventId).orElseThrow());
        } catch (Exception exception) {
            log.error("Could not persist Notification Inbox message {}; it will be redelivered", eventId, exception);
            return;
        }
        if (stored.getProcessingStateId() == 3 || stored.getProcessingStateId() == 5) {
            message.ack();
            return;
        }
        if (stored.getNextAttemptAt() != null && stored.getNextAttemptAt().isAfter(OffsetDateTime.now())) return;
        UUID inboxId = stored.getId();
        int claimed = transactions.execute(() -> inbox.claim(inboxId, worker));
        if (claimed == 0) return;
        StoredMessage processing = transactions.execute(() -> inbox.findMessageByEventId(eventId).orElseThrow());

        try {
            JsonNode command = mapper.readTree(processing.getPayload());
            JsonNode payload = command.path("payload");
            String email = validate(payload);
            UUID orderId = UUID.fromString(payload.path("orderId").asText());
            UUID documentId = UUID.fromString(payload.path("documentIds").get(0).asText());
            NotificationResultOutbox.JsonCommand resultCommand = new NotificationResultOutbox.JsonCommand(
                UUID.fromString(command.path("eventId").asText()), orderId.toString(),
                command.path("workflowInstanceId").asText(), payload.path("taskRefName").asText());

            var delivery = deliveryService.prepare(orderId, email, documentId);
            if (!"SENT".equals(delivery.getStatus())) {
                byte[] pdf = templator.get().uri("/internal/api/v1/documents/{documentId}", documentId)
                    .retrieve().body(byte[].class);
                if (pdf == null || pdf.length < 5 || pdf.length > 15 * 1024 * 1024
                        || pdf[0] != '%' || pdf[1] != 'P' || pdf[2] != 'D' || pdf[3] != 'F' || pdf[4] != '-') {
                    throw new IllegalStateException("Templator returned an invalid or oversized PDF document");
                }
                mail.send(orderId, email, "order-" + orderId + "-tickets.pdf", pdf);
                deliveryService.markSent(delivery.getId());
            }
            transactions.execute(() -> {
                resultOutbox.save(resultCommand, true, List.of(delivery.getId()), null);
                inbox.markProcessed(inboxId);
                return null;
            });
            message.ack();
        } catch (IllegalArgumentException invalid) {
            try {
                String orderId = envelope.path("payload").path("orderId").asText("");
                NotificationResultOutbox.JsonCommand resultCommand = command(envelope, orderId);
                transactions.execute(() -> {
                    resultOutbox.save(resultCommand, false, List.of(), "INVALID_DELIVERY_REQUEST");
                    inbox.markFailed(inboxId, "INVALID_DELIVERY_REQUEST");
                    return null;
                });
                message.ack();
            } catch (Exception persistException) {
                log.error("Could not persist Notification rejection for event {}", eventId, persistException);
            }
        } catch (Exception exception) {
            int attempts = processing.getAttempts() == null ? 1 : processing.getAttempts();
            try {
                if (attempts >= MAX_ATTEMPTS) {
                    UUID orderId = parseOrderId(envelope.path("payload").path("orderId").asText());
                    NotificationResultOutbox.JsonCommand resultCommand = command(envelope, orderId.toString());
                    transactions.execute(() -> {
                        resultOutbox.save(resultCommand, false, List.of(), "NOTIFICATION_DELIVERY_FAILED");
                        inbox.markFailed(inboxId, "NOTIFICATION_DELIVERY_FAILED");
                        return null;
                    });
                    UUID orderIdForDelivery = orderId;
                    transactions.execute(() -> {
                        deliveries.findByOrderId(orderIdForDelivery).ifPresent(row -> {
                            row.setStatus("FAILED");
                            row.setLastError(exception.getClass().getSimpleName());
                            deliveries.save(row);
                        });
                        return null;
                    });
                    message.ack();
                } else {
                    long delay = retryDelaySeconds(attempts);
                    transactions.execute(() -> inbox.markRetry(inboxId, delay, exception.getClass().getSimpleName()));
                    message.nakWithDelay(Duration.ofSeconds(delay + 1));
                }
            } catch (Exception persistException) {
                log.error("Could not persist Notification retry state for event {}", eventId, persistException);
            }
            log.error("Notification delivery command {} failed", eventId, exception);
        }
    }

    private String validate(JsonNode payload) {
        String email = payload.path("notificationEmail").asText("").trim();
        if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Invalid notification email");
        }
        try { UUID.fromString(payload.path("orderId").asText()); }
        catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid order id", exception); }
        JsonNode documents = payload.path("documentIds");
        if (!documents.isArray() || documents.size() != 1 || payload.path("taskRefName").asText().isBlank()) {
            throw new IllegalArgumentException("Exactly one document and a task reference are required");
        }
        try { UUID.fromString(documents.get(0).asText()); }
        catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid document id", exception); }
        return email;
    }

    private UUID parseOrderId(String value) {
        try { return UUID.fromString(value); }
        catch (RuntimeException exception) { throw new IllegalArgumentException("Invalid order id", exception); }
    }

    private NotificationResultOutbox.JsonCommand command(JsonNode envelope, String orderId) {
        return new NotificationResultOutbox.JsonCommand(UUID.fromString(envelope.path("eventId").asText()),
            orderId, envelope.path("workflowInstanceId").asText(),
            envelope.path("payload").path("taskRefName").asText());
    }
}
