package com.fuzis.railbooking.payments.controller;

import com.fuzis.railbooking.payments.service.PaymentService;
import com.fuzis.railbooking.payments.dto.PaymentSessionResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Платежи", description = "Просмотр платёжных сессий текущего клиента.")
@RestController
@RequestMapping("/api/v1/payments/sessions")
public class PaymentController {
    private final PaymentService service;
    public PaymentController(PaymentService service) { this.service = service; }
    @GetMapping("/by-order/{orderId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Получить платёжную сессию своего заказа до завершения покупки")
    public PaymentSessionResponse byOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orderId) {
        return service.getByOrder(orderId, jwt.getSubject());
    }
    @GetMapping("/{paymentSessionId}")
    public PaymentSessionResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID paymentSessionId) {
        return service.get(paymentSessionId, jwt.getSubject());
    }
}
