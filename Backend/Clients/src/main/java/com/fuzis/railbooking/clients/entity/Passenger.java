package com.fuzis.railbooking.clients.entity;

import com.fuzis.railbooking.clients.entity.Client;
import com.fuzis.railbooking.clients.entity.BenefitType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "passengers")
public class Passenger {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;
    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;
    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;
    @Column(name = "has_no_patronymic", nullable = false)
    private boolean hasNoPatronymic;
    @Column(length = 100)
    private String patronymic;
    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "benefit_id")
    private BenefitType benefit;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected Passenger() { }

    public Passenger(Client client, String firstName, String lastName, boolean hasNoPatronymic,
                     String patronymic, LocalDate dateOfBirth, BenefitType benefit) {
        this.client = client;
        this.firstName = firstName;
        this.lastName = lastName;
        this.hasNoPatronymic = hasNoPatronymic;
        this.patronymic = patronymic;
        this.dateOfBirth = dateOfBirth;
        this.benefit = benefit;
    }

    public void update(String firstName, String lastName, boolean hasNoPatronymic,
                       String patronymic, LocalDate dateOfBirth, BenefitType benefit) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.hasNoPatronymic = hasNoPatronymic;
        this.patronymic = patronymic;
        this.dateOfBirth = dateOfBirth;
        this.benefit = benefit;
    }

    public Long getId() { return id; }
    public Client getClient() { return client; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public boolean isHasNoPatronymic() { return hasNoPatronymic; }
    public String getPatronymic() { return patronymic; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public BenefitType getBenefit() { return benefit; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
