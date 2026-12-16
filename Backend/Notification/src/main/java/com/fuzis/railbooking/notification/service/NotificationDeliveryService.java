package com.fuzis.railbooking.notification.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.notification.entity.NotificationDelivery;
import com.fuzis.railbooking.notification.repository.NotificationDeliveryRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class NotificationDeliveryService {
    private final NotificationDeliveryRepository deliveries;
    private final SerializableTransactionExecutor transactions;

    public NotificationDeliveryService(NotificationDeliveryRepository deliveries, SerializableTransactionExecutor transactions) {
        this.deliveries = deliveries;
        this.transactions = transactions;
    }

    public NotificationDelivery prepare(UUID orderId, String recipient, UUID documentId) {
        return transactions.execute(() -> {
            NotificationDelivery delivery = deliveries.findByOrderId(orderId).orElse(null);
            if (delivery == null) {
                delivery = new NotificationDelivery();
                delivery.setId(UUID.nameUUIDFromBytes(("railbooking-delivery:" + orderId).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                delivery.setOrderId(orderId);
                delivery.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
                delivery.setAttemptCount(0);
            }
            if ("SENT".equals(delivery.getStatus())) return delivery;
            delivery.setRecipient(recipient);
            delivery.setDocumentId(documentId);
            delivery.setStatus("SENDING");
            delivery.setAttemptCount(delivery.getAttemptCount() + 1);
            delivery.setLastError(null);
            return deliveries.saveAndFlush(delivery);
        });
    }

    public void markSent(UUID deliveryId) {
        transactions.execute(() -> {
            NotificationDelivery delivery = deliveries.findById(deliveryId).orElseThrow();
            delivery.setStatus("SENT");
            delivery.setSentAt(OffsetDateTime.now(ZoneOffset.UTC));
            delivery.setLastError(null);
            deliveries.save(delivery);
            return null;
        });
    }

    public void markFailed(UUID deliveryId, String reason) {
        transactions.execute(() -> {
            NotificationDelivery delivery = deliveries.findById(deliveryId).orElseThrow();
            delivery.setStatus("FAILED");
            delivery.setLastError(reason == null ? "DELIVERY_FAILED" : reason.substring(0, Math.min(500, reason.length())));
            deliveries.save(delivery);
            return null;
        });
    }
}
