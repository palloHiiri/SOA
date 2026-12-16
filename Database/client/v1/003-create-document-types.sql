--liquibase formatted sql

--changeset railbooking:003-create-document-types
CREATE TABLE document_types (
    id SERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    schema_json JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO document_types (code, name, schema_json)
VALUES (
    'RU_PASSPORT',
    'Паспорт гражданина Российской Федерации',
    '{"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","additionalProperties":false,"required":["series","number","issuedAt"],"properties":{"series":{"type":"string","pattern":"^[0-9]{4}$"},"number":{"type":"string","pattern":"^[0-9]{6}$"},"issuedAt":{"type":"string","format":"date"},"issuedBy":{"type":"string","minLength":1,"maxLength":500},"departmentCode":{"type":"string","pattern":"^[0-9]{3}-[0-9]{3}$"}}}'::jsonb
);
