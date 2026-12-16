package com.fuzis.railbooking.orders.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fuzis.railbooking.orders.service.OrderService;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/api/v1/orders")
public class InternalOrderController {
    private final OrderService service;
    public InternalOrderController(OrderService service) { this.service = service; }
    @PostMapping("/{orderId}/start") public void start(@PathVariable UUID orderId) { service.begin(orderId); }
    @PostMapping("/{orderId}/clear-cart") public JsonNode clearCart(@PathVariable UUID orderId) { return service.clearCart(orderId); }
    @PostMapping("/{orderId}/restore-cart") public void restoreCart(@PathVariable UUID orderId) { service.restoreCart(orderId); }
    @PostMapping("/{orderId}/start-cancellation") public java.util.Map<String, Boolean> startCancellation(@PathVariable UUID orderId, @RequestBody JsonNode body) { return java.util.Map.of("compensationRequired", service.startCancellation(orderId, body.path("reason").asText("PURCHASE_SAGA_FAILED"))); }
    @PostMapping("/{orderId}/finish-failure") public void finishFailure(@PathVariable UUID orderId) { service.finishFailure(orderId); }
    @PostMapping("/{orderId}/fulfillment-context") public JsonNode fulfillmentContext(@PathVariable UUID orderId) { return service.fulfillmentContext(orderId); }
    @PostMapping("/{orderId}/fulfillment-generated") public void fulfillmentGenerated(@PathVariable UUID orderId, @RequestBody JsonNode body) { service.markFulfillmentGenerated(orderId, body); }
    @PostMapping("/{orderId}/fulfillment-delivering") public void fulfillmentDelivering(@PathVariable UUID orderId) { service.markFulfillmentDelivering(orderId); }
    @PostMapping("/{orderId}/fulfillment-completed") public void fulfillmentCompleted(@PathVariable UUID orderId) { service.completeFulfillment(orderId); }
    @PostMapping("/{orderId}/fulfillment-failed") public void fulfillmentFailed(@PathVariable UUID orderId) { service.failFulfillment(orderId); }
    @PostMapping("/{orderId}/booking-success") public void bookingSuccess(@PathVariable UUID orderId, @RequestBody JsonNode body) {
        UUID sessionId = body.hasNonNull("paymentSessionId") ? UUID.fromString(body.path("paymentSessionId").asText()) : null;
        service.bookingSuccess(orderId, sessionId);
    }
}
