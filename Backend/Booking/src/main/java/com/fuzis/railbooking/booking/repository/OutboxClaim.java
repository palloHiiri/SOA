package com.fuzis.railbooking.booking.repository;
import java.util.UUID;
public interface OutboxClaim { UUID getId(); UUID getEventId(); String getSubject(); String getPayload(); Integer getAttempts(); }
