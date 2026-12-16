package com.fuzis.railbooking.orders.controller;

import com.fuzis.railbooking.orders.dto.CreateOrderRequest;
import com.fuzis.railbooking.orders.dto.OrderResponse;
import com.fuzis.railbooking.orders.dto.OrderPageResponse;
import com.fuzis.railbooking.orders.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

@Tag(name = "Заказы", description = "Оформление заказов и просмотр их состояния.")
@RestController
@Validated
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }

    @PostMapping
    @Operation(summary = "Оформить заказ", description = "Создает заказ по выбранным элементам корзины и запускает процесс бронирования.")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@Valid @RequestBody CreateOrderRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey, @AuthenticationPrincipal Jwt jwt) {
        return service.create(request, idempotencyKey, jwt.getTokenValue(), jwt.getSubject(), jwt.getClaimAsString("email"));
    }

    @GetMapping
    @Operation(summary = "Получить список своих заказов", description = "Возвращает только заказы с subject текущего JWT; персональные и документные snapshots не включаются.")
    public OrderPageResponse list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.listMine(jwt.getSubject(), page, size);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Получить заказ", description = "Возвращает состояние заказа текущего клиента.")
    public OrderResponse get(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        return service.get(orderId, jwt.getSubject());
    }
}
