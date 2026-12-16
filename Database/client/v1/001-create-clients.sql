--liquibase formatted sql

--changeset railbooking:001-create-clients
CREATE TABLE clients (
    id BIGSERIAL PRIMARY KEY,
    keycloak_subject VARCHAR(255) NOT NULL UNIQUE,
    phone VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
