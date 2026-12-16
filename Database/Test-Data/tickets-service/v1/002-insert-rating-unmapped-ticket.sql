--liquibase formatted sql

--changeset railbooking-test-data:tickets-002-rating-unmapped
INSERT INTO tickets (ticket_id, trip_id, carriage_id, carriage_seat_id, ticket_type_id)
VALUES ('10000000-0000-4000-8000-000000000006', 1002, 27, 1, 1)
ON CONFLICT (ticket_id) DO NOTHING;
