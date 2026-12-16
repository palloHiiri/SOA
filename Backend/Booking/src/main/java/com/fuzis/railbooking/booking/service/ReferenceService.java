package com.fuzis.railbooking.booking.service;

import com.fuzis.railbooking.booking.dto.ReferenceResponse;
import com.fuzis.railbooking.booking.repository.BookingStateRepository;
import com.fuzis.railbooking.booking.repository.ChangeReasonRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ReferenceService {
    private final BookingStateRepository states;
    private final ChangeReasonRepository reasons;
    private final SerializableTransactionExecutor transactions;

    public ReferenceService(BookingStateRepository states, ChangeReasonRepository reasons, SerializableTransactionExecutor transactions) {
        this.states = states;
        this.reasons = reasons;
        this.transactions = transactions;
    }

    public List<ReferenceResponse> states() {
        return transactions.execute(() -> states.findAllByOrderById().stream().map(s -> new ReferenceResponse(s.getId(), s.getCode(), s.getName())).toList());
    }

    public List<ReferenceResponse> reasons() {
        return transactions.execute(() -> reasons.findAllByOrderById().stream().map(r -> new ReferenceResponse(r.getId(), r.getCode(), r.getName())).toList());
    }
}
