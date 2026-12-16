package com.fuzis.railbooking.tickets.service;

import com.fuzis.railbooking.tickets.dto.TicketTypeResponse;
import com.fuzis.railbooking.tickets.repository.TicketTypeRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class TicketTypeService {
    private final TicketTypeRepository repository;
    private final SerializableTransactionExecutor transactions;

    public TicketTypeService(TicketTypeRepository repository, SerializableTransactionExecutor transactions) {
        this.repository = repository;
        this.transactions = transactions;
    }

    public List<TicketTypeResponse> getAll() {
        return transactions.execute(() -> repository.findAllByOrderByTicketTypeId().stream()
            .map(type -> new TicketTypeResponse(type.getTicketTypeId(), type.getCode(), type.getName()))
            .toList());
    }
}
