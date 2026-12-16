package com.fuzis.railbooking.payments.repository;

import com.fuzis.railbooking.payments.entity.PaymentRefund;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, UUID> { }
