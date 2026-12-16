package com.fuzis.railbooking.clients.service;

import com.fuzis.railbooking.clients.dto.AddCartItemRequest;
import com.fuzis.railbooking.clients.dto.CartItemResponse;
import com.fuzis.railbooking.clients.entity.CartItem;
import com.fuzis.railbooking.clients.repository.CartItemRepository;
import com.fuzis.railbooking.clients.repository.CartOperationRepository;
import com.fuzis.railbooking.clients.repository.PassengerDocumentRepository;
import com.fuzis.railbooking.clients.entity.Passenger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.OffsetDateTime;
import com.fuzis.railbooking.clients.client.BookingAvailabilityClient;
import com.fuzis.railbooking.clients.entity.Client;
import com.fuzis.railbooking.clients.repository.ClientRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.clients.repository.PassengerRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CartService {
    private final ClientRepository clients;
    private final PassengerRepository passengers;
    private final CartItemRepository cartItems;
    private final BookingAvailabilityClient booking;
    private final SerializableTransactionExecutor transactions;
    private final CartOperationRepository operations;
    private final PassengerDocumentRepository documents;
    private final ObjectMapper mapper;

    public CartService(ClientRepository clients, PassengerRepository passengers, CartItemRepository cartItems,
                       BookingAvailabilityClient booking, SerializableTransactionExecutor transactions,
                       CartOperationRepository operations, PassengerDocumentRepository documents, ObjectMapper mapper) {
        this.clients = clients;
        this.passengers = passengers;
        this.cartItems = cartItems;
        this.booking = booking;
        this.transactions = transactions;
        this.operations = operations;
        this.documents = documents;
        this.mapper = mapper;
    }

    public List<CartItemResponse> get(String subject) {
        return transactions.execute(() -> {
            Client client = client(subject);
            return cartItems.findAllByClientIdOrderByCreatedAtDesc(client.getId()).stream().map(this::response).toList();
        });
    }

    public CartItemResponse add(String subject, AddCartItemRequest request) {
        Long clientId = transactions.execute(() -> {
            Client client = client(subject);
            passengers.findByIdAndClient_Id(request.getPassengerId(), client.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Passenger not found"));
            return client.getId();
        });
        if (!booking.isAvailable(request.getTicketId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket is not available");
        }
        try {
            return transactions.execute(() -> response(cartItems.saveAndFlush(
                new CartItem(clientId, request.getTicketId(), request.getPassengerId()))));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This ticket and passenger are already in the cart", exception);
        }
    }

    public void delete(String subject, UUID cartItemId) {
        transactions.execute(() -> {
            Client client = client(subject);
            CartItem item = cartItems.findByCartItemIdAndClientId(cartItemId, client.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cart item not found"));
            cartItems.delete(item);
            return null;
        });
    }

    public JsonNode checkoutContext(String subject, List<UUID> cartItemIds) {
        if (cartItemIds == null || cartItemIds.isEmpty() || cartItemIds.size() > 100
                || cartItemIds.stream().distinct().count() != cartItemIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartItemIds must contain 1 to 100 unique UUIDs");
        }
        return transactions.execute(() -> {
            Client owner = client(subject);
            List<CartItem> items = cartItems.findAllByClientIdAndCartItemIdIn(owner.getId(), cartItemIds);
            if (items.size() != cartItemIds.size()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more cart items were not found");
            }
            ObjectNode result = mapper.createObjectNode();
            result.put("clientId", owner.getId());
            ObjectNode clientSnapshot = result.putObject("client");
            clientSnapshot.put("clientId", owner.getId());
            clientSnapshot.put("keycloakSubject", owner.getKeycloakSubject());
            if (owner.getPhone() == null) clientSnapshot.putNull("phone"); else clientSnapshot.put("phone", owner.getPhone());
            clientSnapshot.put("createdAt", owner.getCreatedAt().toString());
            clientSnapshot.put("updatedAt", owner.getUpdatedAt().toString());
            ArrayNode cart = result.putArray("cartItems");
            ObjectNode passengerSnapshots = result.putObject("passengers");
            for (CartItem item : items) {
                Passenger passenger = passengers.findByIdAndClient_Id(item.getPassengerId(), owner.getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Cart passenger is unavailable"));
                ObjectNode cartItem = cart.addObject();
                cartItem.put("cartItemId", item.getCartItemId().toString());
                cartItem.put("ticketId", item.getTicketId().toString());
                cartItem.put("passengerId", item.getPassengerId());
                cartItem.put("createdAt", item.getCreatedAt().toString());
                String key = passenger.getId().toString();
                if (!passengerSnapshots.has(key)) {
                    ObjectNode snapshot = passengerSnapshots.putObject(key);
                    snapshot.put("passengerId", passenger.getId());
                    snapshot.put("firstName", passenger.getFirstName());
                    snapshot.put("lastName", passenger.getLastName());
                    snapshot.put("hasNoPatronymic", passenger.isHasNoPatronymic());
                    snapshot.put("patronymic", passenger.getPatronymic());
                    snapshot.put("dateOfBirth", passenger.getDateOfBirth().toString());
                    if (passenger.getBenefit() != null) snapshot.put("benefitTypeCode", passenger.getBenefit().getCode());
                    else snapshot.putNull("benefitTypeCode");
                    documents.findByPassenger_Id(passenger.getId()).ifPresent(document -> {
                        ObjectNode doc = snapshot.putObject("document");
                        doc.put("documentTypeCode", document.getDocumentType().getCode());
                        doc.set("documentData", document.getDocumentData());
                    });
                }
            }
            return result;
        });
    }

    public JsonNode clearForOrder(Long clientId, UUID orderId, List<UUID> cartItemIds) {
        if (cartItemIds == null || cartItemIds.isEmpty() || cartItemIds.size() > 100
                || cartItemIds.stream().distinct().count() != cartItemIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartItemIds must contain 1 to 100 unique UUIDs");
        }
        ObjectNode request = mapper.createObjectNode();
        ArrayNode requested = request.putArray("cartItemIds");
        cartItemIds.forEach(id -> requested.add(id.toString()));
        return transactions.execute(() -> {
            var previous = operations.findByClientIdAndOrderIdAndOperationType(clientId, orderId, "CLEAR_FOR_ORDER").orElse(null);
            if (previous != null) {
                if (!previous.getRequestPayload().equals(request)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cart clear request does not match the original request");
                return previous.getResultPayload();
            }
            if (!clients.existsById(clientId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found");
            List<CartItem> found = cartItems.findAllByClientIdAndCartItemIdIn(clientId, cartItemIds);
            ObjectNode result = mapper.createObjectNode();
            ArrayNode removed = result.putArray("removedCartItems");
            for (CartItem item : found) {
                ObjectNode snapshot = removed.addObject();
                snapshot.put("cartItemId", item.getCartItemId().toString());
                snapshot.put("ticketId", item.getTicketId().toString());
                snapshot.put("passengerId", item.getPassengerId());
                snapshot.put("createdAt", item.getCreatedAt().toString());
            }
            ArrayNode notRemoved = result.putArray("notRemovedCartItemIds");
            cartItemIds.stream().filter(id -> found.stream().noneMatch(item -> item.getCartItemId().equals(id)))
                .forEach(id -> notRemoved.add(id.toString()));
            cartItems.deleteAll(found);
            operations.save(new com.fuzis.railbooking.clients.entity.CartOperation(clientId, orderId, "CLEAR_FOR_ORDER", request, result));
            return result;
        });
    }

    public JsonNode restoreForOrder(Long clientId, UUID orderId, JsonNode cartItemsToRestore) {
        if (cartItemsToRestore == null || !cartItemsToRestore.isArray() || cartItemsToRestore.isEmpty()
                || cartItemsToRestore.size() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartItems must contain 1 to 100 items");
        }

        List<CartItemRestoreData> restoreItems = new ArrayList<>();
        for (JsonNode item : cartItemsToRestore) {
            UUID itemId = parseUuid(item.path("cartItemId"));
            UUID ticketId = parseUuid(item.path("ticketId"));
            long passengerId = item.path("passengerId").asLong(-1);
            if (passengerId <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid passenger in cart restore request");
            }
            OffsetDateTime createdAt;
            try { createdAt = OffsetDateTime.parse(item.path("createdAt").asText()); }
            catch (RuntimeException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cart item creation timestamp");
            }
            restoreItems.add(new CartItemRestoreData(itemId, ticketId, passengerId, createdAt));
        }
        if (restoreItems.stream().map(CartItemRestoreData::cartItemId).distinct().count() != restoreItems.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart item IDs must be unique");
        }
        ObjectNode request = mapper.createObjectNode();
        request.set("cartItems", cartItemsToRestore);

        return transactions.execute(() -> {
            var previous = operations.findByClientIdAndOrderIdAndOperationType(clientId, orderId, "RESTORE_FOR_ORDER").orElse(null);
            if (previous != null) {
                if (!previous.getRequestPayload().equals(request)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Order cart restore request does not match the original request");
                return previous.getResultPayload();
            }
            if (!clients.existsById(clientId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Client not found");
            var clearOperation = operations.findByClientIdAndOrderIdAndOperationType(clientId, orderId, "CLEAR_FOR_ORDER")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Cart was not cleared for this order"));
            if (!clearOperation.getResultPayload().path("removedCartItems").equals(cartItemsToRestore)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only cart items removed by this order can be restored");
            }
            ObjectNode result = mapper.createObjectNode();
            ArrayNode restored = result.putArray("restoredCartItemIds");
            ArrayNode skipped = result.putArray("skippedCartItemIds");
            for (CartItemRestoreData item : restoreItems) {
                if (!passengers.existsByIdAndClient_Id(item.passengerId(), clientId)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid passenger in cart restore request");
                }
                if (cartItems.existsByClientIdAndTicketIdAndPassengerId(clientId, item.ticketId(), item.passengerId())) {
                    skipped.add(item.cartItemId().toString());
                    continue;
                }
                if (cartItems.existsById(item.cartItemId())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cart item ID is already in use");
                cartItems.save(new CartItem(clientId, item.ticketId(), item.passengerId(), item.cartItemId(), item.createdAt()));
                restored.add(item.cartItemId().toString());
            }
            operations.save(new com.fuzis.railbooking.clients.entity.CartOperation(clientId, orderId, "RESTORE_FOR_ORDER", request, result));
            return result;
        });
    }

    private static class CartItemRestoreData {
        private final UUID cartItemId;
        private final UUID ticketId;
        private final long passengerId;
        private final OffsetDateTime createdAt;

        private CartItemRestoreData(UUID cartItemId, UUID ticketId, long passengerId, OffsetDateTime createdAt) {
            this.cartItemId = cartItemId;
            this.ticketId = ticketId;
            this.passengerId = passengerId;
            this.createdAt = createdAt;
        }

        private UUID cartItemId() { return cartItemId; }
        private UUID ticketId() { return ticketId; }
        private long passengerId() { return passengerId; }
        private OffsetDateTime createdAt() { return createdAt; }
    }

    private UUID parseUuid(JsonNode node) {
        try { return UUID.fromString(node.asText()); }
        catch (RuntimeException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid UUID in cart operation"); }
    }

    private Client client(String subject) {
        return clients.findByKeycloakSubject(subject)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client profile not found"));
    }

    private CartItemResponse response(CartItem item) {
        return new CartItemResponse(item.getCartItemId(), item.getTicketId(), item.getPassengerId(), item.getCreatedAt());
    }
}
