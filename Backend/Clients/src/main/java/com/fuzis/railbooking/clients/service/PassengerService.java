package com.fuzis.railbooking.clients.service;

import com.fuzis.railbooking.clients.dto.CreatePassengerRequest;
import com.fuzis.railbooking.clients.dto.PassengerDocumentRequest;
import com.fuzis.railbooking.clients.dto.PassengerDocumentResponse;
import com.fuzis.railbooking.clients.dto.PassengerResponse;
import com.fuzis.railbooking.clients.dto.UpdatePassengerRequest;
import com.fuzis.railbooking.clients.entity.Passenger;
import com.fuzis.railbooking.clients.entity.PassengerDocument;
import com.fuzis.railbooking.clients.repository.PassengerDocumentRepository;
import com.fuzis.railbooking.clients.repository.PassengerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fuzis.railbooking.clients.entity.Client;
import com.fuzis.railbooking.clients.repository.ClientRepository;
import com.fuzis.railbooking.common.utils.SerializableTransactionExecutor;
import com.fuzis.railbooking.clients.entity.BenefitType;
import com.fuzis.railbooking.clients.repository.BenefitTypeRepository;
import com.fuzis.railbooking.clients.entity.DocumentType;
import com.fuzis.railbooking.clients.repository.DocumentTypeRepository;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PassengerService {
    private final ClientRepository clients;
    private final PassengerRepository passengers;
    private final PassengerDocumentRepository documents;
    private final DocumentTypeRepository documentTypes;
    private final BenefitTypeRepository benefits;
    private final SerializableTransactionExecutor transactions;
    private final JsonSchemaFactory schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);

    public PassengerService(ClientRepository clients, PassengerRepository passengers,
                            PassengerDocumentRepository documents, DocumentTypeRepository documentTypes,
                            BenefitTypeRepository benefits, SerializableTransactionExecutor transactions) {
        this.clients = clients;
        this.passengers = passengers;
        this.documents = documents;
        this.documentTypes = documentTypes;
        this.benefits = benefits;
        this.transactions = transactions;
    }

    public List<PassengerResponse> list(String subject) {
        return transactions.execute(() -> {
            Client client = client(subject);
            return passengers.findAllByClient_IdOrderByIdAsc(client.getId()).stream().map(this::response).toList();
        });
    }

    public PassengerResponse get(String subject, Long passengerId) {
        return transactions.execute(() -> response(ownedPassenger(subject, passengerId)));
    }

    public PassengerResponse create(String subject, CreatePassengerRequest request) {
        validateNameFields(request.isHasNoPatronymic(), request.getPatronymic());
        return transactions.execute(() -> {
            DocumentType type = documentType(request.getDocument().getDocumentTypeId());
            validateDocument(type, request.getDocument().getDocumentData());
            Client client = client(subject);
            BenefitType benefit = benefit(request.getBenefitId());
            Passenger passenger = passengers.saveAndFlush(new Passenger(client, request.getFirstName().trim(),
                request.getLastName().trim(), request.isHasNoPatronymic(), normalizePatronymic(request.isHasNoPatronymic(), request.getPatronymic()),
                validateBirthDate(request.getDateOfBirth()), benefit));
            documents.saveAndFlush(new PassengerDocument(passenger, type, request.getDocument().getDocumentData()));
            return response(passenger);
        });
    }

    public PassengerResponse update(String subject, Long passengerId,
                                                        UpdatePassengerRequest request) {
        if (Boolean.TRUE.equals(request.getClearBenefit()) && request.getBenefitId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "benefitId and clearBenefit cannot be used together");
        }
        if (Boolean.TRUE.equals(request.getHasNoPatronymic()) && request.getPatronymic() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "patronymic must be null when hasNoPatronymic is true");
        }
        return transactions.execute(() -> {
            Passenger passenger = ownedPassenger(subject, passengerId);
            boolean hasNoPatronymic = request.getHasNoPatronymic() == null
                ? passenger.isHasNoPatronymic() : request.getHasNoPatronymic();
            String patronymic = request.getPatronymic() == null ? passenger.getPatronymic() : request.getPatronymic();
            if (Boolean.TRUE.equals(request.getHasNoPatronymic())) patronymic = null;
            if (request.getPatronymic() != null && request.getHasNoPatronymic() == null) hasNoPatronymic = false;
            validateNameFields(hasNoPatronymic, patronymic);
            BenefitType benefit = passenger.getBenefit();
            if (Boolean.TRUE.equals(request.getClearBenefit())) benefit = null;
            else if (request.getBenefitId() != null) benefit = benefit(request.getBenefitId());
            passenger.update(request.getFirstName() == null ? passenger.getFirstName() : request.getFirstName().trim(),
                request.getLastName() == null ? passenger.getLastName() : request.getLastName().trim(), hasNoPatronymic,
                normalizePatronymic(hasNoPatronymic, patronymic),
                request.getDateOfBirth() == null ? passenger.getDateOfBirth() : validateBirthDate(request.getDateOfBirth()), benefit);
            return response(passengers.save(passenger));
        });
    }

    public void delete(String subject, Long passengerId) {
        transactions.execute(() -> {
            passengers.delete(ownedPassenger(subject, passengerId));
            return null;
        });
    }

    public PassengerDocumentResponse getDocument(String subject, Long passengerId) {
        return transactions.execute(() -> {
            ownedPassenger(subject, passengerId);
            PassengerDocument document = documents.findByPassenger_Id(passengerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Passenger document not found"));
            return documentResponse(document);
        });
    }

    public PassengerDocumentResponse replaceDocument(String subject, Long passengerId,
            PassengerDocumentRequest request) {
        return transactions.execute(() -> {
            DocumentType type = documentType(request.getDocumentTypeId());
            validateDocument(type, request.getDocumentData());
            Passenger passenger = ownedPassenger(subject, passengerId);
            PassengerDocument document = documents.findByPassenger_Id(passengerId).orElse(null);
            if (document == null) {
                document = documents.save(new PassengerDocument(passenger, type, request.getDocumentData()));
            } else {
                document.replace(type, request.getDocumentData());
                document = documents.save(document);
            }
            return documentResponse(document);
        });
    }

    private Client client(String subject) {
        return clients.findByKeycloakSubject(subject)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Client profile not found"));
    }

    private Passenger ownedPassenger(String subject, Long passengerId) {
        Client client = client(subject);
        return passengers.findByIdAndClient_Id(passengerId, client.getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Passenger not found"));
    }

    private DocumentType documentType(Integer id) {
        return documentTypes.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown document type"));
    }

    private BenefitType benefit(Integer id) {
        if (id == null) return null;
        BenefitType benefit = benefits.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown benefit type"));
        if (!benefit.isActive()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Benefit type is inactive");
        return benefit;
    }

    private void validateDocument(DocumentType type, JsonNode data) {
        JsonSchema schema = schemaFactory.getSchema(type.getSchemaJson());
        Set<ValidationMessage> errors = schema.validate(data);
        if (!errors.isEmpty()) {
            String message = errors.stream().limit(5).map(ValidationMessage::getMessage).reduce((a, b) -> a + "; " + b).orElse("Invalid document");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document validation failed: " + message);
        }
    }

    private void validateNameFields(boolean hasNoPatronymic, String patronymic) {
        if (hasNoPatronymic && patronymic != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "patronymic must be null when hasNoPatronymic is true");
        }
        if (!hasNoPatronymic && (patronymic == null || patronymic.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "patronymic is required when hasNoPatronymic is false");
        }
    }

    private String normalizePatronymic(boolean hasNoPatronymic, String patronymic) {
        return hasNoPatronymic ? null : patronymic.trim();
    }

    private LocalDate validateBirthDate(LocalDate date) {
        if (date.isAfter(LocalDate.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "dateOfBirth cannot be in the future");
        return date;
    }

    private PassengerResponse response(Passenger passenger) {
        return new PassengerResponse(passenger.getId(), passenger.getFirstName(), passenger.getLastName(),
            passenger.isHasNoPatronymic(), passenger.getPatronymic(), passenger.getDateOfBirth(),
            passenger.getBenefit() == null ? null : passenger.getBenefit().getId(),
            passenger.getCreatedAt() == null ? null : passenger.getCreatedAt().toString(),
            passenger.getUpdatedAt() == null ? null : passenger.getUpdatedAt().toString());
    }

    private PassengerDocumentResponse documentResponse(PassengerDocument document) {
        return new PassengerDocumentResponse(document.getDocumentType().getId(),
            document.getDocumentType().getCode(), document.getDocumentType().getName(), document.getDocumentData());
    }
}
