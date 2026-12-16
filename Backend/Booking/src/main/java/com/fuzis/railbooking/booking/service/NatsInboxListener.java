package com.fuzis.railbooking.booking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.nats.client.Connection;
import io.nats.client.JetStream;
import io.nats.client.JetStreamSubscription;
import io.nats.client.Message;
import io.nats.client.PullSubscribeOptions;
import jakarta.annotation.PostConstruct;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import com.fuzis.railbooking.booking.repository.InboxMessageRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NatsInboxListener {
    private static final Logger log = LoggerFactory.getLogger(NatsInboxListener.class);
    private final Connection connection;
    private final InboxMessageRepository inbox;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;
    private final String stream;
    private final List<ConsumerBinding> consumers;
    private final boolean enabled;
    private final List<JetStreamSubscription> subscriptions = new ArrayList<>();

    public NatsInboxListener(Connection connection, InboxMessageRepository inbox, SerializableTransactionExecutor transactions, ObjectMapper mapper,
            @Value("${booking.nats.stream}") String stream,
            @Value("${booking.nats.streams.booking-requests:RAILWAY_ORDERS_BOOKING_REQUESTED}") String bookingRequestsStream,
            @Value("${booking.nats.consumers.booking-requests}") String bookingRequests,
            @Value("${booking.nats.consumers.refund-requests}") String refundRequests,
            @Value("${booking.nats.consumers.booking-confirmations}") String confirmations,
            @Value("${booking.nats.consumers.booking-cancellations}") String cancellations,
            @Value("${booking.nats.enabled}") boolean enabled) {
        this.connection = connection;
        this.inbox = inbox;
        this.transactions = transactions;
        this.mapper = mapper;
        this.stream = stream;
        this.consumers = List.of(
            new ConsumerBinding(bookingRequestsStream, bookingRequests),
            new ConsumerBinding(stream, refundRequests),
            new ConsumerBinding(stream, confirmations),
            new ConsumerBinding(stream, cancellations));
        this.enabled = enabled;
    }

    @PostConstruct
    void bindConsumers() {
        if (!enabled) return;
        try {
            JetStream js = connection.jetStream();
            for (ConsumerBinding consumer : consumers) {
                subscriptions.add(js.subscribe(null, PullSubscribeOptions.bind(consumer.stream, consumer.durable)));
            }
        } catch (Exception exception) {
            log.error("Could not bind Booking Service JetStream consumers", exception);
        }
    }

    @Scheduled(fixedDelayString = "${booking.scheduler.inbox.interval:10s}")
    void receive() {
        if (!enabled || subscriptions.isEmpty()) return;
        for (JetStreamSubscription subscription : subscriptions) {
            try {
                for (Message message : subscription.fetch(100, Duration.ofMillis(500))) {
                    if (store(message)) message.ack();
                }
            } catch (Exception exception) {
                log.warn("Could not receive NATS messages", exception);
            }
        }
    }

    private static class ConsumerBinding {
        private final String stream;
        private final String durable;

        private ConsumerBinding(String stream, String durable) {
            this.stream = stream;
            this.durable = durable;
        }
    }

    private boolean store(Message message) {
        byte[] data = message.getData();
        String raw = new String(data, java.nio.charset.StandardCharsets.UTF_8);
        try {
            UUID eventId;
            String eventType;
            String payload = raw;
            try {
                JsonNode envelope = mapper.readTree(data);
                eventId = UUID.fromString(envelope.path("eventId").asText());
                eventType = envelope.path("eventType").asText();
                if (eventType.isBlank() || !envelope.path("payload").isObject()) {
                    throw new IllegalArgumentException("Invalid event envelope");
                }
            } catch (Exception invalidEnvelope) {
                eventId = UUID.nameUUIDFromBytes(data);
                eventType = "InvalidEnvelope";
                payload = mapper.writeValueAsString(java.util.Map.of(
                    "raw", raw,
                    "error", "Invalid event envelope"));
            }
            UUID storedEventId = eventId;
            String storedEventType = eventType;
            String storedPayload = payload;
            transactions.execute(() -> inbox.insertIfAbsent(UUID.randomUUID(), storedEventId, storedEventType, storedPayload));
            return true;
        } catch (Exception exception) {
            log.error("Could not persist NATS message to Inbox; message will be redelivered", exception);
            return false;
        }
    }
}
