package com.fuzis.railbooking.orders.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.orders.entity.OrderOutbox;
import com.fuzis.railbooking.orders.repository.OrderOutboxRepository;
import com.fuzis.railbooking.orders.repository.OrderRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ConductorWorkflowPublisher {
    private static final Logger log = LoggerFactory.getLogger(ConductorWorkflowPublisher.class);
    private final OrderOutboxRepository outbox;
    private final SerializableTransactionExecutor transactions;
    private final OrderRepository orders;
    private final RestClient http = RestClient.create();
    private final String conductorUrl;
    private final ObjectMapper mapper;

    public ConductorWorkflowPublisher(OrderOutboxRepository outbox, OrderRepository orders, SerializableTransactionExecutor transactions,
            ObjectMapper mapper, @Value("${orders.conductor.url}") String conductorUrl) {
        this.outbox = outbox; this.orders = orders; this.transactions = transactions; this.mapper = mapper;
        this.conductorUrl = conductorUrl;
    }

    @Scheduled(fixedDelayString = "${orders.scheduler.outbox-interval:2s}")
    void publish() {
        List<OrderOutbox> rows = transactions.execute(() -> {
            outbox.releaseStaleClaims();
            List<OrderOutbox> claimed = outbox.claim(OffsetDateTime.now(ZoneOffset.UTC), PageRequest.of(0, 20));
            claimed.forEach(row -> { row.setProcessingStateId(2); row.setLockedAt(OffsetDateTime.now(ZoneOffset.UTC)); row.setLockedBy("orders-publisher"); });
            outbox.saveAll(claimed);
            return claimed;
        });
        for (OrderOutbox row : rows) {
            try {
                JsonNode input = row.getPayload().path("input");
                String name = row.getPayload().path("workflowName").asText();
                String correlationId = row.getPayload().path("correlationId").asText();
                String baseUrl = conductorUrl.replaceAll("/+$", "");
                JsonNode existing = null;
                try {
                    existing = http.get().uri(baseUrl + "/api/workflow/" + name + "/correlated/" + correlationId + "?includeClosed=true&includeTasks=false")
                        .retrieve().body(JsonNode.class);
                } catch (org.springframework.web.client.HttpClientErrorException.NotFound ignored) {
                }
                String workflowId = null;
                if (existing != null && existing.isArray() && !existing.isEmpty()) {
                    workflowId = existing.get(0).path("workflowId").asText(null);
                }
                if (workflowId == null || workflowId.isBlank()) {
                    var body = mapper.createObjectNode(); body.put("name", name); body.put("version", 1);
                    body.put("correlationId", correlationId); body.set("input", input);
                    workflowId = http.post().uri(baseUrl + "/api/workflow")
                        .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(String.class);
                }
                if (workflowId == null || workflowId.isBlank()) throw new IllegalStateException("Conductor returned an empty workflow ID");
                String startedWorkflowId = workflowId.trim();
                transactions.execute(() -> {
                    OrderOutbox current = outbox.findById(row.getId()).orElseThrow(); current.setProcessingStateId(3);
                    current.setPublishedAt(OffsetDateTime.now(ZoneOffset.UTC)); current.setLockedAt(null); current.setLockedBy(null);
                    UUID orderId = UUID.fromString(row.getPayload().path("correlationId").asText());
                    orders.findById(orderId).ifPresent(order -> {
                        if ("ticket_fulfillment".equals(name)) order.setFulfillmentWorkflowId(startedWorkflowId);
                        else order.setWorkflowId(startedWorkflowId);
                    });
                    return null;
                });
            } catch (Exception exception) {
                int attempts = row.getAttempts() + 1;
                transactions.execute(() -> { OrderOutbox current = outbox.findById(row.getId()).orElseThrow(); current.setAttempts(attempts);
                    current.setProcessingStateId(attempts >= 20 ? 5 : 4); current.setNextAttemptAt(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(Math.min(300, attempts * 5L)));
                    current.setLastError(exception.getClass().getSimpleName()); current.setLockedAt(null); current.setLockedBy(null); return null; });
                log.error("Could not start Conductor workflow for order {}", row.getEventId(), exception);
            }
        }
    }
}
