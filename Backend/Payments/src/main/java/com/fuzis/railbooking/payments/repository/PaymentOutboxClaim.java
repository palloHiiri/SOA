package com.fuzis.railbooking.payments.repository;
import java.util.UUID;
public interface PaymentOutboxClaim { UUID getId(); UUID getEventId(); String getSubject(); String getPayload(); Integer getAttempts(); }
