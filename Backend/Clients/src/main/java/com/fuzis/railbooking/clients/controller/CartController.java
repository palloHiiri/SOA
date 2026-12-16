package com.fuzis.railbooking.clients.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import com.fuzis.railbooking.clients.dto.AddCartItemRequest;
import com.fuzis.railbooking.clients.dto.CartItemResponse;
import com.fuzis.railbooking.clients.service.CartService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Корзина", description = "Операции с корзиной текущего клиента.")
@RestController
@RequestMapping("/api/v1/clients/me/cart")
public class CartController {
    private final CartService service;

    public CartController(CartService service) {
        this.service = service;
    }

    @GetMapping
    public List<CartItemResponse> get(@AuthenticationPrincipal Jwt jwt) {
        return service.get(jwt.getSubject());
    }

    @PostMapping("/items")
    public ResponseEntity<CartItemResponse> add(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody AddCartItemRequest request) {
        CartItemResponse response = service.add(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/v1/clients/me/cart/items/" + response.getCartItemId())).body(response);
    }

    @DeleteMapping("/items/{cartItemId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID cartItemId) {
        service.delete(jwt.getSubject(), cartItemId);
        return ResponseEntity.noContent().build();
    }
}
