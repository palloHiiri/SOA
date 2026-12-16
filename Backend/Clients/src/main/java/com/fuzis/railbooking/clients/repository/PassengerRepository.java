package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.Passenger;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassengerRepository extends JpaRepository<Passenger, Long> {
    List<Passenger> findAllByClient_IdOrderByIdAsc(Long clientId);
    Optional<Passenger> findByIdAndClient_Id(Long id, Long clientId);
    boolean existsByIdAndClient_Id(Long id, Long clientId);
}
