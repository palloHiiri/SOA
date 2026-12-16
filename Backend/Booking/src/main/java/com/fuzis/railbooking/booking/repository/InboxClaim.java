package com.fuzis.railbooking.booking.repository;
import java.util.UUID;
public interface InboxClaim { UUID getId(); String getEventType(); String getPayload(); Integer getAttempts(); }
