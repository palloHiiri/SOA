package com.fuzis.railbooking.tickets.service;

import com.fuzis.railbooking.tickets.dto.TicketResponse;
import com.fuzis.railbooking.tickets.dto.TicketPricingDataResponse;
import com.fuzis.railbooking.tickets.dto.TicketTypeResponse;
import com.fuzis.railbooking.tickets.entity.Ticket;
import com.fuzis.railbooking.tickets.repository.TicketRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketService {
    private final TicketRepository repository;
    private final SerializableTransactionExecutor transactions;

    public TicketService(TicketRepository repository, SerializableTransactionExecutor transactions) {
        this.repository = repository;
        this.transactions = transactions;
    }

    public List<UUID> findExistingIds(List<UUID> ticketIds) {
        return transactions.execute(() -> repository.findAllByTicketIdIn(ticketIds).stream().map(Ticket::getTicketId).toList());
    }

    public List<TicketPricingDataResponse> getPricingData(List<UUID> ticketIds) {
        return transactions.execute(() -> {
            java.util.Map<UUID, Ticket> found = repository.findAllByTicketIdIn(ticketIds).stream()
                .collect(java.util.stream.Collectors.toMap(Ticket::getTicketId, ticket -> ticket));
            return ticketIds.stream().filter(found::containsKey).map(found::get)
                .map(ticket -> new TicketPricingDataResponse(
                    ticket.getTicketId(), ticket.getCarriageId(), ticket.getTicketType().getCode(),
                    ticket.getTripId(), ticket.getCarriageSeatId(), ticket.getTicketType().getName()))
                .toList();
        });
    }

    public TicketResponse getById(UUID ticketId) {
        return transactions.execute(() -> repository.findById(ticketId)
            .map(this::response)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found")));
    }

    public List<TicketResponse> getByTripAndCarriage(Long tripId, Long carriageId) {
        return transactions.execute(() -> repository
            .findAllByTripIdAndCarriageIdOrderByCarriageSeatId(tripId, carriageId)
            .stream().map(this::response).toList());
    }

    public TicketResponse getByTripCarriageAndSeat(Long tripId, Long carriageId, Integer carriageSeatId) {
        return transactions.execute(() -> repository
            .findByTripIdAndCarriageIdAndCarriageSeatId(tripId, carriageId, carriageSeatId)
            .map(this::response)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found")));
    }

    public TicketResponse response(Ticket ticket) {
        return new TicketResponse(
            ticket.getTicketId(),
            ticket.getTripId(),
            ticket.getCarriageId(),
            ticket.getCarriageSeatId(),
            new TicketTypeResponse(
                ticket.getTicketType().getTicketTypeId(),
                ticket.getTicketType().getCode(),
                ticket.getTicketType().getName()),
            ticket.getCreatedAt());
    }
}
