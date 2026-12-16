--liquibase formatted sql

--changeset railbooking:004-create-passenger-document
CREATE TABLE passenger_document (
    id BIGSERIAL PRIMARY KEY,
    passenger_id BIGINT NOT NULL UNIQUE REFERENCES passengers(id) ON DELETE CASCADE,
    document_type_id INTEGER NOT NULL REFERENCES document_types(id) ON DELETE RESTRICT,
    document_data JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_passenger_document_type_id ON passenger_document(document_type_id);
