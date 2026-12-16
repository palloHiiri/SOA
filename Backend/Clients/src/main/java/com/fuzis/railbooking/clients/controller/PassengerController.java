package com.fuzis.railbooking.clients.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import com.fuzis.railbooking.clients.dto.CreatePassengerRequest;
import com.fuzis.railbooking.clients.dto.PassengerDocumentRequest;
import com.fuzis.railbooking.clients.dto.PassengerDocumentResponse;
import com.fuzis.railbooking.clients.dto.PassengerResponse;
import com.fuzis.railbooking.clients.dto.UpdatePassengerRequest;
import com.fuzis.railbooking.clients.service.PassengerService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Пассажиры", description = "Управление пассажирами и их документами.")
@RestController
@RequestMapping("/api/v1/clients/me/passengers")
@Validated
public class PassengerController {
    private final PassengerService service;

    public PassengerController(PassengerService service) {
        this.service = service;
    }

    @GetMapping
    public List<PassengerResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(jwt.getSubject());
    }

    @PostMapping
    public ResponseEntity<PassengerResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                     @Valid @RequestBody CreatePassengerRequest request) {
        PassengerResponse response = service.create(jwt.getSubject(), request);
        return ResponseEntity.created(URI.create("/api/v1/clients/me/passengers/" + response.getId())).body(response);
    }

    @GetMapping("/{passengerId}")
    public PassengerResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive Long passengerId) {
        return service.get(jwt.getSubject(), passengerId);
    }

    @PatchMapping("/{passengerId}")
    public PassengerResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive Long passengerId,
                                    @Valid @RequestBody UpdatePassengerRequest request) {
        return service.update(jwt.getSubject(), passengerId, request);
    }

    @DeleteMapping("/{passengerId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable @Positive Long passengerId) {
        service.delete(jwt.getSubject(), passengerId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{passengerId}/document")
    public PassengerDocumentResponse replaceDocument(@AuthenticationPrincipal Jwt jwt,
            @PathVariable @Positive Long passengerId, @Valid @RequestBody PassengerDocumentRequest request) {
        return service.replaceDocument(jwt.getSubject(), passengerId, request);
    }

    @GetMapping("/{passengerId}/document")
    public PassengerDocumentResponse getDocument(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable @Positive Long passengerId) {
        return service.getDocument(jwt.getSubject(), passengerId);
    }
}
