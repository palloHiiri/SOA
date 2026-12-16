package com.fuzis.railbooking.clients.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fuzis.railbooking.clients.service.CartService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/api/v1/clients")
public class InternalCartController {
    private final CartService cart;
    public InternalCartController(CartService cart) { this.cart = cart; }

    @GetMapping("/me/checkout-context")
    public JsonNode checkoutContext(@AuthenticationPrincipal Jwt jwt, @RequestParam List<UUID> cartItemIds) {
        return cart.checkoutContext(jwt.getSubject(), cartItemIds);
    }

    @PostMapping("/{clientId}/cart/clear-for-order")
    public JsonNode clear(@PathVariable Long clientId, @RequestBody JsonNode request) {
        return cart.clearForOrder(clientId, uuid(request.path("orderId")), uuidList(request.path("cartItemIds")));
    }

    @PostMapping("/{clientId}/cart/restore-for-order")
    public JsonNode restore(@PathVariable Long clientId, @RequestBody JsonNode request) {
        return cart.restoreForOrder(clientId, uuid(request.path("orderId")), request.path("cartItems"));
    }

    private UUID uuid(JsonNode value) {
        try { return UUID.fromString(value.asText()); }
        catch (RuntimeException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid orderId"); }
    }

    private List<UUID> uuidList(JsonNode value) {
        if (!value.isArray()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cartItemIds must be an array");
        try {
            return java.util.stream.StreamSupport.stream(value.spliterator(), false)
                .map(item -> UUID.fromString(item.asText())).toList();
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cart item UUID");
        }
    }
}
