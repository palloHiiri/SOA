--liquibase formatted sql

--changeset railbooking:002-create-passengers
CREATE TABLE passengers (
    id BIGSERIAL PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
    first_name VARCHAR(100) NOT NULL CHECK (length(btrim(first_name)) > 0),
    last_name VARCHAR(100) NOT NULL CHECK (length(btrim(last_name)) > 0),
    has_no_patronymic BOOLEAN NOT NULL DEFAULT FALSE,
    patronymic VARCHAR(100),
    date_of_birth DATE NOT NULL CHECK (date_of_birth <= CURRENT_DATE),
    benefit_id INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_passengers_patronymic CHECK (
        (has_no_patronymic = TRUE AND patronymic IS NULL)
        OR (has_no_patronymic = FALSE AND patronymic IS NOT NULL AND length(btrim(patronymic)) > 0)
    ),
    CONSTRAINT uq_passengers_client_id_id UNIQUE (client_id, id)
);
CREATE INDEX idx_passengers_client_id ON passengers(client_id);
