--liquibase formatted sql

--changeset railbooking:006-create-client-cart
CREATE TABLE client_cart (
    cart_item_id UUID PRIMARY KEY,
    client_id BIGINT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
    ticket_id UUID NOT NULL,
    passenger_id BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_client_cart_ticket_passenger UNIQUE (client_id, ticket_id, passenger_id),
    CONSTRAINT fk_client_cart_owned_passenger FOREIGN KEY (client_id, passenger_id)
        REFERENCES passengers(client_id, id) ON DELETE CASCADE
);
CREATE INDEX idx_client_cart_client_created ON client_cart(client_id, created_at);
CREATE INDEX idx_client_cart_passenger_id ON client_cart(passenger_id);
