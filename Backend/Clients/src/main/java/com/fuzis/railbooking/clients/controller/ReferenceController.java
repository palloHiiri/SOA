package com.fuzis.railbooking.clients.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import com.fuzis.railbooking.clients.dto.BenefitTypeResponse;
import com.fuzis.railbooking.clients.dto.DocumentTypeResponse;
import com.fuzis.railbooking.clients.service.ReferenceService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Справочники", description = "Получение типов документов и льгот.")
@RestController
@RequestMapping("/api/v1")
public class ReferenceController {
    private final ReferenceService service;

    public ReferenceController(ReferenceService service) {
        this.service = service;
    }

    @GetMapping("/document-types")
    public List<DocumentTypeResponse> documentTypes() {
        return service.documentTypes();
    }

    @GetMapping("/benefit-types")
    public List<BenefitTypeResponse> benefitTypes() {
        return service.benefitTypes();
    }
}
