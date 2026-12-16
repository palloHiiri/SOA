package com.fuzis.railbooking.payments.repository;

import java.util.UUID;

public interface PaymentInboxMessage {
    UUID getId();
    Integer getProcessingStateId();
    Integer getAttempts();
    String getPayload();
}
