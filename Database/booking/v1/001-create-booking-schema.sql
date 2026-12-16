--liquibase formatted sql

--changeset railbooking:booking-001-create-schema
CREATE TABLE booking_states (
    booking_status_id INTEGER PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL
);

INSERT INTO booking_states (booking_status_id, code, name) VALUES
    (1, 'FREE', 'Свободен'),
    (2, 'LOCKED', 'Временно заблокирован'),
    (3, 'BOOKED', 'Забронирован');

CREATE TABLE change_reasons (
    change_reason_id INTEGER PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL
);

INSERT INTO change_reasons (change_reason_id, code, name) VALUES
    (1, 'BOOKING_ORDER', 'Получен запрос на бронирование'),
    (2, 'BOOKING_CONFIRMED', 'Бронирование подтверждено оплатой'),
    (3, 'REFUND_ORDER', 'Получен запрос на возврат'),
    (4, 'LOCK_TIMEOUT', 'Истек срок временной блокировки');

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

CREATE TABLE bookings (
    booking_id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL UNIQUE,
    last_status_id INTEGER NOT NULL REFERENCES booking_states(booking_status_id),
    lock_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_bookings_expired_locks ON bookings(lock_expires_at)
    WHERE last_status_id = 2 AND lock_expires_at IS NOT NULL;

CREATE TABLE booking_histories (
    booking_history_id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(booking_id),
    booking_status_id INTEGER NOT NULL REFERENCES booking_states(booking_status_id),
    change_reason_id INTEGER NOT NULL REFERENCES change_reasons(change_reason_id),
    change_date TIMESTAMPTZ NOT NULL DEFAULT now(),
    booking_order_id UUID
);

CREATE INDEX idx_booking_histories_booking_date ON booking_histories(booking_id, change_date DESC);
CREATE INDEX idx_booking_histories_order ON booking_histories(booking_order_id) WHERE booking_order_id IS NOT NULL;
CREATE INDEX idx_booking_histories_latest_order ON booking_histories(booking_id, change_date DESC, booking_history_id DESC) WHERE change_reason_id = 1;
CREATE UNIQUE INDEX uq_booking_history_order_action ON booking_histories(booking_order_id, booking_id, change_reason_id)
    WHERE booking_order_id IS NOT NULL;

CREATE TABLE inbox_messages (
    inbox_id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processing_state_id INTEGER NOT NULL REFERENCES message_processing_states(processing_state_id),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(100),
    processed_at TIMESTAMPTZ,
    last_error TEXT
);

CREATE INDEX idx_inbox_pending ON inbox_messages(next_attempt_at, received_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_inbox_stale_processing ON inbox_messages(locked_at)
    WHERE processing_state_id = 2;

CREATE TABLE outbox_messages (
    outbox_id UUID PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    subject VARCHAR(200) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processing_state_id INTEGER NOT NULL REFERENCES message_processing_states(processing_state_id),
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    locked_at TIMESTAMPTZ,
    locked_by VARCHAR(100),
    published_at TIMESTAMPTZ,
    last_error TEXT
);

CREATE INDEX idx_outbox_pending ON outbox_messages(next_attempt_at, created_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_outbox_stale_processing ON outbox_messages(locked_at)
    WHERE processing_state_id = 2;
