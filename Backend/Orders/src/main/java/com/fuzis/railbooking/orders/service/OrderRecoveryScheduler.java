package com.fuzis.railbooking.orders.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.orders.entity.Order;
import com.fuzis.railbooking.orders.repository.OrderOutboxRepository;
import com.fuzis.railbooking.orders.repository.OrderRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderRecoveryScheduler {
    private final OrderRepository orders;
    private final OrderOutboxRepository outbox;
    private final SerializableTransactionExecutor transactions;
    public OrderRecoveryScheduler(OrderRepository orders, OrderOutboxRepository outbox, SerializableTransactionExecutor transactions) {
        this.orders = orders; this.outbox = outbox; this.transactions = transactions;
    }

    @Scheduled(fixedDelayString = "${orders.scheduler.reconcile-interval:30s}")
    void failUnstartableOrders() {
        transactions.execute(() -> {
            List<Order> stale = orders.findByStatusAndCreatedAtBefore("CREATED", OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(10), PageRequest.of(0, 100));
            for (Order order : stale) {
                var message = outbox.findByEventId(order.getId()).orElse(null);
                if (message != null && message.getProcessingStateId() == 5) {
                    order.setStatus("FAILED"); order.setFailureCode("WORKFLOW_START_FAILED");
                    order.setFailureDescription("Conductor did not accept the purchase workflow after repeated attempts");
                    order.setUpdatedAt(OffsetDateTime.now(ZoneOffset.UTC));
                }
            }
            return null;
        });
    }
}
