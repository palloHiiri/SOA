--liquibase formatted sql

--changeset railbooking-test-data:clients-001
INSERT INTO clients (keycloak_subject)
VALUES ('8b8b0e6e-0a25-4e66-a2e8-2c5f7c3b9a10')
ON CONFLICT (keycloak_subject) DO NOTHING;
