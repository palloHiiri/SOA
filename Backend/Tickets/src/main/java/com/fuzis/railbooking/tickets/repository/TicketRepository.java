package com.fuzis.railbooking.tickets.repository;

import com.fuzis.railbooking.tickets.entity.Ticket;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {
    @EntityGraph(attributePaths = "ticketType")
    List<Ticket> findAllByTripIdOrderByCarriageIdAscCarriageSeatIdAsc(Long tripId);

    @EntityGraph(attributePaths = "ticketType")
    List<Ticket> findAllByTicketIdIn(List<UUID> ticketIds);

    @Override
    @EntityGraph(attributePaths = "ticketType")
    Optional<Ticket> findById(UUID ticketId);

    @EntityGraph(attributePaths = "ticketType")
    List<Ticket> findAllByTripIdAndCarriageIdOrderByCarriageSeatId(Long tripId, Long carriageId);

    @EntityGraph(attributePaths = "ticketType")
    Optional<Ticket> findByTripIdAndCarriageIdAndCarriageSeatId(Long tripId, Long carriageId, Integer carriageSeatId);
}
