--liquibase formatted sql

--changeset railbooking:payments-006-order-controls
CREATE TABLE payment_order_controls (
    order_id UUID PRIMARY KEY,
    cancellation_event_id UUID UNIQUE,
    cancelled_at TIMESTAMPTZ,
    CONSTRAINT chk_payment_order_control_cancellation CHECK (
        (cancellation_event_id IS NULL AND cancelled_at IS NULL)
        OR (cancellation_event_id IS NOT NULL AND cancelled_at IS NOT NULL)
    )
);
