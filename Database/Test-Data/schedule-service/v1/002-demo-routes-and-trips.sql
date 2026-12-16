--liquibase formatted sql

--changeset railbooking-test-data:schedule-003-demo-routes
INSERT INTO stations (id, name, city)
VALUES
    (3, 'Московский вокзал', 'Нижний Новгород'),
    (4, 'Казань-1', 'Казань'),
    (5, 'Ярославль-Главный', 'Ярославль'),
    (6, 'Тверь', 'Тверь'),
    (7, 'Псков-Пассажирский', 'Псков'),
    (8, 'Вокзал Великий Новгород', 'Великий Новгород')
ON CONFLICT (id) DO NOTHING;

INSERT INTO routes (id, name, origin_id, destination_id)
VALUES
    (2, 'Москва — Нижний Новгород', 1, 3),
    (3, 'Москва — Казань', 1, 4),
    (4, 'Москва — Ярославль', 1, 5),
    (5, 'Москва — Тверь', 1, 6),
    (6, 'Санкт-Петербург — Псков', 2, 7),
    (7, 'Санкт-Петербург — Великий Новгород', 2, 8)
ON CONFLICT (id) DO NOTHING;

--changeset railbooking-test-data:schedule-004-demo-trips
WITH bounds AS (
    SELECT
        (CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Moscow')::date AS today,
        (date_trunc('month', CURRENT_TIMESTAMP AT TIME ZONE 'Europe/Moscow')
            + interval '1 month' - interval '1 day')::date AS month_end
), dates AS (
    SELECT today + day_offset AS trip_date
    FROM bounds
    CROSS JOIN LATERAL generate_series(1, month_end - today) AS offsets(day_offset)
), route_templates (route_id, train_id, departure_time, travel_time) AS (
    VALUES
        (2::bigint, 2::bigint, time '08:00', interval '4 hours'),
        (3::bigint, 3::bigint, time '18:30', interval '11 hours 30 minutes'),
        (4::bigint, 4::bigint, time '09:15', interval '3 hours 30 minutes'),
        (5::bigint, 5::bigint, time '07:45', interval '2 hours 15 minutes'),
        (6::bigint, 6::bigint, time '10:30', interval '4 hours 15 minutes'),
        (7::bigint, 7::bigint, time '11:00', interval '2 hours 45 minutes')
)
INSERT INTO trips (id, route_id, train_id, departure, arrival)
SELECT
    20000 + (dates.trip_date - date '2020-01-01') * 10 + route_templates.train_id,
    route_templates.route_id,
    route_templates.train_id,
    (dates.trip_date + route_templates.departure_time) AT TIME ZONE 'Europe/Moscow',
    ((dates.trip_date + route_templates.departure_time) + route_templates.travel_time)
        AT TIME ZONE 'Europe/Moscow'
FROM dates
CROSS JOIN route_templates
ON CONFLICT (id) DO NOTHING;

UPDATE trips
SET status = 'PUBLISHED'
WHERE route_id BETWEEN 2 AND 7
  AND id >= 20000;

SELECT setval(
    pg_get_serial_sequence('trips', 'id'),
    GREATEST((SELECT COALESCE(MAX(id), 1) FROM trips), 1),
    TRUE
);
