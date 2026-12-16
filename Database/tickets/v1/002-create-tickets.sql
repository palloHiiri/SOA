--liquibase formatted sql

--changeset railbooking:002-create-tickets
CREATE TABLE tickets (
    ticket_id UUID PRIMARY KEY,
    trip_id BIGINT NOT NULL,
    carriage_id BIGINT NOT NULL,
    carriage_seat_id INTEGER NOT NULL,
    ticket_type_id INTEGER NOT NULL REFERENCES ticket_types(ticket_type_id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tickets_trip_carriage_seat
        UNIQUE (trip_id, carriage_id, carriage_seat_id)
);

