package com.fuzis.railbooking.templator.repository;

import java.util.UUID;

public interface TemplateInboxClaim {
    UUID getId();
    UUID getEventId();
    String getPayload();
    Integer getAttempts();
}
