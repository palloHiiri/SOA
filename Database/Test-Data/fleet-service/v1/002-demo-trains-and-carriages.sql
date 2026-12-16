--liquibase formatted sql

--changeset railbooking-test-data:fleet-002-demo-trains
INSERT INTO depots (id, name, city)
VALUES (2, 'Санкт-Петербургское депо', 'Санкт-Петербург')
ON CONFLICT (id) DO NOTHING;

INSERT INTO trains (id, number, depot_id)
VALUES
    (2, 'Волга 002', 1),
    (3, 'Волга 003', 1),
    (4, 'Золотое кольцо 004', 1),
    (5, 'Экспресс Тверь 005', 1),
    (6, 'Псков 006', 2),
    (7, 'Новгород 007', 2)
ON CONFLICT (id) DO NOTHING;

-- У каждого демо-состава есть эконом- и бизнес-вагон.
INSERT INTO carriages (id, train_id, number, seat_count, ticket_type_id)
VALUES
    (28, 2, 1, 8, 1), (29, 2, 2, 4, 2),
    (30, 3, 1, 8, 1), (31, 3, 2, 4, 2),
    (32, 4, 1, 8, 1), (33, 4, 2, 4, 2),
    (34, 5, 1, 8, 1), (35, 5, 2, 4, 2),
    (36, 6, 1, 8, 1), (37, 6, 2, 4, 2),
    (38, 7, 1, 8, 1), (39, 7, 2, 4, 2)
ON CONFLICT (id) DO NOTHING;
