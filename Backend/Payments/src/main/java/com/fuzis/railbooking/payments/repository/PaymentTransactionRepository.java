package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentTransaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {
    Optional<PaymentTransaction> findBySession_IdAndIdempotencyKey(UUID sessionId, String idempotencyKey);
    @Query("select coalesce(max(t.attemptNumber), 0) from PaymentTransaction t where t.session.id = :sessionId")
    int findLastAttempt(@Param("sessionId") UUID sessionId);
    boolean existsBySession_IdAndStatus(UUID sessionId, String status);
    java.util.List<PaymentTransaction> findAllBySession_Id(UUID sessionId);
}
