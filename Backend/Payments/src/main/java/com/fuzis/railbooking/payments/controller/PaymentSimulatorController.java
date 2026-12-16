package com.fuzis.railbooking.payments.controller;

import com.fuzis.railbooking.payments.dto.PaymentAttemptRequest;
import com.fuzis.railbooking.payments.service.PaymentService;
import com.fuzis.railbooking.payments.dto.PaymentSessionResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@ConditionalOnProperty(prefix = "payments.simulator", name = "enabled", havingValue = "true")
@Tag(name = "Симулятор оплаты", description = "Локальная имитация успешных и отклонённых платёжных попыток.")
@RestController
@RequestMapping("/api/v1/payments/sessions")
public class PaymentSimulatorController {
    private final PaymentService service;
    public PaymentSimulatorController(PaymentService service) { this.service = service; }
    @PostMapping("/{paymentSessionId}/attempts")
    public PaymentSessionResponse attempt(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID paymentSessionId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody PaymentAttemptRequest request) {
        return service.attempt(paymentSessionId, jwt.getSubject(), key, request);
    }
}
