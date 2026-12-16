--liquibase formatted sql

--changeset railbooking:orders-001-create-schema
CREATE TABLE orders (
    order_id UUID PRIMARY KEY,
    client_id BIGINT NOT NULL,
    status VARCHAR(32) NOT NULL,
    fulfillment_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    total_amount NUMERIC(19, 4) NOT NULL CHECK (total_amount > 0),
    currency_code VARCHAR(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    idempotency_key VARCHAR(128) NOT NULL,
    workflow_id VARCHAR(100),
    fulfillment_workflow_id VARCHAR(100),
    payment_session_id UUID,
    failure_code VARCHAR(80),
    failure_description VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    booking_success_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_orders_client_idempotency UNIQUE (client_id, idempotency_key),
    CONSTRAINT uq_orders_workflow UNIQUE (workflow_id),
    CONSTRAINT uq_orders_fulfillment_workflow UNIQUE (fulfillment_workflow_id),
    CONSTRAINT uq_orders_payment_session UNIQUE (payment_session_id),
    CONSTRAINT chk_orders_status CHECK (status IN (
        'CREATED', 'IN_PROGRESS', 'CANCELLING', 'BOOKING_SUCCESS', 'FAILED', 'SUCCESS'
    )),
    CONSTRAINT chk_orders_fulfillment_status CHECK (fulfillment_status IN (
        'PENDING', 'GENERATING', 'GENERATED', 'DELIVERING', 'COMPLETED', 'FAILED'
    )),
    CONSTRAINT chk_orders_completed_state CHECK (
        (status = 'SUCCESS' AND fulfillment_status = 'COMPLETED' AND completed_at IS NOT NULL)
        OR (status <> 'SUCCESS' AND fulfillment_status <> 'COMPLETED' AND completed_at IS NULL)
    ),
    CONSTRAINT chk_orders_booking_success_time CHECK (
        (status IN ('BOOKING_SUCCESS', 'SUCCESS') AND booking_success_at IS NOT NULL)
        OR (status NOT IN ('BOOKING_SUCCESS', 'SUCCESS') AND booking_success_at IS NULL)
    )
);

CREATE INDEX idx_orders_created_timeout ON orders(created_at)
    WHERE status = 'CREATED';
CREATE INDEX idx_orders_client_created ON orders(client_id, created_at DESC);
CREATE INDEX idx_orders_status_updated ON orders(status, updated_at);
CREATE INDEX idx_orders_fulfillment_pending ON orders(updated_at)
    WHERE status = 'BOOKING_SUCCESS' AND fulfillment_status IN ('PENDING', 'GENERATING', 'GENERATED', 'DELIVERING', 'FAILED');

CREATE TABLE order_passenger_snapshots (
    passenger_snapshot_id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES orders(order_id) ON DELETE CASCADE,
    source_passenger_id BIGINT NOT NULL,
    passenger_data JSONB NOT NULL CHECK (jsonb_typeof(passenger_data) = 'object'),
    document_data JSONB NOT NULL CHECK (jsonb_typeof(document_data) = 'object'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_order_passenger_snapshot UNIQUE (order_id, source_passenger_id),
    CONSTRAINT uq_order_passenger_snapshot_source_ref UNIQUE (order_id, passenger_snapshot_id, source_passenger_id)
);

CREATE TABLE order_items (
    order_item_id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES orders(order_id) ON DELETE CASCADE,
    ticket_id UUID NOT NULL,
    source_passenger_id BIGINT NOT NULL,
    passenger_snapshot_id UUID NOT NULL,
    price NUMERIC(19, 4) NOT NULL CHECK (price > 0),
    currency_code VARCHAR(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_order_item_passenger_snapshot
        FOREIGN KEY (order_id, passenger_snapshot_id, source_passenger_id)
        REFERENCES order_passenger_snapshots(order_id, passenger_snapshot_id, source_passenger_id),
    CONSTRAINT uq_order_item_ticket UNIQUE (order_id, ticket_id)
);

CREATE INDEX idx_order_items_ticket ON order_items(ticket_id);
CREATE INDEX idx_order_items_passenger ON order_items(order_id, source_passenger_id);

CREATE TABLE order_item_snapshots (
    order_item_id UUID PRIMARY KEY REFERENCES order_items(order_item_id) ON DELETE CASCADE,
    ticket_snapshot JSONB NOT NULL CHECK (jsonb_typeof(ticket_snapshot) = 'object'),
    pricing_snapshot JSONB NOT NULL CHECK (jsonb_typeof(pricing_snapshot) = 'object'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE order_cart_items (
    cart_item_id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES orders(order_id) ON DELETE CASCADE,
    ticket_id UUID NOT NULL,
    passenger_id BIGINT NOT NULL,
    original_created_at TIMESTAMPTZ NOT NULL,
    removed_by_checkout BOOLEAN NOT NULL DEFAULT FALSE,
    restored_at TIMESTAMPTZ,
    CONSTRAINT uq_order_cart_ticket UNIQUE (order_id, ticket_id),
    CONSTRAINT chk_order_cart_restore CHECK (restored_at IS NULL OR removed_by_checkout)
);

CREATE INDEX idx_order_cart_items_restore ON order_cart_items(order_id)
    WHERE removed_by_checkout = TRUE AND restored_at IS NULL;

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

CREATE INDEX idx_orders_inbox_pending ON inbox_messages(next_attempt_at, received_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_orders_inbox_stale ON inbox_messages(locked_at)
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

CREATE INDEX idx_orders_outbox_pending ON outbox_messages(next_attempt_at, created_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_orders_outbox_stale ON outbox_messages(locked_at)
    WHERE processing_state_id = 2;
