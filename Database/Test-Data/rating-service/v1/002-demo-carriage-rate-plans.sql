--liquibase formatted sql

--changeset railbooking-test-data:rating-002-demo-carriages
INSERT INTO carriage_rate_plan (carriage_id, rtpl_id)
VALUES
    (28, 1), (29, 2),
    (30, 1), (31, 2),
    (32, 1), (33, 2),
    (34, 1), (35, 2),
    (36, 1), (37, 2),
    (38, 1), (39, 2)
ON CONFLICT (carriage_id) DO NOTHING;
