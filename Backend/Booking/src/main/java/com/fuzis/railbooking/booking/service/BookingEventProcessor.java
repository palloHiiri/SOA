package com.fuzis.railbooking.booking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fuzis.railbooking.booking.client.TicketServiceClient;
import com.fuzis.railbooking.booking.entity.Booking;
import com.fuzis.railbooking.booking.entity.BookingHistory;
import com.fuzis.railbooking.booking.entity.BookingState;
import com.fuzis.railbooking.booking.entity.ChangeReason;
import com.fuzis.railbooking.booking.repository.BookingHistoryRepository;
import com.fuzis.railbooking.booking.repository.BookingCancellationRepository;
import com.fuzis.railbooking.booking.repository.BookingRepository;
import com.fuzis.railbooking.booking.repository.BookingStateRepository;
import com.fuzis.railbooking.booking.repository.ChangeReasonRepository;
import com.fuzis.railbooking.booking.repository.InboxMessageRepository;
import com.fuzis.railbooking.booking.repository.OutboxMessageRepository;
import com.fuzis.railbooking.booking.entity.OutboxMessage;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class BookingEventProcessor {
    private static final Logger log = LoggerFactory.getLogger(BookingEventProcessor.class);
    private final InboxMessageRepository inbox;
    private final OutboxMessageRepository outbox;
    private final ObjectMapper mapper;
    private final SerializableTransactionExecutor transactions;
    private final BookingRepository bookings;
    private final BookingHistoryRepository histories;
    private final BookingCancellationRepository cancellations;
    private final BookingStateRepository states;
    private final ChangeReasonRepository reasons;
    private final long lockDurationMillis;
    private final TicketServiceClient tickets;

    public BookingEventProcessor(InboxMessageRepository inbox, OutboxMessageRepository outbox, ObjectMapper mapper, SerializableTransactionExecutor transactions,
            BookingRepository bookings, BookingHistoryRepository histories, BookingCancellationRepository cancellations, BookingStateRepository states,
            ChangeReasonRepository reasons, TicketServiceClient tickets,
            @Value("${booking.reservation.lock-duration:30m}") java.time.Duration lockDuration) {
        this.inbox = inbox;
        this.outbox = outbox;
        this.mapper = mapper;
        this.transactions = transactions;
        this.bookings = bookings;
        this.histories = histories;
        this.cancellations = cancellations;
        this.states = states;
        this.reasons = reasons;
        this.tickets = tickets;
        this.lockDurationMillis = lockDuration.toMillis();
    }

    public void process(UUID inboxId, String eventType, String payload) {
        JsonNode envelope;
        try {
            envelope = mapper.readTree(payload);
        } catch (Exception exception) {
            throw new InvalidBookingEventException("Invalid Inbox JSON", exception);
        }
        if (envelope == null || !envelope.isObject()) {
            throw new InvalidBookingEventException("Inbox message must be a JSON object");
        }

        if (!List.of("BookingRequested", "BookingConfirmed", "RefundRequested", "BookingCancelled").contains(eventType)) {
            throw new InvalidBookingEventException("Unsupported booking event type: " + eventType);
        }

        JsonNode body = envelope.path("payload");
        if (!body.isObject()) {
            throw new InvalidBookingEventException("Inbox payload must be a JSON object");
        }

        UUID orderId = parseUuid(body.path("orderId"), "orderId");
        JsonNode ticketIdsNode = body.path("ticketIds");
        if (!ticketIdsNode.isArray() || ticketIdsNode.isEmpty() || ticketIdsNode.size() > 200) {
            throw new InvalidBookingEventException("ticketIds must contain 1 to 200 unique UUIDs");
        }

        List<UUID> ticketIds = new ArrayList<>();
        for (JsonNode id : ticketIdsNode) {
            ticketIds.add(parseUuid(id, "ticketId"));
        }
        if (ticketIds.stream().distinct().count() != ticketIds.size()) {
            throw new InvalidBookingEventException("ticketIds must contain 1 to 200 unique UUIDs");
        }
        ticketIds.sort(Comparator.comparing(UUID::toString));
        boolean allTicketsExist = !"BookingRequested".equals(eventType)
            || tickets.findExisting(ticketIds).containsAll(ticketIds);

        transactions.execute(() -> {
            Result result = switch (eventType) {
                case "BookingRequested" -> book(orderId, ticketIds, allTicketsExist);
                case "BookingConfirmed" -> confirm(orderId, ticketIds);
                case "RefundRequested" -> refund(orderId, ticketIds);
                case "BookingCancelled" -> cancel(orderId, ticketIds, UUID.fromString(envelope.path("eventId").asText()));
                default -> throw new IllegalArgumentException("Unsupported booking event type: " + eventType);
            };

            String resultType;
            String subject;
            if ("BookingRequested".equals(eventType)) {
                resultType = "BookingCompleted";
                subject = "railway.booking.orders.booking.completed";
            } else if ("BookingConfirmed".equals(eventType)) {
                resultType = "BookingConfirmationCompleted";
                subject = "railway.booking.orders.booking.confirmation.completed";
            } else if ("RefundRequested".equals(eventType)) {
                resultType = "RefundCompleted";
                subject = "railway.booking.orders.refund.completed";
            } else {
                resultType = "BookingCancellationCompleted";
                subject = "railway.booking.orders.booking.cancellation.completed";
            }
            log.info("Processed {} for order {}: success={}, reason={}", eventType, orderId, result.success(), result.reason());
            saveOutbox(envelope, resultType, subject, orderId, result);
            inbox.markProcessed(inboxId);
            return null;
        });
    }

    private UUID parseUuid(JsonNode value, String field) {
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new InvalidBookingEventException(field + " must be a valid UUID");
        }
        try {
            return UUID.fromString(value.asText());
        } catch (IllegalArgumentException exception) {
            throw new InvalidBookingEventException(field + " must be a valid UUID");
        }
    }

    private Result book(UUID orderId, List<UUID> ticketIds, boolean allTicketsExist) {
        if (cancellations.existsById(orderId)) return new Result(false, "ORDER_CANCELLED", ticketIds);
        if (!allTicketsExist) return new Result(false, "TICKET_NOT_FOUND", ticketIds);
        BookingState free = state("FREE");
        ensureRows(ticketIds, free);
        List<Booking> rows = lockRows(ticketIds);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (rows.size() == ticketIds.size() && rows.stream().allMatch(row -> historyExists(orderId, row, "REFUND_ORDER"))) {
            return new Result(false, "ORDER_ALREADY_REFUNDED", ticketIds);
        }
        if (rows.size() == ticketIds.size() && rows.stream().allMatch(row -> historyExists(orderId, row, "LOCK_TIMEOUT"))) {
            return new Result(false, "BOOKING_LOCK_EXPIRED", ticketIds);
        }
        boolean sameOrderLocked = rows.size() == ticketIds.size() && rows.stream()
            .allMatch(row -> "LOCKED".equals(row.getLastStatus().getCode()) && latestOrderMatches(orderId, row));
        if (sameOrderLocked) {
            return rows.stream().allMatch(row -> row.getLockExpiresAt() != null && row.getLockExpiresAt().isAfter(now))
                ? new Result(true, null, ticketIds) : new Result(false, "BOOKING_LOCK_EXPIRED", ticketIds);
        }
        boolean allBooked = rows.size() == ticketIds.size() && rows.stream()
            .allMatch(row -> "BOOKED".equals(row.getLastStatus().getCode())
                && historyExists(orderId, row, "BOOKING_CONFIRMED") && latestOrderMatches(orderId, row));
        if (allBooked) return new Result(true, null, ticketIds);
        if (rows.stream().anyMatch(row -> !"FREE".equals(row.getLastStatus().getCode()))) {
            return new Result(false, rows.stream().anyMatch(row -> "BOOKED".equals(row.getLastStatus().getCode()))
                ? "TICKET_ALREADY_BOOKED" : "TICKET_ALREADY_LOCKED", ticketIds);
        }

        BookingState locked = state("LOCKED");
        ChangeReason reason = reason("BOOKING_ORDER");
        OffsetDateTime expires = now.plusNanos(lockDurationMillis * 1_000_000L);
        for (Booking booking : rows) {
            booking.setLastStatus(locked);
            booking.setLockExpiresAt(expires);
            booking.setUpdatedAt(now);
            addHistory(booking, locked, reason, now, orderId);
        }
        bookings.saveAll(rows);
        return new Result(true, null, ticketIds);
    }

    private Result confirm(UUID orderId, List<UUID> ticketIds) {
        if (cancellations.existsById(orderId)) return new Result(false, "ORDER_CANCELLED", ticketIds);
        List<Booking> rows = lockRows(ticketIds);
        boolean alreadyDone = rows.size() == ticketIds.size() && rows.stream()
            .allMatch(row -> "BOOKED".equals(row.getLastStatus().getCode())
                && historyExists(orderId, row, "BOOKING_CONFIRMED") && latestOrderMatches(orderId, row));
        if (alreadyDone) return new Result(true, null, ticketIds);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (rows.size() != ticketIds.size() || rows.stream().anyMatch(row -> !"LOCKED".equals(row.getLastStatus().getCode())
                || row.getLockExpiresAt() == null || !row.getLockExpiresAt().isAfter(now)
                || !latestOrderMatches(orderId, row))) {
            return new Result(false, "BOOKING_LOCK_EXPIRED", ticketIds);
        }
        BookingState booked = state("BOOKED");
        ChangeReason reason = reason("BOOKING_CONFIRMED");
        for (Booking booking : rows) {
            booking.setLastStatus(booked);
            booking.setLockExpiresAt(null);
            booking.setUpdatedAt(now);
            addHistory(booking, booked, reason, now, orderId);
        }
        bookings.saveAll(rows);
        return new Result(true, null, ticketIds);
    }

    private Result refund(UUID orderId, List<UUID> ticketIds) {
        List<Booking> rows = lockRows(ticketIds);
        boolean alreadyDone = rows.size() == ticketIds.size() && rows.stream()
            .allMatch(row -> historyExists(orderId, row, "REFUND_ORDER"));
        if (alreadyDone) return new Result(true, null, ticketIds);
        if (rows.size() != ticketIds.size() || rows.stream().anyMatch(row -> !"BOOKED".equals(row.getLastStatus().getCode())
                || !historyExists(orderId, row, "BOOKING_CONFIRMED") || !latestOrderMatches(orderId, row))) {
            return new Result(false, "INVALID_BOOKING_STATE", ticketIds);
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        BookingState free = state("FREE");
        ChangeReason reason = reason("REFUND_ORDER");
        for (Booking booking : rows) {
            booking.setLastStatus(free);
            booking.setLockExpiresAt(null);
            booking.setUpdatedAt(now);
            addHistory(booking, free, reason, now, orderId);
        }
        bookings.saveAll(rows);
        return new Result(true, null, ticketIds);
    }

    private Result cancel(UUID orderId, List<UUID> ticketIds, UUID eventId) {
        cancellations.insertIfAbsent(orderId, eventId);
        List<Booking> rows = lockRows(ticketIds);
        if (rows.isEmpty()) return new Result(true, null, ticketIds);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        BookingState free = state("FREE");
        ChangeReason reason = reason("BOOKING_CANCELLED");
        for (Booking booking : rows) {
            if (!latestOrderMatches(orderId, booking)) continue;
            String current = booking.getLastStatus().getCode();
            if (!"LOCKED".equals(current) && !"BOOKED".equals(current)) continue;
            booking.setLastStatus(free);
            booking.setLockExpiresAt(null);
            booking.setUpdatedAt(now);
            if (!historyExists(orderId, booking, "BOOKING_CANCELLED")) {
                addHistory(booking, free, reason, now, orderId);
            }
        }
        bookings.saveAll(rows);
        return new Result(true, null, ticketIds);
    }

    private void ensureRows(List<UUID> ticketIds, BookingState free) {
        for (UUID ticketId : ticketIds) {
            bookings.insertIfAbsent(UUID.randomUUID(), ticketId, free.getId());
        }
    }

    private List<Booking> lockRows(List<UUID> ticketIds) {
        return bookings.findAllByTicketIdsForUpdate(ticketIds);
    }

    private boolean historyExists(UUID orderId, Booking booking, String reasonCode) {
        return histories.existsByOrderIdAndBooking_IdAndReason_Code(orderId, booking.getId(), reasonCode);
    }

    private boolean latestOrderMatches(UUID orderId, Booking booking) {
        return histories.findFirstByBooking_IdAndReason_CodeOrderByChangeDateDescIdDesc(booking.getId(), "BOOKING_ORDER")
            .map(BookingHistory::getOrderId)
            .filter(orderId::equals)
            .isPresent();
    }

    private void addHistory(Booking booking, BookingState state, ChangeReason reason, OffsetDateTime at, UUID orderId) {
        histories.save(new BookingHistory(booking, state, reason, at, orderId));
    }

    private BookingState state(String code) {
        return states.findByCode(code).orElseThrow(() -> new IllegalStateException("Booking state is missing: " + code));
    }

    private ChangeReason reason(String code) {
        return reasons.findByCode(code).orElseThrow(() -> new IllegalStateException("Booking change reason is missing: " + code));
    }

    private void saveOutbox(JsonNode incoming, String eventType, String subject, UUID orderId, Result result) {
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("eventId", UUID.randomUUID().toString());
            envelope.put("eventType", eventType);
            envelope.put("schemaVersion", 1);
            envelope.put("occurredAt", OffsetDateTime.now(ZoneOffset.UTC).toString());
            envelope.put("correlationId", incoming.path("correlationId").asText());
            envelope.put("causationId", incoming.path("eventId").asText());
            String workflowId = incoming.path("workflowInstanceId").asText();
            String taskRefName = incoming.path("payload").path("taskRefName").asText();
            if (!workflowId.isBlank() && !taskRefName.isBlank()) {
                envelope.put("workflowId", workflowId);
                envelope.put("taskRefName", taskRefName);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("orderId", orderId.toString());
            body.put("success", result.success());
            body.put("ticketIds", result.ticketIds().stream().map(UUID::toString).toList());
            body.put("reason", result.reason());
            envelope.put("payload", body);
            outbox.save(new OutboxMessage(UUID.randomUUID(), UUID.fromString((String) envelope.get("eventId")), subject, eventType, mapper.valueToTree(envelope)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not create Outbox event", exception);
        }
    }

    private record Result(boolean success, String reason, List<UUID> ticketIds) {}
}
