package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.PassengerDocument;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassengerDocumentRepository extends JpaRepository<PassengerDocument, Long> {
    Optional<PassengerDocument> findByPassenger_Id(Long passengerId);
}
