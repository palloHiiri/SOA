package com.fuzis.railbooking.clients.repository;

import com.fuzis.railbooking.clients.entity.Client;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientRepository extends JpaRepository<Client, Long> {
    Optional<Client> findByKeycloakSubject(String keycloakSubject);
    boolean existsByKeycloakSubject(String keycloakSubject);
}
