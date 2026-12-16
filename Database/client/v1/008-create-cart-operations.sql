--liquibase formatted sql

--changeset railbooking:008-create-cart-operations
--validCheckSum: 1:any
CREATE TABLE cart_operations (
    cart_operation_id UUID PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
    order_id UUID NOT NULL,
    operation_type VARCHAR(32) NOT NULL CHECK (operation_type IN ('CLEAR_FOR_ORDER', 'RESTORE_FOR_ORDER')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('COMPLETED')),
    request_payload JSONB NOT NULL,
    result_payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_cart_operations_client_order_type UNIQUE (client_id, order_id, operation_type)
);
