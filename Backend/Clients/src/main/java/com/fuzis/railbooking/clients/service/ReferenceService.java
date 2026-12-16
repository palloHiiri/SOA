package com.fuzis.railbooking.clients.service;

import com.fuzis.railbooking.clients.dto.BenefitTypeResponse;
import com.fuzis.railbooking.clients.dto.DocumentTypeResponse;
import com.fuzis.railbooking.clients.repository.BenefitTypeRepository;
import com.fuzis.railbooking.clients.repository.DocumentTypeRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ReferenceService {
    private final DocumentTypeRepository documentTypes;
    private final BenefitTypeRepository benefitTypes;
    private final SerializableTransactionExecutor transactions;

    public ReferenceService(DocumentTypeRepository documentTypes, BenefitTypeRepository benefitTypes,
                            SerializableTransactionExecutor transactions) {
        this.documentTypes = documentTypes;
        this.benefitTypes = benefitTypes;
        this.transactions = transactions;
    }

    public List<DocumentTypeResponse> documentTypes() {
        return transactions.execute(() -> documentTypes.findAllByOrderByIdAsc().stream()
            .map(type -> new DocumentTypeResponse(type.getId(), type.getCode(), type.getName(), type.getSchemaJson())).toList());
    }

    public List<BenefitTypeResponse> benefitTypes() {
        return transactions.execute(() -> benefitTypes.findAllByActiveTrueOrderByIdAsc().stream()
            .map(type -> new BenefitTypeResponse(type.getId(), type.getCode(), type.getName(), type.getDescription())).toList());
    }
}
