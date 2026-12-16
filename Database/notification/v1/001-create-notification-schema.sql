--liquibase formatted sql

--changeset railbooking:notification-001-create-schema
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

CREATE TABLE notification_deliveries (
    delivery_id UUID PRIMARY KEY,
    order_id UUID NOT NULL UNIQUE,
    recipient VARCHAR(254) NOT NULL,
    document_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SENDING', 'SENT', 'FAILED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at TIMESTAMPTZ,
    last_error TEXT,
    CONSTRAINT chk_notification_delivery_sent_at CHECK (
        (status = 'SENT' AND sent_at IS NOT NULL) OR status <> 'SENT'
    )
);

CREATE INDEX idx_notification_deliveries_status ON notification_deliveries(status, created_at);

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
    last_error TEXT,
    CONSTRAINT chk_notification_inbox_lock CHECK (
        (locked_at IS NULL AND locked_by IS NULL) OR (locked_at IS NOT NULL AND locked_by IS NOT NULL)
    )
);

CREATE INDEX idx_notification_inbox_pending ON inbox_messages(next_attempt_at, received_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_notification_inbox_stale ON inbox_messages(locked_at)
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
    last_error TEXT,
    CONSTRAINT chk_notification_outbox_lock CHECK (
        (locked_at IS NULL AND locked_by IS NULL) OR (locked_at IS NOT NULL AND locked_by IS NOT NULL)
    )
);

CREATE INDEX idx_notification_outbox_pending ON outbox_messages(next_attempt_at, created_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_notification_outbox_stale ON outbox_messages(locked_at)
    WHERE processing_state_id = 2;
