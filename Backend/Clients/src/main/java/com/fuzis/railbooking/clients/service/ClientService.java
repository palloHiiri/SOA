package com.fuzis.railbooking.clients.service;

import com.fuzis.railbooking.clients.dto.ClientResponse;
import com.fuzis.railbooking.clients.entity.Client;
import com.fuzis.railbooking.clients.repository.ClientRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClientService {
    private final ClientRepository repository;
    private final SerializableTransactionExecutor transactions;

    public ClientService(ClientRepository repository, SerializableTransactionExecutor transactions) {
        this.repository = repository;
        this.transactions = transactions;
    }

    public ClientResponse create(String subject) {
        try {
            return transactions.execute(() -> repository.findByKeycloakSubject(subject)
                .map(this::response)
                .orElseGet(() -> response(repository.saveAndFlush(new Client(subject, null)))));
        } catch (DataIntegrityViolationException exception) {
            return get(subject);
        }
    }

    public ClientResponse get(String subject) {
        return transactions.execute(() -> repository.findByKeycloakSubject(subject).map(this::response)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client profile not found")));
    }

    public ClientResponse updatePhone(String subject, String phone) {
        return transactions.execute(() -> {
            Client client = repository.findByKeycloakSubject(subject)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client profile not found"));
            client.setPhone(phone);
            return response(repository.save(client));
        });
    }

    private ClientResponse response(Client client) {
        return new ClientResponse(client.getId(), client.getPhone(),
            client.getCreatedAt() == null ? null : client.getCreatedAt().toString(),
            client.getUpdatedAt() == null ? null : client.getUpdatedAt().toString());
    }
}
