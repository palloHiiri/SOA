package com.fuzis.railbooking.templator.repository;

import java.util.UUID;

public interface TemplateOutboxClaim {
    UUID getId();
    UUID getEventId();
    String getSubject();
    String getPayload();
    Integer getAttempts();
}
