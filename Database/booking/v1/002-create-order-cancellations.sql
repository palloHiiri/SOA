--liquibase formatted sql

--changeset railbooking:booking-002-order-cancellations
INSERT INTO change_reasons (change_reason_id, code, name)
VALUES (5, 'BOOKING_CANCELLED', 'Бронирование отменено заказом');

CREATE TABLE booking_order_cancellations (
    order_id UUID PRIMARY KEY,
    cancellation_event_id UUID NOT NULL UNIQUE,
    cancelled_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
