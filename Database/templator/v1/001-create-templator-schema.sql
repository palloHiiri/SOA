--liquibase formatted sql

--changeset railbooking:templator-001-create-schema
CREATE TABLE message_processing_states (
    processing_state_id INTEGER PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(80) NOT NULL
);

INSERT INTO message_processing_states (processing_state_id, code, name) VALUES
    (1, 'PENDING', 'Ожидает обработки'),
    (2, 'PROCESSING', 'Обрабатывается'),
    (3, 'PROCESSED', 'Обработано'),
    (4, 'RETRY', 'Повторная попытка'),
    (5, 'FAILED', 'Ошибка обработки');

CREATE TABLE ticket_documents (
    document_id UUID PRIMARY KEY,
    order_id UUID NOT NULL UNIQUE,
    file_name VARCHAR(180) NOT NULL,
    content_type VARCHAR(80) NOT NULL CHECK (content_type = 'application/pdf'),
    content BYTEA NOT NULL CHECK (octet_length(content) > 0),
    ticket_count INTEGER NOT NULL CHECK (ticket_count BETWEEN 1 AND 100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_ticket_documents_created ON ticket_documents(created_at);

CREATE TABLE inbox_messages (
    inbox_id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processing_state_id INTEGER NOT NULL REFERENCES message_processing_states(processing_state_id),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(100),
    processed_at TIMESTAMPTZ,
    last_error TEXT
);

CREATE INDEX idx_templator_inbox_pending ON inbox_messages(next_attempt_at, received_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_templator_inbox_stale ON inbox_messages(locked_at)
    WHERE processing_state_id = 2;

CREATE TABLE outbox_messages (
    outbox_id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    subject VARCHAR(200) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processing_state_id INTEGER NOT NULL REFERENCES message_processing_states(processing_state_id),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(100),
    published_at TIMESTAMPTZ,
    last_error TEXT
);

CREATE INDEX idx_templator_outbox_pending ON outbox_messages(next_attempt_at, created_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_templator_outbox_stale ON outbox_messages(locked_at)
    WHERE processing_state_id = 2;
