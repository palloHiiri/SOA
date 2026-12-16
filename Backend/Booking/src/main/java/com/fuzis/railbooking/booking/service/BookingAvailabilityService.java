package com.fuzis.railbooking.booking.service;

import com.fuzis.railbooking.booking.client.TicketServiceClient;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.booking.dto.AvailabilityItem;
import com.fuzis.railbooking.booking.entity.Booking;
import com.fuzis.railbooking.booking.repository.BookingRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingAvailabilityService {
    private final BookingRepository bookings;
    private final TicketServiceClient tickets;
    private final SerializableTransactionExecutor transactions;

    public BookingAvailabilityService(BookingRepository bookings, TicketServiceClient tickets, SerializableTransactionExecutor transactions) {
        this.bookings = bookings;
        this.tickets = tickets;
        this.transactions = transactions;
    }

    public List<AvailabilityItem> checkTripAndCarriage(Long tripId, Long carriageId) {
        if (tripId == null || tripId <= 0 || carriageId == null || carriageId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tripId and carriageId must be positive");
        }
        List<UUID> ticketIds = tickets.findByTripAndCarriage(tripId, carriageId);
        if (ticketIds.isEmpty()) return List.of();
        return transactions.execute(() -> evaluate(ticketIds, ticketIds, true));
    }

    public List<AvailabilityItem> check(List<UUID> ticketIds) {
        if (ticketIds == null || ticketIds.isEmpty() || ticketIds.size() > 200
                || ticketIds.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(ticketIds).size() != ticketIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ticketIds must contain 1 to 200 unique UUIDs");
        }
        return transactions.execute(() -> evaluate(ticketIds, List.of(), false));
    }

    private List<AvailabilityItem> evaluate(List<UUID> ticketIds, List<UUID> knownExisting, boolean ticketsAlreadyChecked) {
        Map<UUID, Booking> current = new HashMap<>();
        bookings.findAllByTicketIds(ticketIds).forEach(booking -> current.put(booking.getTicketId(), booking));
        List<UUID> needTicketCheck = ticketIds.stream()
            .filter(id -> !current.containsKey(id) || "FREE".equals(current.get(id).getLastStatus().getCode()))
            .toList();
        List<UUID> existing = ticketsAlreadyChecked || needTicketCheck.isEmpty()
            ? knownExisting : tickets.findExisting(needTicketCheck);
        java.util.Set<UUID> existingSet = new HashSet<>(existing);
        for (UUID ticketId : ticketIds) {
            Booking booking = current.get(ticketId);
            if (booking != null && !"FREE".equals(booking.getLastStatus().getCode())) existingSet.add(ticketId);
        }
        List<AvailabilityItem> result = new ArrayList<>();
        for (UUID ticketId : ticketIds) {
            if (!existingSet.contains(ticketId)) {
                result.add(new AvailabilityItem(ticketId, false, null, false));
                continue;
            }
            Booking booking = current.get(ticketId);
            String state = booking == null ? "FREE" : booking.getLastStatus().getCode();
            result.add(new AvailabilityItem(ticketId, true, state, "FREE".equals(state)));
        }
        return result;
    }
}
