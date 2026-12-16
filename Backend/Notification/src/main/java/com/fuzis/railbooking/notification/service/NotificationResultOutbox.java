package com.fuzis.railbooking.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fuzis.railbooking.notification.entity.NotificationOutbox;
import com.fuzis.railbooking.notification.repository.NotificationOutboxRepository;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class NotificationResultOutbox {
    private final NotificationOutboxRepository outbox;
    private final ObjectMapper mapper;

    public NotificationResultOutbox(NotificationOutboxRepository outbox, ObjectMapper mapper) {
        this.outbox = outbox;
        this.mapper = mapper;
    }

    public void save(JsonCommand command, boolean success, List<UUID> deliveryIds, String reason) {
        UUID eventId = UUID.nameUUIDFromBytes((command.eventId() + ":NotificationDeliveryCompleted").getBytes(StandardCharsets.UTF_8));
        if (outbox.existsByEventId(eventId)) return;
        ObjectNode payload = mapper.createObjectNode();
        payload.put("orderId", command.orderId());
        payload.put("success", success);
        ArrayNode ids = payload.putArray("deliveryIds");
        deliveryIds.forEach(id -> ids.add(id.toString()));
        if (reason != null) payload.put("reason", reason);

        ObjectNode event = mapper.createObjectNode();
        event.put("eventId", eventId.toString());
        event.put("eventType", "NotificationDeliveryCompleted");
        event.put("schemaVersion", 1);
        event.put("occurredAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        event.put("correlationId", command.orderId());
        event.put("workflowId", command.workflowId());
        event.put("taskRefName", command.taskRefName());
        event.set("payload", payload);

        NotificationOutbox row = new NotificationOutbox();
        row.setId(UUID.randomUUID());
        row.setEventId(eventId);
        row.setSubject("railway.notification.orders.delivery.completed");
        row.setEventType("NotificationDeliveryCompleted");
        row.setPayload(event);
        row.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        row.setProcessingStateId(1);
        row.setAttempts(0);
        row.setNextAttemptAt(OffsetDateTime.now(ZoneOffset.UTC));
        outbox.save(row);
    }

    public record JsonCommand(UUID eventId, String orderId, String workflowId, String taskRefName) { }
}
