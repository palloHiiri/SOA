--liquibase formatted sql

--changeset railbooking:payments-001-create-schema
CREATE TABLE payment_sessions (
    payment_session_id UUID PRIMARY KEY,
    order_id UUID NOT NULL UNIQUE,
    client_id BIGINT NOT NULL,
    amount NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency_code VARCHAR(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    expires_at TIMESTAMPTZ NOT NULL,
    cancel_requested_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    expired_at TIMESTAMPTZ,
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_payment_session_expiration CHECK (expires_at > created_at),
    CONSTRAINT chk_payment_session_status CHECK (status IN (
        'OPEN', 'PAID', 'CANCELLING', 'CANCELLED', 'EXPIRED', 'REFUND_PENDING', 'REFUNDING', 'REFUNDED'
    )),
    CONSTRAINT chk_payment_session_cancelled CHECK (
        (status IN ('CANCELLED', 'REFUND_PENDING', 'REFUNDING', 'REFUNDED') AND cancelled_at IS NOT NULL)
        OR (status NOT IN ('CANCELLED', 'REFUND_PENDING', 'REFUNDING', 'REFUNDED') AND cancelled_at IS NULL)
    ),
    CONSTRAINT chk_payment_session_expired CHECK (
        (status = 'EXPIRED' AND expired_at IS NOT NULL)
        OR (status <> 'EXPIRED' AND expired_at IS NULL)
    ),
    CONSTRAINT chk_payment_session_paid CHECK (
        (status IN ('PAID', 'REFUND_PENDING', 'REFUNDING', 'REFUNDED') AND paid_at IS NOT NULL)
        OR (status NOT IN ('PAID', 'REFUND_PENDING', 'REFUNDING', 'REFUNDED') AND paid_at IS NULL)
    )
);

CREATE INDEX idx_payment_sessions_expiration ON payment_sessions(expires_at)
    WHERE status = 'OPEN';
CREATE INDEX idx_payment_sessions_status_updated ON payment_sessions(status, updated_at);

CREATE TABLE payment_transactions (
    payment_transaction_id UUID PRIMARY KEY,
    payment_session_id UUID NOT NULL REFERENCES payment_sessions(payment_session_id),
    attempt_number INTEGER NOT NULL CHECK (attempt_number > 0),
    idempotency_key VARCHAR(128) NOT NULL,
    provider_code VARCHAR(40) NOT NULL DEFAULT 'SIMULATOR',
    provider_transaction_id VARCHAR(150),
    amount NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    currency_code VARCHAR(3) NOT NULL CHECK (currency_code ~ '^[A-Z]{3}$'),
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    failure_code VARCHAR(80),
    failure_description VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ,
    CONSTRAINT uq_payment_transaction_attempt UNIQUE (payment_session_id, attempt_number),
    CONSTRAINT uq_payment_transaction_idempotency UNIQUE (payment_session_id, idempotency_key),
    CONSTRAINT uq_payment_provider_transaction UNIQUE (provider_code, provider_transaction_id),
    CONSTRAINT chk_payment_transaction_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT chk_payment_transaction_completion CHECK (
        (status = 'PENDING' AND completed_at IS NULL)
        OR (status IN ('SUCCEEDED', 'FAILED') AND completed_at IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_payment_session_pending_transaction ON payment_transactions(payment_session_id)
    WHERE status = 'PENDING';
CREATE INDEX idx_payment_transactions_session_created ON payment_transactions(payment_session_id, created_at DESC);

CREATE TABLE payment_refunds (
    payment_refund_id UUID PRIMARY KEY,
    payment_transaction_id UUID NOT NULL REFERENCES payment_transactions(payment_transaction_id),
    provider_refund_id VARCHAR(150) UNIQUE,
    amount NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    idempotency_key VARCHAR(128) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    reason VARCHAR(255) NOT NULL,
    failure_code VARCHAR(80),
    failure_description VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ,
    CONSTRAINT uq_payment_refund_idempotency UNIQUE (payment_transaction_id, idempotency_key),
    CONSTRAINT chk_payment_refund_status CHECK (status IN ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT chk_payment_refund_completion CHECK (
        (status IN ('PENDING', 'PROCESSING') AND completed_at IS NULL)
        OR (status IN ('SUCCEEDED', 'FAILED') AND completed_at IS NOT NULL)
    )
);

CREATE INDEX idx_payment_refunds_transaction ON payment_refunds(payment_transaction_id, created_at);
CREATE INDEX idx_payment_refunds_pending ON payment_refunds(created_at)
    WHERE status IN ('PENDING', 'PROCESSING');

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

CREATE INDEX idx_payments_inbox_pending ON inbox_messages(next_attempt_at, received_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_payments_inbox_stale ON inbox_messages(locked_at)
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

CREATE INDEX idx_payments_outbox_pending ON outbox_messages(next_attempt_at, created_at)
    WHERE processing_state_id IN (1, 4);
CREATE INDEX idx_payments_outbox_stale ON outbox_messages(locked_at)
    WHERE processing_state_id = 2;
