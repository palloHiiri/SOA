package com.fuzis.railbooking.fleet.service;

import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.fleet.dto.*;
import com.fuzis.railbooking.fleet.entity.*;
import com.fuzis.railbooking.fleet.repository.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class CatalogService {

  private final SerializableTransactionExecutor transactions;
  private final DepotRepository depotRepository;
  private final TrainRepository trainRepository;
  private final CarriageRepository carriageRepository;

  public List<Depot> depots() {
    return transactions.execute(() ->
      depotRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Depot depot(Long id) {
    return transactions.execute(() ->
      depotRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Depot createDepot(DepotRequest request) {
    return transactions.execute(() -> {
      Depot result = new Depot();
      result.setName(request.getName());
      result.setCity(request.getCity());
      return depotRepository.saveAndFlush(result);
    });
  }

  public List<Train> trains() {
    return transactions.execute(() ->
      trainRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Train train(Long id) {
    return transactions.execute(() ->
      trainRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Train createTrain(TrainRequest request) {
    return transactions.execute(() -> {
      depotRepository
        .findById(request.getDepotId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Депо не найдено")
        );
      Train result = new Train();
      result.setNumber(request.getNumber());
      result.setDepotId(request.getDepotId());
      return trainRepository.saveAndFlush(result);
    });
  }

  public List<Carriage> carriages() {
    return transactions.execute(() ->
      carriageRepository.findAll(org.springframework.data.domain.Sort.by("id"))
    );
  }

  public Carriage carriage(Long id) {
    return transactions.execute(() ->
      carriageRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND))
    );
  }

  public Carriage createCarriage(CarriageRequest request) {
    return transactions.execute(() -> {
      trainRepository
        .findById(request.getTrainId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Состав не найден")
        );
      Carriage result = new Carriage();
      result.setTrainId(request.getTrainId());
      result.setNumber(request.getNumber());
      result.setSeatCount(request.getSeatCount());
      result.setTicketTypeId(request.getTicketTypeId());
      return carriageRepository.saveAndFlush(result);
    });
  }

  public List<Carriage> carriagesByTrain(Long trainId) {
    return transactions.execute(() ->
      carriageRepository.findByTrainIdOrderByNumber(trainId)
    );
  }

  public Depot updateDepot(Long id, DepotRequest request) {
    return transactions.execute(() -> {
      var result = depotRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      result.setName(request.getName());
      result.setCity(request.getCity());
      return depotRepository.saveAndFlush(result);
    });
  }

  public void deleteDepot(Long id) {
    transactions.execute(() -> {
      var result = depotRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      depotRepository.delete(result);
      depotRepository.flush();
      return null;
    });
  }

  public Train updateTrain(Long id, TrainRequest request) {
    return transactions.execute(() -> {
      var result = trainRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      depotRepository
        .findById(request.getDepotId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Депо не найдено")
        );
      result.setNumber(request.getNumber());
      result.setDepotId(request.getDepotId());
      return trainRepository.saveAndFlush(result);
    });
  }

  public void deleteTrain(Long id) {
    transactions.execute(() -> {
      var result = trainRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      trainRepository.delete(result);
      trainRepository.flush();
      return null;
    });
  }

  public Carriage updateCarriage(Long id, CarriageRequest request) {
    return transactions.execute(() -> {
      var result = carriageRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      trainRepository
        .findById(request.getTrainId())
        .orElseThrow(() ->
          new ResponseStatusException(HttpStatus.NOT_FOUND, "Состав не найден")
        );
      result.setTrainId(request.getTrainId());
      result.setNumber(request.getNumber());
      result.setSeatCount(request.getSeatCount());
      result.setTicketTypeId(request.getTicketTypeId());
      return carriageRepository.saveAndFlush(result);
    });
  }

  public void deleteCarriage(Long id) {
    transactions.execute(() -> {
      var result = carriageRepository
        .findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
      carriageRepository.delete(result);
      carriageRepository.flush();
      return null;
    });
  }
}
