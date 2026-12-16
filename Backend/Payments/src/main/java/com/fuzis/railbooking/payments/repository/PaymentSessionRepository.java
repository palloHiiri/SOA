package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentSession;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentSessionRepository extends JpaRepository<PaymentSession, UUID> {
    Optional<PaymentSession> findByOrderId(UUID orderId);
    Optional<PaymentSession> findByOrderIdAndClientSubject(UUID orderId, String clientSubject);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from PaymentSession s where s.orderId = :orderId") Optional<PaymentSession> findByOrderIdForUpdate(@Param("orderId") UUID orderId);
    Optional<PaymentSession> findByIdAndClientSubject(UUID id, String clientSubject);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from PaymentSession s where s.id = :id") Optional<PaymentSession> findForUpdate(@Param("id") UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from PaymentSession s where s.status = 'OPEN' and s.expiresAt <= CURRENT_TIMESTAMP") List<PaymentSession> findExpired();
}
