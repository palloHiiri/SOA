package com.fuzis.railbooking.tickets.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.tickets.client.CatalogClient;
import com.fuzis.railbooking.tickets.dto.*;
import com.fuzis.railbooking.tickets.entity.Ticket;
import com.fuzis.railbooking.tickets.repository.*;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class TripInventoryService {

  private final CatalogClient catalogs;
  private final TicketRepository tickets;
  private final TicketTypeRepository types;
  private final TicketService ticketService;
  private final SerializableTransactionExecutor transactions;

  public List<TripSearchResponse> search(
    Long origin,
    Long destination,
    LocalDate date,
    String token
  ) {
    var trips = catalogs.search(origin, destination, date, token);
    return transactions.execute(() ->
      Arrays.stream(trips)
        .filter(trip ->
          trip.getDeparture().isAfter(java.time.OffsetDateTime.now())
        )
        .map(t ->
          new TripSearchResponse(
            t,
            tickets
              .findAllByTripIdOrderByCarriageIdAscCarriageSeatIdAsc(t.getId())
              .stream()
              .map(ticketService::response)
              .toList()
          )
        )
        .filter(t -> !t.getTickets().isEmpty())
        .toList()
    );
  }

  public List<TicketResponse> publish(Long id, String token) {
    var published = transactions.execute(() ->
      tickets
        .findAllByTripIdOrderByCarriageIdAscCarriageSeatIdAsc(id)
        .stream()
        .map(ticketService::response)
        .toList()
    );
    if (!published.isEmpty()) return published;
    var trip = catalogs.trip(id, token);
    if (
      !"PUBLISHED".equals(trip.getStatus())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Сначала опубликуйте расписание рейса"
    );
    if (
      !trip.getDeparture().isAfter(java.time.OffsetDateTime.now())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Рейс уже отправился"
    );
    var carriages = catalogs.carriages(trip.getTrainId(), token);
    if (carriages.length == 0) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "В составе нет вагонов"
    );
    return transactions.execute(() -> {
      var existing =
        tickets.findAllByTripIdOrderByCarriageIdAscCarriageSeatIdAsc(id);
      if (!existing.isEmpty()) return existing
        .stream()
        .map(ticketService::response)
        .toList();
      List<Ticket> inventory = new ArrayList<>();
      for (var carriage : carriages) {
        var type = types
          .findById(carriage.getTicketTypeId())
          .orElseThrow(() ->
            new ResponseStatusException(
              HttpStatus.CONFLICT,
              "Неизвестный тип билета вагона"
            )
          );
        for (
          int seat = 1;
          seat <= carriage.getSeatCount();
          seat++
        ) inventory.add(
          new Ticket(UUID.randomUUID(), id, carriage.getId(), seat, type)
        );
      }
      return tickets
        .saveAllAndFlush(inventory)
        .stream()
        .map(ticketService::response)
        .toList();
    });
  }
}
