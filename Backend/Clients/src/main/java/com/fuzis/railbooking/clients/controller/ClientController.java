package com.fuzis.railbooking.clients.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import com.fuzis.railbooking.clients.dto.ClientResponse;
import com.fuzis.railbooking.clients.dto.PatchClientRequest;
import com.fuzis.railbooking.clients.service.ClientService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Профиль клиента", description = "Создание и изменение профиля текущего клиента.")
@RestController
@RequestMapping("/api/v1/clients/me")
public class ClientController {
    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    @PostMapping
    public ResponseEntity<ClientResponse> create(@AuthenticationPrincipal Jwt jwt) {
        ClientResponse response = clientService.create(jwt.getSubject());
        return ResponseEntity.created(URI.create("/api/v1/clients/me")).body(response);
    }

    @GetMapping
    public ClientResponse get(@AuthenticationPrincipal Jwt jwt) {
        return clientService.get(jwt.getSubject());
    }

    @PatchMapping
    public ClientResponse patch(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PatchClientRequest request) {
        return clientService.updatePhone(jwt.getSubject(), request.getPhone());
    }
}
