package com.fuzis.railbooking.orders.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.orders.dto.CreateOrderRequest;
import com.fuzis.railbooking.orders.dto.OrderResponse;
import com.fuzis.railbooking.orders.dto.OrderItemResponse;
import com.fuzis.railbooking.orders.dto.OrderPageResponse;
import com.fuzis.railbooking.orders.entity.Order;
import com.fuzis.railbooking.orders.entity.OrderCartItem;
import com.fuzis.railbooking.orders.entity.OrderItem;
import com.fuzis.railbooking.orders.entity.OrderItemSnapshot;
import com.fuzis.railbooking.orders.entity.OrderOutbox;
import com.fuzis.railbooking.orders.entity.OrderPassengerSnapshot;
import com.fuzis.railbooking.orders.repository.OrderCartItemRepository;
import com.fuzis.railbooking.orders.repository.OrderItemRepository;
import com.fuzis.railbooking.orders.repository.OrderItemSnapshotRepository;
import com.fuzis.railbooking.orders.repository.OrderOutboxRepository;
import com.fuzis.railbooking.orders.repository.OrderPassengerSnapshotRepository;
import com.fuzis.railbooking.orders.repository.OrderRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {
    private final OrdersIntegrationClient integrations;
    private final OrderRepository orders;
    private final OrderPassengerSnapshotRepository passengers;
    private final OrderItemRepository items;
    private final OrderItemSnapshotRepository itemSnapshots;
    private final OrderCartItemRepository cartItems;
    private final OrderOutboxRepository outbox;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;

    public OrderService(OrdersIntegrationClient integrations, OrderRepository orders,
            OrderPassengerSnapshotRepository passengers, OrderItemRepository items,
            OrderItemSnapshotRepository itemSnapshots, OrderCartItemRepository cartItems,
            OrderOutboxRepository outbox, SerializableTransactionExecutor transactions, ObjectMapper mapper) {
        this.integrations = integrations; this.orders = orders; this.passengers = passengers; this.items = items;
        this.itemSnapshots = itemSnapshots; this.cartItems = cartItems; this.outbox = outbox;
        this.transactions = transactions; this.mapper = mapper;
    }

    public OrderResponse create(CreateOrderRequest request, String idempotencyKey, String userToken, String clientSubject, String notificationEmail) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key must contain 1 to 128 characters");
        }
        List<UUID> cartIds = request.getCartItemIds();
        if (cartIds == null || cartIds.isEmpty() || cartIds.size() > 100 || cartIds.stream().distinct().count() != cartIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartItemIds must contain 1 to 100 unique UUIDs");
        }
        String requestHash = requestHash(cartIds);
        IdempotentOrderLookup previous = transactions.execute(() -> orders.findByClientSubjectAndIdempotencyKey(clientSubject, idempotencyKey)
            .map(value -> new IdempotentOrderLookup(value.getRequestHash(), response(value))).orElse(null));
        if (previous != null) {
            if (!previous.requestHash().equals(requestHash)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with a different cart");
            }
            return previous.response();
        }
        String emailSnapshot = validNotificationEmail(notificationEmail);

        JsonNode context = integrations.checkoutContext(cartIds, userToken);
        long clientId = context.path("clientId").asLong(-1);
        JsonNode clientSnapshot = context.path("client").deepCopy();
        if (clientId <= 0 || !clientSnapshot.isObject() || clientSnapshot.path("clientId").asLong(-1) != clientId
                || !clientSubject.equals(clientSnapshot.path("keycloakSubject").asText())
                || !context.path("cartItems").isArray() || context.path("cartItems").size() != cartIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Checkout context is incomplete");
        }

        Map<UUID, Integer> cartPositions = new HashMap<>();
        for (int i = 0; i < cartIds.size(); i++) cartPositions.put(cartIds.get(i), i);
        List<JsonNode> cartContext = new ArrayList<>();
        List<UUID> ticketIds = new ArrayList<>();
        Set<UUID> returnedCartIds = new HashSet<>();
        for (JsonNode item : context.path("cartItems")) {
            cartContext.add(item);
            returnedCartIds.add(uuid(item.path("cartItemId")));
            ticketIds.add(uuid(item.path("ticketId")));
        }
        if (!returnedCartIds.equals(new HashSet<>(cartIds))) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned a different cart item set");
        if (ticketIds.stream().distinct().count() != ticketIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A ticket can only occur once in an order");
        }

        JsonNode ticketResponse = integrations.ticketDetails(ticketIds);
        JsonNode priceResponse = integrations.prices(context);
        JsonNode availability = integrations.checkAvailability(ticketIds);
        Map<UUID, JsonNode> ticketData = index(ticketResponse.path("tickets"), "ticketId");
        Map<UUID, JsonNode> priceData = index(priceResponse.path("items"), "ticketId");
        Map<Long, JsonNode> scheduleSnapshots = new HashMap<>();
        for (JsonNode ticket : ticketData.values()) {
            long tripId = ticket.path("tripId").asLong(-1);
            if (tripId <= 0) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Tickets returned an invalid trip identifier");
            scheduleSnapshots.computeIfAbsent(tripId, id -> integrations.scheduleDetails(id, userToken));
        }
        if (ticketData.size() != ticketIds.size() || priceData.size() != ticketIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket or pricing data is incomplete");
        }
        if (!availability.path("results").isArray() || availability.path("results").size() != ticketIds.size()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Booking availability response is incomplete");
        }
        for (JsonNode result : availability.path("results")) {
            if (!result.path("exists").asBoolean() || !result.path("available").asBoolean()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "One or more tickets are no longer available");
            }
        }
        String currency = priceResponse.path("currency").asText("");
        BigDecimal total = priceResponse.path("totalPrice").decimalValue();
        if (currency.length() != 3 || total.signum() <= 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid pricing response");

        UUID orderId = UUID.randomUUID();
        OffsetDateTime now = now();
        Map<Long, PassengerSnapshotData> passengerSnapshots = new HashMap<>();
        List<CheckoutItemData> checkoutItems = new ArrayList<>();
        for (JsonNode cart : cartContext) {
            UUID cartItemId = uuid(cart.path("cartItemId"));
            UUID ticketId = uuid(cart.path("ticketId"));
            long passengerId = cart.path("passengerId").asLong(-1);
            if (passengerId <= 0) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid passenger reference in checkout context");
            PassengerSnapshotData passengerSnapshot = passengerSnapshots.get(passengerId);
            if (passengerSnapshot == null) {
                JsonNode source = context.path("passengers").path(Long.toString(passengerId));
                if (!source.isObject() || !source.path("document").isObject()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Passenger document snapshot is missing");
                }
                ObjectNode passenger = ((ObjectNode) source).deepCopy();
                JsonNode document = passenger.remove("document");
                passengerSnapshot = new PassengerSnapshotData(UUID.randomUUID(), passengerId, passenger, document);
                passengerSnapshots.put(passengerId, passengerSnapshot);
            }
            JsonNode ticket = ticketData.get(ticketId);
            JsonNode price = priceData.get(ticketId);
            if (ticket == null || price == null || !currency.equals(price.path("currency").asText())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket pricing snapshot is incomplete or uses a different currency");
            }
            BigDecimal finalPrice = price.path("finalPrice").decimalValue();
            if (finalPrice.signum() <= 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid ticket price returned by Rating");
            Integer cartPosition = cartPositions.get(cartItemId);
            if (cartPosition == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned an unexpected cart item");
            ObjectNode ticketSnapshot = ticket.deepCopy();
            ticketSnapshot.set("schedule", scheduleSnapshots.get(ticket.path("tripId").asLong()));
            checkoutItems.add(new CheckoutItemData(cartItemId, ticketId, passengerId, cartPosition,
                offsetDateTime(cart.path("createdAt")), passengerSnapshot.getId(), finalPrice, ticketSnapshot, price));
        }

        try {
            return transactions.execute(() -> {
                Order duplicate = orders.findByClientIdAndIdempotencyKey(clientId, idempotencyKey).orElse(null);
                if (duplicate != null) {
                    if (!duplicate.getRequestHash().equals(requestHash)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with a different cart");
                    return response(duplicate);
                }
                Order order = new Order(); order.setId(orderId); order.setClientId(clientId); order.setClientSubject(clientSubject);
                order.setNotificationEmail(emailSnapshot); order.setClientSnapshot(clientSnapshot); order.setStatus("CREATED"); order.setFulfillmentStatus("PENDING");
                order.setFulfillmentData(mapper.createObjectNode()); order.setTotalAmount(total); order.setCurrencyCode(currency);
                order.setIdempotencyKey(idempotencyKey); order.setRequestHash(requestHash); order.setCreatedAt(now); order.setUpdatedAt(now);
                orders.save(order);

                for (PassengerSnapshotData snapshotData : passengerSnapshots.values()) {
                    OrderPassengerSnapshot snapshot = new OrderPassengerSnapshot(); snapshot.setId(snapshotData.getId());
                    snapshot.setOrderId(orderId); snapshot.setSourcePassengerId(snapshotData.getSourcePassengerId());
                    snapshot.setPassengerData(snapshotData.getPassengerData()); snapshot.setDocumentData(snapshotData.getDocumentData());
                    snapshot.setCreatedAt(now); passengers.save(snapshot);
                }
                for (CheckoutItemData checkoutItem : checkoutItems) {
                    OrderCartItem cartSnapshot = new OrderCartItem(); cartSnapshot.setId(UUID.randomUUID());
                    cartSnapshot.setCartItemId(checkoutItem.getCartItemId()); cartSnapshot.setCartItemPosition(checkoutItem.getCartItemPosition());
                    cartSnapshot.setOrderId(orderId); cartSnapshot.setTicketId(checkoutItem.getTicketId()); cartSnapshot.setPassengerId(checkoutItem.getPassengerId());
                    cartSnapshot.setOriginalCreatedAt(checkoutItem.getCartCreatedAt()); cartSnapshot.setRemovedByCheckout(false);
                    cartItems.save(cartSnapshot);

                    OrderItem item = new OrderItem(); UUID itemId = UUID.randomUUID(); item.setId(itemId); item.setOrderId(orderId);
                    item.setTicketId(checkoutItem.getTicketId()); item.setSourcePassengerId(checkoutItem.getPassengerId());
                    item.setPassengerSnapshotId(checkoutItem.getPassengerSnapshotId()); item.setPrice(checkoutItem.getPrice());
                    item.setCurrencyCode(currency); item.setCreatedAt(now); items.save(item);
                    OrderItemSnapshot snapshot = new OrderItemSnapshot(); snapshot.setOrderItemId(itemId);
                    snapshot.setTicketSnapshot(checkoutItem.getTicketSnapshot()); snapshot.setPricingSnapshot(checkoutItem.getPricingSnapshot());
                    snapshot.setCreatedAt(now); itemSnapshots.save(snapshot);
                }
                ObjectNode workflowInput = mapper.createObjectNode(); workflowInput.put("orderId", orderId.toString());
                workflowInput.put("clientId", clientId); workflowInput.put("clientSubject", clientSubject);
                workflowInput.put("amount", total.toPlainString()); workflowInput.put("currencyCode", currency);
                workflowInput.put("bookingRequestEventId", UUID.randomUUID().toString());
                workflowInput.put("paymentCreateEventId", UUID.randomUUID().toString());
                workflowInput.put("bookingConfirmEventId", UUID.randomUUID().toString());
                workflowInput.put("paymentCancelEventId", UUID.randomUUID().toString());
                workflowInput.put("bookingCancelEventId", UUID.randomUUID().toString());
                ArrayNode ticketArray = workflowInput.putArray("ticketIds"); ticketIds.forEach(id -> ticketArray.add(id.toString()));
                ObjectNode event = mapper.createObjectNode(); event.put("workflowName", "ticket_purchase");
                event.put("correlationId", orderId.toString()); event.set("input", workflowInput);
                OrderOutbox message = new OrderOutbox(); message.setId(UUID.randomUUID()); message.setEventId(orderId);
                message.setSubject("conductor.workflow.purchase"); message.setEventType("StartPurchaseWorkflow"); message.setPayload(event);
                message.setCreatedAt(now); message.setProcessingStateId(1); message.setAttempts(0); message.setNextAttemptAt(now);
                outbox.save(message);
                return response(order);
            });
        } catch (DataIntegrityViolationException exception) {
            OrderResponse duplicate = transactions.execute(() -> orders.findByClientSubjectAndIdempotencyKey(clientSubject, idempotencyKey)
                .map(value -> {
                    if (!value.getRequestHash().equals(requestHash)) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with a different cart");
                    }
                    return response(value);
                }).orElse(null));
            if (duplicate == null) throw exception;
            return duplicate;
        }
    }

    public OrderResponse get(UUID orderId, String subject) {
        return transactions.execute(() -> orders.findById(orderId)
            .filter(value -> value.getClientSubject().equals(subject))
            .map(this::response)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found")));
    }

    public OrderPageResponse listMine(String subject, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        return transactions.execute(() -> {
            Page<Order> result = orders.findByClientSubject(subject,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
            List<OrderResponse> mapped = result.getContent().stream().map(this::response).toList();
            return new OrderPageResponse(mapped, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
        });
    }

    public void begin(UUID orderId) {
        transactions.execute(() -> { Order order = order(orderId); if ("CREATED".equals(order.getStatus())) { order.setStatus("IN_PROGRESS"); order.setUpdatedAt(now()); } return null; });
    }

    public JsonNode clearCart(UUID orderId) {
        Order order = transactions.execute(() -> order(orderId));
        List<UUID> ids = transactions.execute(() -> cartItems.findAllByOrderId(orderId).stream().sorted(java.util.Comparator.comparing(OrderCartItem::getCartItemPosition)).map(OrderCartItem::getCartItemId).toList());
        JsonNode result = integrations.clearCart(order.getClientId(), orderId, ids);
        JsonNode removed = result.path("removedCartItems");
        if (!removed.isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned an invalid cart clear response");
        List<UUID> removedIds = new ArrayList<>();
        for (JsonNode item : removed) removedIds.add(uuid(item.path("cartItemId")));
        if (removedIds.stream().distinct().count() != removedIds.size()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned duplicate removed cart items");
        transactions.execute(() -> {
            List<OrderCartItem> orderRows = cartItems.findAllByOrderId(orderId);
            int position = 0;
            for (UUID id : removedIds) {
                OrderCartItem row = orderRows.stream().filter(value -> value.getCartItemId().equals(id)).findFirst().orElseThrow();
                row.setRemovedByCheckout(true); row.setRemovedPosition(position++);
            }
            return null;
        });
        return result;
    }

    public void restoreCart(UUID orderId) {
        Order order = transactions.execute(() -> order(orderId));
        List<OrderCartItem> allRows = transactions.execute(() -> cartItems.findAllByOrderId(orderId).stream().sorted(java.util.Comparator.comparing(OrderCartItem::getCartItemPosition)).toList());
        if (allRows.isEmpty()) return;
        List<UUID> allCartItemIds = allRows.stream().map(OrderCartItem::getCartItemId).toList();
        JsonNode clearResult = integrations.clearCart(order.getClientId(), orderId, allCartItemIds);
        JsonNode removed = clearResult.path("removedCartItems");
        if (!removed.isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned an invalid cart clear response");
        List<UUID> removedIds = new ArrayList<>();
        for (JsonNode item : removed) removedIds.add(uuid(item.path("cartItemId")));
        if (removedIds.stream().distinct().count() != removedIds.size()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Clients returned duplicate removed cart items");
        transactions.execute(() -> {
            List<OrderCartItem> orderRows = cartItems.findAllByOrderId(orderId);
            int position = 0;
            for (UUID id : removedIds) {
                OrderCartItem row = orderRows.stream().filter(value -> value.getCartItemId().equals(id)).findFirst().orElseThrow();
                row.setRemovedByCheckout(true); row.setRemovedPosition(position++);
            }
            return null;
        });
        List<OrderCartItem> rows = transactions.execute(() -> cartItems.findAllByOrderId(orderId).stream()
            .filter(OrderCartItem::isRemovedByCheckout).filter(row -> row.getRestoredAt() == null)
            .sorted(java.util.Comparator.comparing(OrderCartItem::getRemovedPosition, java.util.Comparator.nullsLast(Integer::compareTo))).toList());
        if (rows.isEmpty()) return;
        ArrayNode items = mapper.createArrayNode();
        rows.forEach(row -> { ObjectNode item = items.addObject(); item.put("cartItemId", row.getCartItemId().toString()); item.put("ticketId", row.getTicketId().toString()); item.put("passengerId", row.getPassengerId()); item.put("createdAt", row.getOriginalCreatedAt().toString()); });
        integrations.restoreCart(order.getClientId(), orderId, items);
        transactions.execute(() -> { rows.forEach(row -> { row.setRestoredAt(now()); cartItems.save(row); }); return null; });
    }

    public boolean startCancellation(UUID orderId, String reason) {
        return transactions.execute(() -> {
            Order order = order(orderId);
            if ("CANCELLING".equals(order.getStatus())) return true;
            if ("IN_PROGRESS".equals(order.getStatus()) || "CREATED".equals(order.getStatus())) {
                order.setStatus("CANCELLING"); order.setFailureCode("SAGA_FAILED");
                order.setFailureDescription(limit(reason)); order.setUpdatedAt(now());
                return true;
            }
            return false;
        });
    }

    public void finishFailure(UUID orderId) {
        transactions.execute(() -> { Order order = order(orderId); if ("CANCELLING".equals(order.getStatus())) { order.setStatus("FAILED"); order.setUpdatedAt(now()); } return null; });
    }

    public void bookingSuccess(UUID orderId, UUID paymentSessionId) {
        transactions.execute(() -> {
            Order order = order(orderId);
            if ("IN_PROGRESS".equals(order.getStatus())) {
                order.setStatus("BOOKING_SUCCESS");
                order.setPaymentSessionId(paymentSessionId);
                order.setBookingSuccessAt(now());
                order.setUpdatedAt(now());
            }
            if ("BOOKING_SUCCESS".equals(order.getStatus()) && "PENDING".equals(order.getFulfillmentStatus())) {
                enqueueFulfillmentWorkflow(order);
            }
            return null;
        });
    }

    private void enqueueFulfillmentWorkflow(Order order) {
        UUID eventId = UUID.nameUUIDFromBytes((order.getId() + ":ticket_fulfillment").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (outbox.findByEventId(eventId).isPresent()) return;

        ObjectNode input = mapper.createObjectNode();
        input.put("orderId", order.getId().toString());
        input.put("templateEventId", UUID.randomUUID().toString());
        input.put("notificationEventId", UUID.randomUUID().toString());

        ObjectNode payload = mapper.createObjectNode();
        payload.put("workflowName", "ticket_fulfillment");
        payload.put("correlationId", order.getId().toString());
        payload.set("input", input);

        OrderOutbox message = new OrderOutbox();
        message.setId(UUID.randomUUID());
        message.setEventId(eventId);
        message.setSubject("conductor.workflow.fulfillment");
        message.setEventType("StartFulfillmentWorkflow");
        message.setPayload(payload);
        message.setCreatedAt(now());
        message.setProcessingStateId(1);
        message.setAttempts(0);
        message.setNextAttemptAt(now());
        outbox.save(message);
    }

    public JsonNode fulfillmentContext(UUID orderId) {
        return transactions.execute(() -> {
            Order order = order(orderId);
            if (!"BOOKING_SUCCESS".equals(order.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is not ready for fulfillment");
            if ("PENDING".equals(order.getFulfillmentStatus()) || "FAILED".equals(order.getFulfillmentStatus())) {
                order.setFulfillmentStatus("GENERATING"); order.setUpdatedAt(now());
            } else if (!"GENERATING".equals(order.getFulfillmentStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Order fulfillment is already in progress or completed");
            }
            ObjectNode result = mapper.createObjectNode(); result.put("orderId", orderId.toString()); result.put("notificationEmail", order.getNotificationEmail()); result.set("client", order.getClientSnapshot());
            ArrayNode ticketSnapshots = result.putArray("ticketSnapshots");
            List<OrderItem> orderItems = items.findAllByOrderId(orderId);
            Map<UUID, OrderItemSnapshot> snapshots = new HashMap<>();
            itemSnapshots.findAllByOrderItemIdIn(orderItems.stream().map(OrderItem::getId).toList())
                .forEach(snapshot -> snapshots.put(snapshot.getOrderItemId(), snapshot));
            for (OrderItem item : orderItems) {
                OrderItemSnapshot snapshot = snapshots.get(item.getId());
                if (snapshot == null) throw new IllegalStateException("Order ticket snapshot is missing");
                ObjectNode row = ticketSnapshots.addObject(); row.put("ticketId", item.getTicketId().toString()); row.put("passengerId", item.getSourcePassengerId());
                row.set("ticket", snapshot.getTicketSnapshot()); row.set("pricing", snapshot.getPricingSnapshot());
            }
            ArrayNode passengerSnapshots = result.putArray("passengerSnapshots");
            for (OrderPassengerSnapshot snapshot : passengers.findAllByOrderId(orderId)) {
                ObjectNode row = passengerSnapshots.addObject(); row.put("passengerId", snapshot.getSourcePassengerId());
                row.set("passenger", snapshot.getPassengerData()); row.set("document", snapshot.getDocumentData());
            }
            return result;
        });
    }

    public void markFulfillmentGenerated(UUID orderId, JsonNode body) {
        JsonNode documentIds = body.path("documentIds");
        if (!documentIds.isArray() || documentIds.isEmpty() || documentIds.size() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "documentIds must contain 1 to 200 unique identifiers");
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode value : documentIds) {
            if (!value.isTextual() || value.asText().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document identifier");
            ids.add(value.asText());
        }
        if (ids.stream().distinct().count() != ids.size()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "documentIds must be unique");
        ObjectNode data = mapper.createObjectNode(); data.set("documentIds", documentIds.deepCopy());
        transactions.execute(() -> {
            Order order = order(orderId);
            if (!"BOOKING_SUCCESS".equals(order.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is not ready for fulfillment");
            if ("GENERATED".equals(order.getFulfillmentStatus()) || "DELIVERING".equals(order.getFulfillmentStatus())) {
                if (!order.getFulfillmentData().path("documentIds").equals(documentIds)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Generated document identifiers do not match the previous result");
                return null;
            }
            if (!"GENERATING".equals(order.getFulfillmentStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is not generating documents");
            order.setFulfillmentData(data); order.setFulfillmentStatus("GENERATED"); order.setUpdatedAt(now()); return null;
        });
    }

    public void markFulfillmentDelivering(UUID orderId) {
        transactions.execute(() -> {
            Order order = order(orderId);
            if ("DELIVERING".equals(order.getFulfillmentStatus())) return null;
            if (!"BOOKING_SUCCESS".equals(order.getStatus()) || !"GENERATED".equals(order.getFulfillmentStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket documents are not generated");
            order.setFulfillmentStatus("DELIVERING"); order.setUpdatedAt(now()); return null;
        });
    }

    public void completeFulfillment(UUID orderId) {
        transactions.execute(() -> {
            Order order = order(orderId);
            if ("SUCCESS".equals(order.getStatus()) && "COMPLETED".equals(order.getFulfillmentStatus())) return null;
            if (!"BOOKING_SUCCESS".equals(order.getStatus()) || !"DELIVERING".equals(order.getFulfillmentStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order is not ready to complete fulfillment");
            order.setFulfillmentStatus("COMPLETED"); order.setStatus("SUCCESS"); order.setCompletedAt(now()); order.setUpdatedAt(now()); return null;
        });
    }

    public void failFulfillment(UUID orderId) {
        transactions.execute(() -> { Order order = order(orderId); if ("BOOKING_SUCCESS".equals(order.getStatus()) && !"COMPLETED".equals(order.getFulfillmentStatus())) { order.setFulfillmentStatus("FAILED"); order.setUpdatedAt(now()); } return null; });
    }

    private String validNotificationEmail(String value) {
        String email = value == null ? "" : value.trim();
        if (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A valid email address is required in the Keycloak account");
        }
        return email;
    }

    private OffsetDateTime offsetDateTime(JsonNode node) {
        try { return OffsetDateTime.parse(node.asText()); }
        catch (RuntimeException exception) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid cart timestamp returned by Clients"); }
    }

    private static class PassengerSnapshotData {
        private final UUID id;
        private final Long sourcePassengerId;
        private final JsonNode passengerData;
        private final JsonNode documentData;
        private PassengerSnapshotData(UUID id, Long sourcePassengerId, JsonNode passengerData, JsonNode documentData) {
            this.id = id; this.sourcePassengerId = sourcePassengerId; this.passengerData = passengerData; this.documentData = documentData;
        }
        private UUID getId() { return id; }
        private Long getSourcePassengerId() { return sourcePassengerId; }
        private JsonNode getPassengerData() { return passengerData; }
        private JsonNode getDocumentData() { return documentData; }
    }

    private static class CheckoutItemData {
        private final UUID cartItemId;
        private final UUID ticketId;
        private final Long passengerId;
        private final Integer cartItemPosition;
        private final OffsetDateTime cartCreatedAt;
        private final UUID passengerSnapshotId;
        private final BigDecimal price;
        private final JsonNode ticketSnapshot;
        private final JsonNode pricingSnapshot;
        private CheckoutItemData(UUID cartItemId, UUID ticketId, Long passengerId, Integer cartItemPosition, OffsetDateTime cartCreatedAt,
                UUID passengerSnapshotId, BigDecimal price, JsonNode ticketSnapshot, JsonNode pricingSnapshot) {
            this.cartItemId = cartItemId; this.ticketId = ticketId; this.passengerId = passengerId;
            this.cartItemPosition = cartItemPosition; this.cartCreatedAt = cartCreatedAt; this.passengerSnapshotId = passengerSnapshotId; this.price = price;
            this.ticketSnapshot = ticketSnapshot; this.pricingSnapshot = pricingSnapshot;
        }
        private UUID getCartItemId() { return cartItemId; }
        private UUID getTicketId() { return ticketId; }
        private Long getPassengerId() { return passengerId; }
        private Integer getCartItemPosition() { return cartItemPosition; }
        private OffsetDateTime getCartCreatedAt() { return cartCreatedAt; }
        private UUID getPassengerSnapshotId() { return passengerSnapshotId; }
        private BigDecimal getPrice() { return price; }
        private JsonNode getTicketSnapshot() { return ticketSnapshot; }
        private JsonNode getPricingSnapshot() { return pricingSnapshot; }
    }

    private record IdempotentOrderLookup(String requestHash, OrderResponse response) { }

    private String requestHash(List<UUID> cartIds) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            String value = String.join(",", cartIds.stream().map(UUID::toString).toList());
            return java.util.HexFormat.of().formatHex(digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    private Order order(UUID id) { return orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found")); }
    private UUID uuid(JsonNode node) { try { return UUID.fromString(node.asText()); } catch (RuntimeException exception) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Invalid identifier returned by dependent service"); } }
    private Map<UUID, JsonNode> index(JsonNode array, String key) {
        Map<UUID, JsonNode> result = new HashMap<>(); if (!array.isArray()) return result;
        for (JsonNode item : array) result.put(uuid(item.path(key)), item); return result;
    }
    private OffsetDateTime now() { return OffsetDateTime.now(ZoneOffset.UTC); }
    private String limit(String value) { return value == null ? null : value.substring(0, Math.min(value.length(), 500)); }
    private OrderResponse response(Order order) {
        List<OrderItem> orderItems = items.findAllByOrderId(order.getId());
        List<UUID> itemIds = orderItems.stream().map(OrderItem::getId).toList();
        Map<UUID, OrderItemSnapshot> snapshots = itemIds.isEmpty() ? Map.of()
            : itemSnapshots.findAllByOrderItemIdIn(itemIds).stream()
                .collect(Collectors.toMap(OrderItemSnapshot::getOrderItemId, value -> value));
        List<OrderItemResponse> summaries = orderItems.stream().map(item -> {
            OrderItemSnapshot snapshot = snapshots.get(item.getId());
            JsonNode ticket = snapshot == null ? mapper.createObjectNode() : snapshot.getTicketSnapshot();
            return new OrderItemResponse(item.getTicketId(),
                ticket.path("tripId").canConvertToLong() ? ticket.path("tripId").asLong() : null,
                ticket.path("carriageId").canConvertToLong() ? ticket.path("carriageId").asLong() : null,
                ticket.path("carriageSeatId").canConvertToInt() ? ticket.path("carriageSeatId").asInt() : null,
                ticket.path("ticketTypeCode").isTextual() ? ticket.path("ticketTypeCode").asText() : null,
                ticket.path("ticketTypeName").isTextual() ? ticket.path("ticketTypeName").asText() : null,
                item.getPrice(), item.getCurrencyCode());
        }).toList();
        return new OrderResponse(order.getId(), order.getStatus(), order.getFulfillmentStatus(),
            order.getTotalAmount(), order.getCurrencyCode(), order.getCreatedAt(), order.getUpdatedAt(),
            order.getFailureCode(), order.getFailureDescription(), order.getPaymentSessionId(), summaries);
    }
}
