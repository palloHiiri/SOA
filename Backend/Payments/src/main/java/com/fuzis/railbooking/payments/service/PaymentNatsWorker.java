package com.fuzis.railbooking.payments.service;

import com.fuzis.railbooking.payments.dto.PaymentCommand;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.payments.repository.PaymentOutboxClaim;
import com.fuzis.railbooking.payments.repository.PaymentInboxRepository;
import com.fuzis.railbooking.payments.repository.PaymentInboxMessage;
import com.fuzis.railbooking.payments.repository.PaymentOutboxRepository;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.JetStreamSubscription;
import io.nats.client.Message;
import io.nats.client.PullSubscribeOptions;
import io.nats.client.PublishOptions;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

@Component
public class PaymentNatsWorker {
    private static final Logger log = LoggerFactory.getLogger(PaymentNatsWorker.class);
    private final Connection connection;
    private final PaymentService payments;
    private final PaymentOutboxRepository outbox;
    private final PaymentInboxRepository inbox;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;
    private final RestClient conductorHttp;
    private final String conductorUrl;
    private final boolean enabled;
    private final List<JetStreamSubscription> subscriptions = new ArrayList<>();
    private final String worker = UUID.randomUUID().toString();

    public PaymentNatsWorker(Connection connection, PaymentService payments, PaymentOutboxRepository outbox, PaymentInboxRepository inbox,
            SerializableTransactionExecutor transactions, ObjectMapper mapper,
            @Value("${payments.conductor.url:http://conductor:8080}") String conductorUrl,
            @Value("${payments.nats.enabled:true}") boolean enabled) {
        this.connection = connection; this.payments = payments; this.outbox = outbox; this.inbox = inbox;
        this.transactions = transactions; this.mapper = mapper; this.conductorUrl = conductorUrl; this.enabled = enabled;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(1));
        requestFactory.setReadTimeout(Duration.ofSeconds(2));
        this.conductorHttp = RestClient.builder().requestFactory(requestFactory).build();
    }

    @PostConstruct
    void bind() {
        if (!enabled) return;
        try {
            JetStream js = connection.jetStream();
            subscriptions.add(js.subscribe(null, PullSubscribeOptions.bind("RAILWAY_EVENTS", "PAYMENT_SESSION_REQUESTS")));
            subscriptions.add(js.subscribe(null, PullSubscribeOptions.bind("RAILWAY_EVENTS", "PAYMENT_SESSION_CANCELLATIONS")));
        } catch (Exception exception) { log.error("Could not bind Payments JetStream consumers", exception); }
    }

    @Scheduled(fixedDelayString = "${payments.scheduler.inbox.interval:2s}")
    void receive() {
        if (!enabled) return;
        for (int i = 0; i < subscriptions.size(); i++) {
            try {
                for (Message message : subscriptions.get(i).fetch(50, Duration.ofMillis(300))) {
                    processMessage(message, i == 0);
                }
            } catch (Exception exception) { log.warn("Could not receive Payments commands", exception); }
        }
    }

    private void processMessage(Message message, boolean createCommand) throws Exception {
        PaymentCommand command;
        try {
            command = mapper.readValue(message.getData(), PaymentCommand.class);
            if (command.getEventId() == null || command.getPayload() == null
                    || createCommand && !"CreatePaymentSession".equals(command.getEventType())
                    || !createCommand && !"CancelPaymentSession".equals(command.getEventType())) {
                throw new IllegalArgumentException("Invalid Payments command");
            }
        } catch (Exception invalid) {
            log.warn("Discarding invalid Payments command", invalid);
            message.ack();
            return;
        }

        PaymentInboxMessage stored = null;
        try {
            UUID eventId = command.getEventId();
            String payload = new String(message.getData(), StandardCharsets.UTF_8);
            transactions.execute(() -> inbox.insertIfAbsent(UUID.randomUUID(), eventId, command.getEventType(), payload));
            stored = transactions.execute(() -> inbox.findMessageByEventId(eventId).orElseThrow());
            if (stored.getProcessingStateId() == 3 || stored.getProcessingStateId() == 5) {
                message.ack();
                return;
            }
            PaymentCommand storedCommand = mapper.readValue(stored.getPayload(), PaymentCommand.class);
            if (createCommand) payments.createFromCommand(storedCommand);
            else payments.cancelFromCommand(storedCommand);
            PaymentInboxMessage processed = stored;
            transactions.execute(() -> inbox.markProcessed(processed.getId()));
            message.ack();
        } catch (IllegalArgumentException invalid) {
            log.warn("Payments command {} was rejected: {}", command.getEventId(), invalid.getMessage());
            transactions.execute(() -> inbox.markFailedAttempt(findInboxId(command.getEventId()), 5, invalid.getMessage()));
            message.ack();
        } catch (Exception exception) {
            int state = stored != null && stored.getAttempts() != null && stored.getAttempts() >= 9 ? 5 : 4;
            log.warn("Payments command {} failed (state {})", command.getEventId(), state, exception);
            try { transactions.execute(() -> inbox.markFailedAttempt(findInboxId(command.getEventId()), state, exception.getMessage())); }
            catch (Exception markException) { log.error("Could not update Payments Inbox state", markException); }
            if (state == 5) message.ack();
        }
    }

    private UUID findInboxId(UUID eventId) {
        return inbox.findMessageByEventId(eventId).map(PaymentInboxMessage::getId).orElseThrow();
    }

    @Scheduled(fixedDelayString = "${payments.scheduler.expiration.interval:10s}")
    void expire() { payments.expireSessions(); }


    /**
     * Payment can be attempted as soon as its row is committed, while Conductor
     * may still be completing create_payment_session and scheduling
     * wait_for_payment. Do not publish the result until that async-completion
     * target exists and is IN_PROGRESS; otherwise complete_task can race ahead
     * of the WAIT task and the payment result is lost to the workflow.
     */
    private boolean mustWaitForConductorTask(PaymentOutboxClaim row) {
        try {
            var envelope = mapper.readTree(row.getPayload());
            String eventType = envelope.path("eventType").asText();
            if (!Set.of("PaymentSucceeded", "PaymentSessionExpired").contains(eventType)) return false;

            String workflowId = envelope.path("workflowId").asText();
            String taskRefName = envelope.path("taskRefName").asText();
            if (workflowId.isBlank() || taskRefName.isBlank()) return false;

            String baseUrl = conductorUrl.replaceAll("/+$", "");
            var workflow = conductorHttp.get()
                .uri(baseUrl + "/api/workflow/" + workflowId + "?includeTasks=true")
                .retrieve()
                .body(com.fasterxml.jackson.databind.JsonNode.class);
            if (workflow == null || !"RUNNING".equals(workflow.path("status").asText())) return false;

            var tasks = workflow.path("tasks");
            if (!tasks.isArray()) return true;
            for (var task : tasks) {
                String reference = task.path("referenceTaskName").asText(task.path("taskReferenceName").asText());
                if (taskRefName.equals(reference)) {
                    String taskStatus = task.path("status").asText();
                    if ("IN_PROGRESS".equals(taskStatus)) return false;
                    if (Set.of("COMPLETED", "FAILED", "FAILED_WITH_TERMINAL_ERROR", "TIMED_OUT", "CANCELED", "SKIPPED", "COMPLETED_WITH_ERRORS").contains(taskStatus)) return false;
                    return true;
                }
            }
            return true;
        } catch (HttpClientErrorException.NotFound notFound) {
            // A payment command can be submitted by a non-Conductor caller as
            // well (for example, an integration client). In that case the
            // workflow metadata is correlation data, not a reason to suppress
            // the domain event. A 404 is therefore a terminal "no workflow to
            // wait for" result, unlike a transient Conductor outage.
            log.debug("Conductor workflow was not found for payment event {}; publishing without task gate", row.getEventId());
            return false;
        } catch (Exception exception) {
            // If Conductor is temporarily unavailable, keep the durable event
            // in the retryable outbox rather than publishing before a known
            // workflow's async-completion task is ready.
            log.debug("Conductor task readiness check failed for payment event {}: {}", row.getEventId(), exception.toString());
            return true;
        }
    }

    @Scheduled(fixedDelayString = "${payments.scheduler.outbox.interval:2s}")
    void publish() {
        if (!enabled) return;
        List<PaymentOutboxClaim> rows = transactions.execute(() -> {
            outbox.releaseExpiredClaims(60000);
            return outbox.claim(100, worker);
        });
        try {
            JetStream js = connection.jetStream();
            for (PaymentOutboxClaim row : rows) {
                try {
                    if (mustWaitForConductorTask(row)) {
                        transactions.execute(() -> outbox.deferUntilConductorTaskReady(row.getId()));
                        log.debug("Deferring Payments Outbox event {} until its Conductor task is active", row.getEventId());
                        continue;
                    }
                    js.publish(row.getSubject(), row.getPayload().getBytes(StandardCharsets.UTF_8),
                        PublishOptions.builder().messageId(row.getEventId().toString()).build());
                    transactions.execute(() -> outbox.markPublished(row.getId()));
                } catch (Exception exception) {
                    int state = row.getAttempts() != null && row.getAttempts() >= 10 ? 5 : 4;
                    transactions.execute(() -> outbox.markFailedAttempt(row.getId(), state, exception.getMessage()));
                    log.error("Could not publish Payments Outbox event {}", row.getId(), exception);
                }
            }
        } catch (Exception exception) { log.error("Could not access Payments JetStream", exception); }
    }
}
