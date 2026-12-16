--liquibase formatted sql

--changeset railbooking-test-data:tickets-003-demo-inventory
WITH bounds AS (
    SELECT
        (CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Moscow')::date AS today,
        (date_trunc('month', CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Moscow')
            + interval '1 month' - interval '1 day')::date AS month_end
), dates AS (
    SELECT today + day_offset AS trip_date
    FROM bounds
    CROSS JOIN LATERAL generate_series(1, month_end - today) AS offsets(day_offset)
), daily_trips AS (
    SELECT
        20000 + (dates.trip_date - date '2020-01-01') * 10 + trains.train_id AS trip_id,
        trains.train_id
    FROM dates
    CROSS JOIN (VALUES (2::bigint), (3::bigint), (4::bigint), (5::bigint), (6::bigint), (7::bigint)) AS trains(train_id)
), carriage_templates (train_id, carriage_id, seat_count, ticket_type_id) AS (
    VALUES
        (2::bigint, 28::bigint, 8, 1), (2::bigint, 29::bigint, 4, 2),
        (3::bigint, 30::bigint, 8, 1), (3::bigint, 31::bigint, 4, 2),
        (4::bigint, 32::bigint, 8, 1), (4::bigint, 33::bigint, 4, 2),
        (5::bigint, 34::bigint, 8, 1), (5::bigint, 35::bigint, 4, 2),
        (6::bigint, 36::bigint, 8, 1), (6::bigint, 37::bigint, 4, 2),
        (7::bigint, 38::bigint, 8, 1), (7::bigint, 39::bigint, 4, 2)
)
INSERT INTO tickets (ticket_id, trip_id, carriage_id, carriage_seat_id, ticket_type_id)
SELECT
    md5('railbooking-demo:' || daily_trips.trip_id || ':' || carriage_templates.carriage_id || ':' || seats.seat_id)::uuid,
    daily_trips.trip_id,
    carriage_templates.carriage_id,
    seats.seat_id,
    carriage_templates.ticket_type_id
FROM daily_trips
JOIN carriage_templates ON carriage_templates.train_id = daily_trips.train_id
CROSS JOIN LATERAL generate_series(1, carriage_templates.seat_count) AS seats(seat_id)
ON CONFLICT DO NOTHING;
