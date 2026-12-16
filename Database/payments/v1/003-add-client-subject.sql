--liquibase formatted sql

--changeset railbooking:payments-003-client-subject
ALTER TABLE payment_sessions ADD COLUMN client_subject VARCHAR(255);
CREATE INDEX idx_payment_sessions_client_subject ON payment_sessions(client_subject);
