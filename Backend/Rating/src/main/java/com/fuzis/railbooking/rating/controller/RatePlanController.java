package com.fuzis.railbooking.rating.controller;

import com.fuzis.railbooking.rating.dto.CarriageRatePlanRequest;
import com.fuzis.railbooking.rating.dto.CarriageRatePlanResponse;
import com.fuzis.railbooking.rating.dto.CurrencyResponse;
import com.fuzis.railbooking.rating.dto.RatePlanRequest;
import com.fuzis.railbooking.rating.dto.RatePlanResponse;
import com.fuzis.railbooking.rating.dto.RatePlanVersionResponse;
import com.fuzis.railbooking.rating.service.RatePlanService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

@Tag(name = "Управление тарифами", description = "Администрирование тарифных планов и привязок к вагонам.")
@RestController
@Validated
@RequestMapping("/api/v1/rating")
public class RatePlanController {
    private final RatePlanService service;

    public RatePlanController(RatePlanService service) {
        this.service = service;
    }

    @GetMapping("/currencies")
    public List<CurrencyResponse> currencies() {
        return service.getCurrencies();
    }

    @GetMapping("/plans")
    public List<RatePlanResponse> plans() {
        return service.getAll();
    }

    @GetMapping("/plans/{id}")
    public RatePlanResponse getPlan(@PathVariable Integer id) {
        return service.get(id);
    }

    @PostMapping("/plans")
    public RatePlanResponse createPlan(@Valid @RequestBody RatePlanRequest request) {
        return service.create(request);
    }

    @PutMapping("/plans/{id}")
    public RatePlanResponse updatePlan(@PathVariable Integer id, @Valid @RequestBody RatePlanRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.update(id, request, jwt.getSubject());
    }

    @DeleteMapping("/plans/{id}")
    public ResponseEntity<Void> deletePlan(@PathVariable Integer id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/plans/{id}/versions")
    public List<RatePlanVersionResponse> versions(@PathVariable Integer id) {
        return service.getVersions(id);
    }

    @PutMapping("/carriages/{carriageId}/plan")
    public CarriageRatePlanResponse assign(@PathVariable @Positive Long carriageId,
            @Valid @RequestBody CarriageRatePlanRequest request) {
        return service.assign(carriageId, request.getRatePlanId());
    }

    @GetMapping("/carriages/{carriageId}/plan")
    public CarriageRatePlanResponse getCarriagePlan(@PathVariable @Positive Long carriageId) {
        return service.getCarriagePlan(carriageId);
    }
}
