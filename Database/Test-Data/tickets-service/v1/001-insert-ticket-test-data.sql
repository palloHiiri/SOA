--liquibase formatted sql

--changeset railbooking-test-data:tickets-001
INSERT INTO ticket_types (ticket_type_id, code, name)
VALUES
    (1, 'ECONOMY', 'Эконом'),
    (2, 'BUSINESS', 'Бизнес')
ON CONFLICT (ticket_type_id) DO NOTHING;

SELECT setval(
    pg_get_serial_sequence('ticket_types', 'ticket_type_id'),
    GREATEST((SELECT COALESCE(MAX(ticket_type_id), 1) FROM ticket_types), 1),
    true
);

INSERT INTO tickets (ticket_id, trip_id, carriage_id, carriage_seat_id, ticket_type_id)
VALUES
    ('10000000-0000-4000-8000-000000000001', 1001, 25, 1, 1),
    ('10000000-0000-4000-8000-000000000002', 1001, 25, 2, 1),
    ('10000000-0000-4000-8000-000000000003', 1001, 25, 3, 2),
    ('10000000-0000-4000-8000-000000000004', 1001, 26, 1, 1),
    ('10000000-0000-4000-8000-000000000005', 1002, 25, 1, 1)
ON CONFLICT (ticket_id) DO NOTHING;
