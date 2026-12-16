package com.fuzis.railbooking.payments.service;

import com.fuzis.railbooking.payments.dto.PaymentCommand;
import com.fuzis.railbooking.payments.dto.PaymentCommandPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.payments.dto.PaymentAttemptRequest;
import com.fuzis.railbooking.payments.dto.PaymentSessionResponse;
import com.fuzis.railbooking.payments.entity.PaymentOutbox;
import com.fuzis.railbooking.payments.entity.PaymentOrderControl;
import com.fuzis.railbooking.payments.entity.PaymentRefund;
import com.fuzis.railbooking.payments.entity.PaymentSession;
import com.fuzis.railbooking.payments.entity.PaymentTransaction;
import com.fuzis.railbooking.payments.repository.PaymentOutboxRepository;
import com.fuzis.railbooking.payments.repository.PaymentOrderControlRepository;
import com.fuzis.railbooking.payments.repository.PaymentRefundRepository;
import com.fuzis.railbooking.payments.repository.PaymentSessionRepository;
import com.fuzis.railbooking.payments.repository.PaymentTransactionRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
    private final PaymentSessionRepository sessions;
    private final PaymentTransactionRepository transactionsRepository;
    private final PaymentRefundRepository refunds;
    private final PaymentOutboxRepository outbox;
    private final PaymentOrderControlRepository orderControls;
    private final SerializableTransactionExecutor transactions;
    private final ObjectMapper mapper;

    public PaymentService(PaymentSessionRepository sessions, PaymentTransactionRepository transactionsRepository,
            PaymentRefundRepository refunds, PaymentOutboxRepository outbox, PaymentOrderControlRepository orderControls,
            SerializableTransactionExecutor transactions, ObjectMapper mapper) {
        this.sessions = sessions; this.transactionsRepository = transactionsRepository; this.refunds = refunds;
        this.outbox = outbox; this.orderControls = orderControls; this.transactions = transactions; this.mapper = mapper;
    }

    public PaymentSessionResponse get(UUID sessionId, String clientSubject) {
        return transactions.execute(() -> {
            PaymentSession session = sessions.findByIdAndClientSubject(sessionId, clientSubject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
            return sessionJson(session, null);
        });
    }

    public PaymentSessionResponse getByOrder(UUID orderId, String clientSubject) {
        return transactions.execute(() -> sessionJson(sessions.findByOrderIdAndClientSubject(orderId, clientSubject)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found")), null));
    }

    public PaymentSessionResponse attempt(UUID sessionId, String clientSubject, String idempotencyKey, PaymentAttemptRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 128)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid Idempotency-Key header is required");
        return transactions.execute(() -> {
            PaymentSession session = sessions.findForUpdate(sessionId)
                .filter(value -> value.getClientSubject() != null && value.getClientSubject().equals(clientSubject))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
            boolean success = "SUCCESS".equals(request.getOutcome());
            var previous = transactionsRepository.findBySession_IdAndIdempotencyKey(sessionId, idempotencyKey);
            if (previous.isPresent()) {
                if (previous.get().isSucceeded() != success) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was already used with a different payment outcome");
                }
                return attemptJson(previous.get().isSucceeded(), session);
            }
            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            if (!"OPEN".equals(session.getStatus()) || !session.getExpiresAt().isAfter(now))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment session is not open");
            PaymentTransaction payment = transactionsRepository.save(new PaymentTransaction(session,
                transactionsRepository.findLastAttempt(sessionId) + 1, idempotencyKey, success));
            if (success) {
                session.paid(now);
                saveEvent(null, "PaymentSucceeded", "railway.payments.orders.payment.succeeded", session,
                    Map.of("paymentSessionId", session.getId().toString(), "orderId", session.getOrderId().toString(),
                        "success", true, "paymentTransactionId", payment.getId().toString(), "amount", session.getAmount(), "currencyCode", session.getCurrencyCode()));
            } else {
                saveEvent(null, "PaymentAttemptFailed", "railway.payments.orders.payment.attempt.failed", session,
                    Map.of("paymentSessionId", session.getId().toString(), "orderId", session.getOrderId().toString(),
                        "success", false, "paymentTransactionId", payment.getId().toString(), "failureCode", "SIMULATED_FAILURE"));
            }
            sessions.save(session);
            return attemptJson(success, session);
        });
    }

    public void createFromCommand(PaymentCommand command) {
        PaymentCommandPayload payload = command.getPayload();
        UUID orderId = payload.getOrderId();
        String clientSubject = payload.getClientSubject();
        BigDecimal amount = payload.getAmount();
        String workflowId = command.getWorkflowInstanceId();
        String createTaskRefName = payload.getTaskRefName();
        String paymentTaskRefName = payload.getPaymentTaskRefName();
        String currencyCode = payload.getCurrencyCode();
        Long clientId = payload.getClientId();

        if (orderId == null || amount == null || clientSubject == null || clientSubject.isBlank()
                || workflowId == null || workflowId.isBlank() || createTaskRefName == null || createTaskRefName.isBlank()
                || paymentTaskRefName == null || paymentTaskRefName.isBlank() || clientId == null || clientId <= 0
                || amount.signum() <= 0 || amount.scale() > 4 || amount.precision() > 19
                || amount.precision() - amount.scale() > 15 || clientSubject.length() > 255
                || workflowId.length() > 100 || createTaskRefName.length() > 100
                || paymentTaskRefName.length() > 100 || currencyCode == null || !currencyCode.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Invalid CreatePaymentSession payload");
        }

        transactions.execute(() -> {
            orderControls.insertIfAbsent(orderId);
            PaymentOrderControl control = orderControls.findForUpdate(orderId).orElseThrow();
            if (control.getCancelledAt() != null) {
                saveGenericEvent(command, "PaymentSessionCreated", "railway.payments.orders.session.created",
                    Map.of("success", false, "orderId", orderId.toString(), "cancelled", true, "reason", "ORDER_CANCELLED"));
                return null;
            }
            PaymentSession session = sessions.findByOrderIdForUpdate(orderId).orElse(null);
            if (session == null) {
                session = sessions.save(new PaymentSession(orderId, clientId, clientSubject,
                    workflowId, createTaskRefName, paymentTaskRefName, amount, currencyCode));
            } else if (!session.getClientId().equals(clientId) || !clientSubject.equals(session.getClientSubject())
                    || !workflowId.equals(session.getWorkflowId()) || !createTaskRefName.equals(session.getTaskRefName())
                    || !paymentTaskRefName.equals(session.getPaymentTaskRefName())
                    || session.getAmount().compareTo(amount) != 0 || !currencyCode.equals(session.getCurrencyCode())) {
                throw new IllegalArgumentException("Payment session already exists with different checkout data");
            }
            saveEvent(command, "PaymentSessionCreated", "railway.payments.orders.session.created", session,
                Map.of("success", true, "paymentSessionId", session.getId().toString(), "orderId", orderId.toString(),
                    "expiresAt", session.getExpiresAt().toString(), "amount", session.getAmount(), "currencyCode", session.getCurrencyCode()));
            return null;
        });
    }

    public void cancelFromCommand(PaymentCommand command) {
        PaymentCommandPayload payload = command.getPayload();
        UUID orderId = payload.getOrderId();
        if (orderId == null || command.getWorkflowInstanceId() == null || command.getWorkflowInstanceId().isBlank()
                || payload.getTaskRefName() == null || payload.getTaskRefName().isBlank()) {
            throw new IllegalArgumentException("Invalid CancelPaymentSession workflow metadata");
        }

        transactions.execute(() -> {
            orderControls.insertIfAbsent(orderId);
            PaymentOrderControl control = orderControls.findForUpdate(orderId).orElseThrow();
            if (control.getCancelledAt() == null) {
                control.setCancellationEventId(command.getEventId());
                control.setCancelledAt(OffsetDateTime.now(ZoneOffset.UTC));
            }
            PaymentSession session = sessions.findByOrderIdForUpdate(orderId).orElse(null);
            if (session == null) {
                saveGenericEvent(command, "PaymentCancellationCompleted", "railway.payments.orders.cancellation.completed",
                    Map.of("success", true, "orderId", orderId.toString(), "cancelled", true, "refunded", false, "result", "CANCELLED"));
                return null;
            }
            if ("OPEN".equals(session.getStatus()) || "EXPIRED".equals(session.getStatus())) {
                session.cancelling(OffsetDateTime.now(ZoneOffset.UTC));
                session.cancelled(OffsetDateTime.now(ZoneOffset.UTC));
            } else if ("PAID".equals(session.getStatus())) {
                PaymentTransaction captured = transactionsRepository.findAllBySession_Id(session.getId()).stream()
                    .filter(PaymentTransaction::isSucceeded).findFirst()
                    .orElseThrow(() -> new IllegalStateException("Paid session has no successful transaction"));
                session.cancelling(OffsetDateTime.now(ZoneOffset.UTC));
                refunds.save(new PaymentRefund(captured, "ORDER_CANCELLED"));
                saveEvent(command, "PaymentRefundCompleted", "railway.payments.orders.refund.completed", session,
                    Map.of("success", true, "orderId", orderId.toString(), "paymentSessionId", session.getId().toString(),
                        "paymentTransactionId", captured.getId().toString(), "amount", captured.getAmount(),
                        "currencyCode", session.getCurrencyCode()));
                session.refunded(OffsetDateTime.now(ZoneOffset.UTC));
            }
            sessions.save(session);
            saveEvent(command, "PaymentCancellationCompleted", "railway.payments.orders.cancellation.completed", session,
                Map.of("orderId", orderId.toString(), "paymentSessionId", session.getId().toString(),
                    "success", true, "cancelled", true, "refunded", "REFUNDED".equals(session.getStatus()),
                    "result", session.getStatus(), "reason", "ORDER_CANCELLED"));
            return null;
        });
    }

    public void expireSessions() {
        transactions.execute(() -> {
            for (PaymentSession session : sessions.findExpired()) {
                session.expired(OffsetDateTime.now(ZoneOffset.UTC));
                sessions.save(session);
                saveEvent(null, "PaymentSessionExpired", "railway.payments.orders.payment.session.expired", session,
                    Map.of("success", false, "orderId", session.getOrderId().toString(), "paymentSessionId", session.getId().toString(), "reason", "SESSION_EXPIRED"));
            }
            return null;
        });
    }

    private PaymentSessionResponse sessionJson(PaymentSession session, String attemptStatus) {
        return new PaymentSessionResponse(session.getId(), session.getOrderId(), session.getAmount(),
            session.getCurrencyCode(), session.getStatus(), session.getExpiresAt(), attemptStatus);
    }

    private PaymentSessionResponse attemptJson(boolean success, PaymentSession session) {
        return sessionJson(session, success ? "SUCCEEDED" : "FAILED");
    }

    private void saveEvent(PaymentCommand incoming, String type, String subject, PaymentSession session, Map<String, Object> payload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        UUID eventId = incoming == null ? UUID.randomUUID()
            : UUID.nameUUIDFromBytes((incoming.getEventId() + ":" + type).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        envelope.put("eventId", eventId.toString());
        envelope.put("eventType", type);
        envelope.put("schemaVersion", 1);
        envelope.put("occurredAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        envelope.put("correlationId", session.getOrderId().toString());
        String workflowId = incoming == null ? "" : incoming.getWorkflowInstanceId();
        String taskRefName = incoming == null || incoming.getPayload() == null ? "" : incoming.getPayload().getTaskRefName();
        if (workflowId == null || workflowId.isBlank()) workflowId = session.getWorkflowId() == null ? "" : session.getWorkflowId();
        if (taskRefName == null || taskRefName.isBlank()) taskRefName = session.getPaymentTaskRefName() == null ? "" : session.getPaymentTaskRefName();
        if (!workflowId.isBlank() && !taskRefName.isBlank()) {
            envelope.put("workflowId", workflowId);
            envelope.put("taskRefName", taskRefName);
        }
        if (incoming != null) envelope.put("causationId", incoming.getEventId().toString());
        envelope.put("payload", payload);
        if (!outbox.existsById(eventId)) outbox.save(new PaymentOutbox(eventId, subject, type, mapper.valueToTree(envelope)));
    }

    private void saveGenericEvent(PaymentCommand incoming, String type, String subject, Map<String, Object> payload) {
        UUID eventId = UUID.nameUUIDFromBytes((incoming.getEventId() + ":" + type).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId.toString());
        envelope.put("eventType", type);
        envelope.put("schemaVersion", 1);
        envelope.put("occurredAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
        envelope.put("correlationId", incoming.getCorrelationId() == null ? incoming.getPayload().getOrderId().toString() : incoming.getCorrelationId());
        envelope.put("causationId", incoming.getEventId().toString());
        String workflowId = incoming.getWorkflowInstanceId();
        String taskRefName = incoming.getPayload().getTaskRefName();
        if (workflowId != null && !workflowId.isBlank() && taskRefName != null && !taskRefName.isBlank()) {
            envelope.put("workflowId", workflowId);
            envelope.put("taskRefName", taskRefName);
        }
        envelope.put("payload", payload);
        if (!outbox.existsById(eventId)) outbox.save(new PaymentOutbox(eventId, subject, type, mapper.valueToTree(envelope)));
    }

}
